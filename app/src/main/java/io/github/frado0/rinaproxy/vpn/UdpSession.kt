package io.github.frado0.rinaproxy.vpn

import android.os.SystemClock
import android.system.OsConstants
import android.util.Log
import io.github.frado0.rinaproxy.data.model.DnsMode
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.data.model.ProxyType
import io.github.frado0.rinaproxy.vpn.log.TunnelLog
import io.github.frado0.rinaproxy.vpn.net.DnsMessage
import io.github.frado0.rinaproxy.vpn.net.HostRegistry
import io.github.frado0.rinaproxy.vpn.net.PacketBuilder
import io.github.frado0.rinaproxy.vpn.net.SessionKey
import io.github.frado0.rinaproxy.vpn.net.toInetAddress
import io.github.frado0.rinaproxy.vpn.net.toIpv4Bytes
import io.github.frado0.rinaproxy.vpn.net.u8
import io.github.frado0.rinaproxy.vpn.proxy.ProxyClient
import io.github.frado0.rinaproxy.vpn.proxy.SocketProtector
import io.github.frado0.rinaproxy.vpn.proxy.UdpAssociation
import io.github.frado0.rinaproxy.vpn.proxy.readExactly
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Forwarding channel for one UDP "flow" (a 4-tuple).
 *
 * The forwarding mode depends on the configuration:
 *  - SOCKS5 with UDP enabled: goes over UDP ASSOCIATE, full protocol support;
 *  - otherwise: only DNS is allowed, and it automatically falls back to DNS over TCP
 *    (RFC 7766) queried through the proxy, so name resolution still works even when the
 *    upstream only offers HTTP CONNECT.
 *
 * Each 4-tuple gets its own forwarding channel — sharing one relay socket would make
 * return packets indistinguishable by local source port.
 */
