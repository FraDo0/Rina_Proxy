package io.github.frado0.rinaproxy.data.model

import kotlinx.serialization.Serializable

/** Upstream proxy protocol. */
@Serializable
enum class ProxyType {
    SOCKS5,
    HTTP,
    ;

    val displayName: String
        get() = when (this) {
            SOCKS5 -> "SOCKS5"
            HTTP -> "HTTP CONNECT"
        }
}

/** How DNS queries are resolved. */
@Serializable
enum class DnsMode {
    /** Resolved through the proxy: better privacy — the proxy sees your queries, the local network does not. */
    PROXY,

    /** Resolved directly on the local network: faster, but queries are visible to the local network. */
    DIRECT,
}

/**
 * A proxy profile.
 *
 * Credentials are encrypted at rest with an AndroidKeyStore key ([io.github.frado0.rinaproxy.data.ProfileCipher])
 * and excluded from cloud backup; the keystore key is device-bound, so the ciphertext only
 * decrypts on the device that stored it.
 */
@Serializable
data class ProxyProfile(
    val id: String,
    val name: String,
    val type: ProxyType = ProxyType.SOCKS5,
    val host: String = "",
    val port: Int = 1080,
    val username: String = "",
    val password: String = "",
    /** Wraps the connection to the proxy in TLS, protecting credentials and traffic on the path to it. */
    val tls: Boolean = false,
    /** SOCKS5 only: whether to forward UDP via UDP ASSOCIATE. */
    val udpOverSocks: Boolean = true,
    val dnsMode: DnsMode = DnsMode.PROXY,
) {
    val requiresAuth: Boolean get() = username.isNotEmpty()

    val summary: String get() = "${type.displayName}${if (tls) " + TLS" else ""}  ·  $host:$port"
}

/** Per-app proxy mode. Both non-ALL modes are enforced per connection by the engine's PerAppFirewall. */
@Serializable
enum class AppRoutingMode {
    /** All apps are captured into the tunnel and proxied. */
    ALL,

    /** Kill-switch allow list: only listed apps may connect, all other apps are denied. */
    ALLOW,

    /** Kill-switch block list: listed apps are denied, all other apps connect through the proxy. */
    DISALLOW,
}

/** Theme mode. */
@Serializable
enum class ThemeMode {
    SYSTEM,
    ONYX_GOLD,
    PAPER_MONO,
}

/** Connection optimization preset */
@Serializable
enum class ConnectionPreset {
    /** ⚡ Low latency mode: low overhead, aggressive keep-alive, fast detection and recovery */
    LOW_LATENCY,

    /** 🚀 Balanced mode: balances latency and throughput, standard recovery strategy */
    BALANCED,

    /** 📶 Stable mode: more tolerant of unstable networks, fewer frequent reconnects */
    STABLE,
}

/** Live latency-based connection status rating */
@Serializable
enum class LatencyStatus {
    EXCELLENT, // < 40ms, jitter < 5ms
    GOOD,      // < 80ms, jitter < 15ms
    FAIR,      // < 150ms
    POOR,      // < 250ms
    CRITICAL,  // > 250ms or loss > 10%
    UNKNOWN,
}

/** 🔄 Auto refresh connection sensitivity mode */
@Serializable
enum class AutoRefreshMode {
    /** Auto refresh off */
    OFF,

    /** ⚡ Aggressive mode: refresh the connection when ping stays at 100ms for 2 seconds */
    AGGRESSIVE,

    /** 🚀 Mild mode: refresh the connection when ping stays at 200ms for 3 seconds */
    MILD,

    /** 📶 Soft mode: refresh the connection when ping stays at 300ms or above for 5 seconds */
    SOFT,
}

/** 🛡️ Traffic control mode */
@Serializable
enum class LimitMode {
    /** ⚡ Adaptive mode: automatically adjusts upload speed based on latency within the configured ceiling */
    ADAPTIVE,

    /** ✏️ Manual mode: uses precisely entered upload and download rate limits */
    MANUAL,

    /** ♾️ Unlimited mode: removes all rate limits */
    UNLIMITED,
}

/** Global settings. */
@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.ONYX_GOLD,
    val dynamicColor: Boolean = true,
    val dnsServer: String = "1.1.1.1", // Cloudflare Manila PH PoP
    val mtu: Int = 1500,
    val enableIpv6: Boolean = false,
    val bypassLan: Boolean = true,
    val autoStart: Boolean = false,
    /** Automatically stops the tunnel when the underlying network drops, avoiding a hung connection. */
    val stopOnNetworkLoss: Boolean = false,
    /** Default routing policy: all apps go through the proxy (ALL) */
    val routingMode: AppRoutingMode = AppRoutingMode.ALL,
    /** Apps taking part in per-app rules; meaning depends on [routingMode]. */
    val selectedApps: Set<String> = emptySet(),
    /** Game mode: prioritizes very low latency, automatically routes non-game traffic */
    val gameModeEnabled: Boolean = false,
    /** Auto recovery: lightly refreshes the tunnel when latency jitter or packet loss is detected */
    val autoRecoveryEnabled: Boolean = true,
    /** Auto refresh trigger sensitivity mode (Off / Aggressive / Mild / Soft) */
    val autoRefreshMode: AutoRefreshMode = AutoRefreshMode.AGGRESSIVE,
    /** Connection optimization preset */
    val connectionPreset: ConnectionPreset = ConnectionPreset.LOW_LATENCY,
    /** Traffic control mode (Adaptive / Manual / Unlimited) */
    val limitMode: LimitMode = LimitMode.ADAPTIVE,
    /** Upload cap limit (0 means unlimited, bytes/second) */
    val uploadLimitBytes: Long = 700L * 1024L, // 700 KB/s
    /** Download rate limit (0 means unlimited, bytes/second) */
    val downloadLimitBytes: Long = 0L, // 0 = Unlimited
    /** Adaptive upload agility minimum bound (128 KB/s) */
    val adaptiveMinimumBytes: Long = 128L * 1024L,
    /** Upload protection master switch */
    val uploadProtectionEnabled: Boolean = true,
    /** Target queue delay threshold (ms) */
    val targetQueueDelayMs: Int = 30,
    /** DRR fair queuing scheduler (Deficit Round Robin Fair Queuing) */
    val fairQueuingEnabled: Boolean = true,
)

/** App list entry (read from PackageManager at runtime, not persisted). */
data class AppInfo(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
)
