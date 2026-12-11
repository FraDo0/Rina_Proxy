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

/** A proxy profile. The password is stored in plaintext in app-private storage and excluded from cloud backup. */
@Serializable
data class ProxyProfile(
    val id: String,
    val name: String,
    val type: ProxyType = ProxyType.SOCKS5,
    val host: String = "",
    val port: Int = 1080,
    val username: String = "",
    val password: String = "",
    /** SOCKS5 only: whether to forward UDP via UDP ASSOCIATE. */
    val udpOverSocks: Boolean = true,
    val dnsMode: DnsMode = DnsMode.PROXY,
) {
    val requiresAuth: Boolean get() = username.isNotEmpty()

    val summary: String get() = "${type.displayName}  ·  $host:$port"
}

/** Per-app proxy mode. */
@Serializable
enum class AppRoutingMode {
    /** All apps are captured into the tunnel. */
    ALL,

    /** Only apps in the list are captured into the tunnel (VpnService.addAllowedApplication). */
    ALLOW,

    /** Apps in the list bypass the tunnel (VpnService.addDisallowedApplication). */
    DISALLOW,

    /** Custom Profiles routing: only apps checked in the currently selected Profile are captured into the tunnel. */
    PROFILES,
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

/** User-defined per-app allow list rule profile */
@Serializable
data class AppProfile(
    val id: String,
    val name: String,
    val selectedApps: Set<String> = emptySet(),
)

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
    /** Package names taking part in per-app rules; meaning depends on [routingMode]. */
    val selectedApps: Set<String> = emptySet(),
    /** User-defined per-app allow list profiles */
    val appProfiles: List<AppProfile> = emptyList(),
    /** Currently active per-app allow list profile ID */
    val activeAppProfileId: String? = null,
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
