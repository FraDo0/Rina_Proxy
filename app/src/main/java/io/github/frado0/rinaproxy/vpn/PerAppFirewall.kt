package io.github.frado0.rinaproxy.vpn

import io.github.frado0.rinaproxy.data.model.AppRoutingMode
import io.github.frado0.rinaproxy.vpn.net.SessionKey

/**
 * Engine-level per-app firewall with kill-switch semantics:
 *  - [AppRoutingMode.ALLOW]: only listed apps may connect; everyone else is denied;
 *  - [AppRoutingMode.DISALLOW]: listed apps are denied; everyone else connects through the proxy.
 *
 * VpnService's own allow/disallow lists cannot express this — apps they exclude merely
 * *bypass* the tunnel and keep unfiltered direct internet. Instead the TUN captures every
 * app and this firewall decides per connection, by resolving the owning UID via
 * [AppResolver] while the initiating socket is still open.
 *
 * The config is [Volatile]-snapshot per decision so list edits apply to new connections
 * immediately, without reconnecting the tunnel. Sessions opened before an edit keep
 * running — only new connections re-evaluate.
 */
class PerAppFirewall(private val resolver: AppResolver?) {

    data class Config(val mode: AppRoutingMode, val selectedApps: Set<String>)

    @Volatile
    var config: Config = Config(AppRoutingMode.ALL, emptySet())

    /**
     * Resolves the app that owns the connection, for the firewall check and session logs.
     * Must be called while the initiating socket is still live (on SYN / first datagram).
     */
    fun resolveApp(protocol: Int, key: SessionKey): String? =
        resolver?.resolve(protocol, key)

    /** True when the connection must not be forwarded. */
    fun shouldBlock(app: String?): Boolean {
        val cfg = config
        return when (cfg.mode) {
            AppRoutingMode.ALL -> false
            // Strict: only listed apps connect. An unresolvable owner is treated as not
            // listed, except when this device cannot resolve owners at all — then the
            // filter would block everything, so it degrades to proxy-only (no kill switch).
            AppRoutingMode.ALLOW -> resolver != null && resolver.isSupported &&
                (app == null || app !in cfg.selectedApps)
            // Deny only what is provably listed; an unresolvable owner stays connected.
            AppRoutingMode.DISALLOW -> app != null && app in cfg.selectedApps
        }
    }
}