class UdpSession(
    val key: SessionKey,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val proxyClient: ProxyClient,
    private val profile: ProxyProfile,
    private val protector: SocketProtector,
    private val tun: TunWriter,
    private val appResolver: AppResolver?,
    private val speedLimitController: io.github.frado0.rinaproxy.vpn.shaper.SpeedLimitController? = null,
    private val onFinished: (SessionKey) -> Unit,
) {

    private val closed = AtomicBoolean(false)
    private val useSocksUdp = profile.type == ProxyType.SOCKS5 && profile.udpOverSocks
    private val isDns = key.destPort == DNS_PORT

    private var packageResolved = false
    private var cachedPackage: String? = null

    @Volatile
    private var association: UdpAssociation? = null

    @Volatile
    private var relaySocket: DatagramSocket? = null

    @Volatile
    private var started = false

    @Volatile
    var lastActivity: Long = SystemClock.elapsedRealtime()
        private set

    val idleTimeoutMs: Long get() = if (isDns) DNS_IDLE_MS else UDP_IDLE_MS

    /** Forwards one UDP payload received from the TUN. */
    fun send(payload: ByteArray) {
        lastActivity = SystemClock.elapsedRealtime()
        if (isDns) logDnsQuery(payload)
        when {
            // Direct resolution is checked first: this path never touches the proxy
            isDns && profile.dnsMode == DnsMode.DIRECT -> sendDnsDirect(payload)
            useSocksUdp -> sendOverSocks(payload)
            isDns -> sendDnsOverTcp(payload)
            else -> {
                // The proxy does not support UDP: drop silently. Apps usually fall back to TCP on their own.
                Log.d(TAG, "Dropping UDP (proxy UDP forwarding not enabled): $key")
                finish()
            }
        }
    }

    // ------------------------------------------------------- SOCKS5 UDP

    private fun sendOverSocks(payload: ByteArray) {
        if (!started) {
            started = true
            scope.launch(ioDispatcher) {
                if (!openAssociation()) {
                    finish()
                    return@launch
                }
                forward(payload)
                receiveLoop()
            }
        } else {
            scope.launch(ioDispatcher) { forward(payload) }
        }
    }

    private fun openAssociation(): Boolean = try {
        val assoc = proxyClient.openUdpAssociate()
        val socket = DatagramSocket()
        if (!protector.protect(socket)) {
            socket.close()
            assoc.close()
            false
        } else {
            association = assoc
            relaySocket = socket
            true
        }
    } catch (e: Exception) {
        Log.d(TAG, "UDP ASSOCIATE failed $key: ${e.message}")
        false
    }

    private fun forward(payload: ByteArray) {
        val socket = relaySocket ?: return
        val relay = association?.relayAddress ?: return
        try {
            speedLimitController?.uploadLimiter?.consumeBlocking(payload.size)
            // SOCKS5 UDP request header: RSV(2) FRAG(1) ATYP ADDR PORT
            val framed = ByteArrayOutputStream(payload.size + 10).apply {
                write(0)
                write(0)
                write(0)
                write(ProxyClient.ATYP_IPV4)
                write(key.destIp.toIpv4Bytes())
                write((key.destPort ushr 8) and 0xFF)
                write(key.destPort and 0xFF)
                write(payload)
            }.toByteArray()
            socket.send(DatagramPacket(framed, framed.size, relay))
            VpnStateHolder.uploadCounter.addAndGet(payload.size.toLong())
        } catch (e: Exception) {
            Log.d(TAG, "UDP send failed $key: ${e.message}")
            finish()
        }
    }

    private fun receiveLoop() {
        val socket = relaySocket ?: return
        val buffer = ByteArray(MAX_DATAGRAM)
        val packet = DatagramPacket(buffer, buffer.size)
        try {
            while (!closed.get()) {
                packet.setData(buffer, 0, buffer.size)
                socket.receive(packet)
                lastActivity = SystemClock.elapsedRealtime()
                val payloadOffset = socksPayloadOffset(buffer, packet.length) ?: continue
                val payloadLength = packet.length - payloadOffset
                if (payloadLength <= 0) continue
                speedLimitController?.downloadLimiter?.consumeBlocking(payloadLength)
                VpnStateHolder.downloadCounter.addAndGet(payloadLength.toLong())
                writeBackToTun(buffer, payloadOffset, payloadLength)
            }
        } catch (e: Exception) {
            if (!closed.get()) Log.d(TAG, "UDP receive ended $key: ${e.message}")
        } finally {
            finish()
        }
    }

    /** Skips the SOCKS5 UDP reply header, returning the start index of the real payload. */
    private fun socksPayloadOffset(buffer: ByteArray, length: Int): Int? {
        if (length < 10) return null
        var offset = 3 // RSV(2) + FRAG(1)
        val addressType = buffer.u8(offset)
        offset += 1
        offset += when (addressType) {
            ProxyClient.ATYP_IPV4 -> 4
            ProxyClient.ATYP_IPV6 -> 16
            ProxyClient.ATYP_DOMAIN -> {
                if (offset >= length) return null
                1 + buffer.u8(offset)
            }

            else -> return null
        }
        offset += 2 // port
        return if (offset < length) offset else null
    }

    // -------------------------------------------------------- DNS / TCP

    /**
     * DNS is one query, one answer, so a tunnel is opened per query:
     * a DNS message carried over TCP has a two-byte length prefix in front.
     */
    private fun sendDnsOverTcp(payload: ByteArray) {
        scope.launch(ioDispatcher) {
            try {
                proxyClient.connectTcp(key.destIp.toInetAddress(), key.destPort).use { socket ->
                    socket.soTimeout = DNS_TIMEOUT_MS
                    socket.getOutputStream().apply {
                        write((payload.size ushr 8) and 0xFF)
                        write(payload.size and 0xFF)
                        write(payload)
                        flush()
                    }
                    VpnStateHolder.uploadCounter.addAndGet(payload.size.toLong())

                    val input = socket.getInputStream()
                    val header = input.readExactly(2)
                    val length = ((header[0].toInt() and 0xFF) shl 8) or (header[1].toInt() and 0xFF)
                    if (length in 1..MAX_DATAGRAM) {
                        val response = input.readExactly(length)
                        VpnStateHolder.downloadCounter.addAndGet(length.toLong())
                        writeBackToTun(response, 0, length)
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "DNS over TCP failed $key: ${e.message}")
            } finally {
                finish()
            }
        }
    }

    /**
     * Local direct resolution: asks the DNS server directly over a protected socket.
     * Faster, but the queries are visible to the local network — a trade-off the user
     * explicitly chose in the settings.
     */
    private fun sendDnsDirect(payload: ByteArray) {
        scope.launch(ioDispatcher) {
            try {
                DatagramSocket().use { socket ->
                    if (!protector.protect(socket)) return@launch
                    socket.soTimeout = DNS_TIMEOUT_MS
                    socket.send(
                        DatagramPacket(
                            payload,
                            payload.size,
                            key.destIp.toInetAddress(),
                            key.destPort,
                        ),
                    )
                    VpnStateHolder.uploadCounter.addAndGet(payload.size.toLong())

                    val buffer = ByteArray(MAX_DATAGRAM)
                    val response = DatagramPacket(buffer, buffer.size)
                    socket.receive(response)
                    VpnStateHolder.downloadCounter.addAndGet(response.length.toLong())
                    writeBackToTun(buffer, 0, response.length)
                }
            } catch (e: Exception) {
                Log.d(TAG, "Direct DNS failed $key: ${e.message}")
            } finally {
                finish()
            }
        }
    }

    // ------------------------------------------------------------ Logging

    private fun logDnsQuery(payload: ByteArray) {
        val question = DnsMessage.readQuestion(payload, 0, payload.size) ?: return
        TunnelLog.dns("DNS ${question.typeName} ${question.name}", resolvePackage())
    }

    /** The UID lookup crosses processes, so it runs once per session. */
    private fun resolvePackage(): String? {
        if (!packageResolved) {
            cachedPackage = appResolver?.resolve(OsConstants.IPPROTO_UDP, key)
            packageResolved = true
        }
        return cachedPackage
    }

    /** Feeds the A records of a DNS answer into the reverse-lookup table so later connection logs can show domain names. */
    private fun rememberDnsAnswers(payload: ByteArray, offset: Int, length: Int) {
        if (!isDns) return
        DnsMessage.readAnswers(payload, offset, length).forEach { (name, address) ->
            HostRegistry.remember(address, name)
        }
    }

    // ------------------------------------------------------------ Write-back

    private fun writeBackToTun(payload: ByteArray, offset: Int, length: Int) {
        rememberDnsAnswers(payload, offset, length)
        val output = ByteArray(28 + length)
        val size = PacketBuilder.writeUdp(
            output = output,
            sourceIp = key.destIp,
            sourcePort = key.destPort,
            destIp = key.sourceIp,
            destPort = key.sourcePort,
            payload = payload,
            payloadOffset = offset,
            payloadLength = length,
        )
        tun.enqueue(output, size)
    }

    fun finish() {
        if (!closed.compareAndSet(false, true)) return
        // Closing the socket makes the blocked receive() exit with an exception; no need to cancel the coroutine
        runCatching { relaySocket?.close() }
        runCatching { association?.close() }
        onFinished(key)
    }

    private companion object {
        const val TAG = "UdpSession"
        const val DNS_PORT = 53
        const val DNS_TIMEOUT_MS = 10_000
        const val MAX_DATAGRAM = 65507
        const val DNS_IDLE_MS = 20_000L
        const val UDP_IDLE_MS = 120_000L
    }
}
