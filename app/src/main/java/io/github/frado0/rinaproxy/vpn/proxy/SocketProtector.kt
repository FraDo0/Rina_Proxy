package io.github.frado0.rinaproxy.vpn.proxy

import java.net.DatagramSocket
import java.net.Socket

/**
 * Excludes sockets from the tunnel.
 *
 * Once the tunnel is up, this app's connections to the proxy server would be rerouted
 * back into the TUN, creating a feedback loop. [android.net.VpnService.protect] exists
 * to break that loop.
 */
interface SocketProtector {
    fun protect(socket: Socket): Boolean
    fun protect(socket: DatagramSocket): Boolean
}
