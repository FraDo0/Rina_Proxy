package io.github.frado0.rinaproxy.vpn

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import io.github.frado0.rinaproxy.AppContainer
import io.github.frado0.rinaproxy.data.model.AppRoutingMode
import io.github.frado0.rinaproxy.data.model.AppSettings
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.ui.MainActivity
import io.github.frado0.rinaproxy.vpn.log.LogLevel
import io.github.frado0.rinaproxy.vpn.log.TunnelLog
import io.github.frado0.rinaproxy.vpn.net.RouteCalculator
import io.github.frado0.rinaproxy.vpn.proxy.SocketProtector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Foreground service hosting the tunnel.
 *
 * Three responsibilities: build the TUN interface from the configuration, run
 * [TunnelEngine], and keep reflecting the state in the notification.
 */
class RinaProxyVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var engine: TunnelEngine? = null
    private var latencyMonitor: LatencyMonitor? = null
    private var autoRecoveryEngine: AutoRecoveryEngine? = null
    private var uploadProtection: io.github.frado0.rinaproxy.vpn.shaper.AdaptiveUploadProtection? = null
    private var notificationJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val underlyingNetworks = mutableSetOf<Network>()

    /**
     * Delegates to [VpnService.protect].
     * Composition instead of implementing the interface directly avoids signature
     * ambiguity with the parent class's method of the same name.
     */
    private val protector = object : SocketProtector {
        override fun protect(socket: Socket): Boolean =
            this@RinaProxyVpnService.protect(socket)

        override fun protect(socket: DatagramSocket): Boolean =
            this@RinaProxyVpnService.protect(socket)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTunnel()
                return START_NOT_STICKY
            }
            // A null intent means the service was recreated by the system; reconnect with the last configuration
            else -> startTunnel()
        }
        return START_STICKY
    }

    override fun onRevoke() {
        Log.i(TAG, "VPN permission revoked by system")
        stopTunnel()
    }

    override fun onDestroy() {
        stopTunnel()
        serviceScope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------ Start/stop

    private fun startTunnel() {
        if (engine != null) return
        serviceScope.launch {
            val (profile, settings) = AppContainer.proxyRepository.snapshot()
            if (profile == null || profile.host.isBlank()) {
                failWith("No proxy profile selected")
                return@launch
            }

            VpnStateHolder.onConnecting(profile.id, profile.name)
            TunnelLog.service("SERVICE_STARTED")
            enterForeground()

            val proxyAddress = try {
                withContext(Dispatchers.IO) {
                    InetSocketAddress(InetAddress.getByName(profile.host), profile.port)
                }
            } catch (e: Exception) {
                failWith("Failed to resolve proxy server address: ${profile.host}")
                return@launch
            }

            val tunInterface = try {
                buildTunInterface(profile, settings)
            } catch (e: Exception) {
                failWith("Failed to establish VPN interface: ${e.message}")
                return@launch
            }

            // ⚡ Initialize adaptive traffic and rate controllers
            val protection = io.github.frado0.rinaproxy.vpn.shaper.AdaptiveUploadProtection(serviceScope, object : TunWriter {
                override fun enqueue(packet: ByteArray, length: Int) {
                    engine?.enqueue(packet, length)
                }
            })
            protection.start()
            uploadProtection = protection

            engine = TunnelEngine(
                tunInterface = tunInterface,
                profile = profile,
                proxyAddress = proxyAddress,
                mtu = settings.mtu,
                protector = protector,
                appResolver = AppResolver(this@RinaProxyVpnService),
                speedLimitController = protection.speedLimitController,
            ).also { it.start() }

            // ⚡ Initialize the auto recovery engine and live low-latency monitor
            val recoveryEngine = AutoRecoveryEngine(serviceScope) { engine }
            autoRecoveryEngine = recoveryEngine

            latencyMonitor = LatencyMonitor(
                scope = serviceScope,
                profile = profile,
                proxyAddress = proxyAddress,
                protector = protector,
                onProbeSampleDetailed = { baselineRtt, loadedRtt, ping, jitter, loss ->
                    if (settings.autoRecoveryEnabled) {
                        recoveryEngine.evaluatePingRefresh(ping, jitter, loss, settings.autoRefreshMode)
                    }
                    protection.updateLatencySample(baselineRtt, loadedRtt, settings)
                },
            ).also { it.start() }

            VpnStateHolder.updateGameModeAndRecovery(
                gameMode = settings.gameModeEnabled,
                autoRecovery = settings.autoRecoveryEnabled,
            )

            VpnStateHolder.onConnected(SystemClock.elapsedRealtime())
            TunnelLog.service("PROXY_READY", LogLevel.SUCCESS)
            startNotificationUpdates()
            if (settings.stopOnNetworkLoss) watchUnderlyingNetwork()
            Log.i(TAG, "Tunnel established: ${profile.summary}")
        }
    }

    private fun stopTunnel() {
        notificationJob?.cancel()
        notificationJob = null
        stopWatchingNetwork()
        latencyMonitor?.stop()
        latencyMonitor = null
        uploadProtection?.stop()
        uploadProtection = null
        autoRecoveryEngine = null
        val wasRunning = engine != null
        engine?.stop()
        engine = null
        if (wasRunning) TunnelLog.service("SERVICE_STOPPED")
        if (VpnStateHolder.state.value.status != VpnStatus.ERROR) {
            VpnStateHolder.onDisconnected()
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun failWith(message: String) {
        Log.w(TAG, message)
        TunnelLog.service(message, LogLevel.FAILURE)
        VpnStateHolder.onError(message)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // -------------------------------------------------------- TUN setup

    private fun buildTunInterface(
        profile: ProxyProfile,
        settings: AppSettings,
    ): ParcelFileDescriptor {
        val builder = Builder()
            .setSession(profile.name)
            .setMtu(settings.mtu)
            .addAddress(TUN_ADDRESS, TUN_PREFIX)
            .addDnsServer(settings.dnsServer)
            .setConfigureIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )

        // Only in blocking mode does read() wait for data; otherwise the read thread spins at full CPU
        builder.setBlocking(true)

        val routes = if (settings.bypassLan) RouteCalculator.BYPASS_PRIVATE else RouteCalculator.DEFAULT
        routes.forEach { builder.addRoute(it.addressLiteral, it.prefixLength) }

        // This stack handles IPv4 only. Capture IPv6 into the tunnel and drop it, so traffic cannot leak around the proxy.
        if (settings.enableIpv6) {
            runCatching {
                builder.addAddress(TUN_ADDRESS_V6, TUN_PREFIX_V6)
                builder.addRoute("::", 0)
            }
        }

        applyPerAppRules(builder, settings)

        return builder.establish() ?: error("System rejected VPN interface creation")
    }

    private fun applyPerAppRules(builder: Builder, settings: AppSettings) {
        val self = packageName
        val allowSelected = settings.selectedApps.filterNot { it == self }

        when (settings.routingMode) {
            AppRoutingMode.ALL -> builder.excludeQuietly(self)

            AppRoutingMode.ALLOW -> {
                if (allowSelected.isNotEmpty()) {
                    allowSelected.forEach { pkg ->
                        runCatching { builder.addAllowedApplication(pkg) }
                            .onFailure { Log.w(TAG, "Allowlist skipped uninstalled app: $pkg") }
                    }
                } else {
                    runCatching { builder.addAllowedApplication("com.android.vending.nonexistent.pkg") }
                }
            }

            AppRoutingMode.DISALLOW -> {
                builder.excludeQuietly(self)
                allowSelected.forEach { builder.excludeQuietly(it) }
            }

            AppRoutingMode.PROFILES -> {
                val activeProfile = settings.appProfiles.firstOrNull { it.id == settings.activeAppProfileId }
                val profileSelected = (activeProfile?.selectedApps ?: emptySet()).filterNot { it == self }

                if (profileSelected.isNotEmpty()) {
                    profileSelected.forEach { pkg ->
                        runCatching { builder.addAllowedApplication(pkg) }
                            .onFailure { Log.w(TAG, "Profile allowlist skipped uninstalled app: $pkg") }
                    }
                } else {
                    // Strict isolation: if profile is empty or no apps selected, route dummy package so NO other apps access proxy!
                    runCatching { builder.addAllowedApplication("com.android.vending.nonexistent.pkg") }
                }
            }
        }
    }

    private fun Builder.excludeQuietly(packageName: String) {
        runCatching { addDisallowedApplication(packageName) }
            .onFailure { Log.w(TAG, "Bypass list skipped uninstalled app: $packageName") }
    }

    // ------------------------------------------------------- Network monitoring

    private fun watchUnderlyingNetwork() {
        val manager = getSystemService<ConnectivityManager>() ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                synchronized(underlyingNetworks) { underlyingNetworks += network }
            }

            override fun onLost(network: Network) {
                val allGone = synchronized(underlyingNetworks) {
                    underlyingNetworks -= network
                    underlyingNetworks.isEmpty()
                }
                if (allGone) {
                    Log.i(TAG, "Underlying network disconnected, stopping tunnel per settings")
                    TunnelLog.service("NETWORK_LOST", LogLevel.FAILURE)
                    stopTunnel()
                }
            }
        }

        runCatching { manager.registerNetworkCallback(request, callback) }
            .onSuccess { networkCallback = callback }
            .onFailure { Log.w(TAG, "Failed to monitor network changes: ${it.message}") }
    }

    private fun stopWatchingNetwork() {
        val callback = networkCallback ?: return
        networkCallback = null
        synchronized(underlyingNetworks) { underlyingNetworks.clear() }
        runCatching {
            getSystemService<ConnectivityManager>()?.unregisterNetworkCallback(callback)
        }
    }

    // ----------------------------------------------------------- Notification

    private fun enterForeground() {
        VpnNotifications.ensureChannel(this)
        val notification = VpnNotifications.build(this, VpnStateHolder.state.value)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, VpnNotifications.NOTIFICATION_ID, notification, type)
    }

    private fun startNotificationUpdates() {
        notificationJob?.cancel()
        notificationJob = serviceScope.launch {
            val manager = getSystemService<NotificationManager>()
            while (isActive) {
                delay(NOTIFICATION_INTERVAL_MS)
                VpnStateHolder.publishCounters()
                val state = VpnStateHolder.state.value
                if (!state.isActive) break
                if (NotificationManagerCompat.from(this@RinaProxyVpnService).areNotificationsEnabled()) {
                    manager?.notify(
                        VpnNotifications.NOTIFICATION_ID,
                        VpnNotifications.build(this@RinaProxyVpnService, state),
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "RinaProxyVpn"

        const val ACTION_START = "io.github.frado0.rinaproxy.action.START"
        const val ACTION_STOP = "io.github.frado0.rinaproxy.action.STOP"

        /** Private address inside the tunnel; an uncommon range to avoid clashing with the local network. */
        private const val TUN_ADDRESS = "10.215.173.1"
        private const val TUN_PREFIX = 24
        private const val TUN_ADDRESS_V6 = "fd00:1:fd00:1:fd00:1:fd00:1"
        private const val TUN_PREFIX_V6 = 64
        private const val NOTIFICATION_INTERVAL_MS = 2_000L

        fun start(context: Context) {
            val intent = Intent(context, RinaProxyVpnService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RinaProxyVpnService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
