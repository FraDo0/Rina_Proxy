package io.github.frado0.rinaproxy.vpn.net

/** One IPv4 route: network address + prefix length. */
data class Route(val address: Int, val prefixLength: Int) {
    val addressLiteral: String get() = address.toIpv4String()

    override fun toString(): String = "$addressLiteral/$prefixLength"
}

/**
 * Computes the routes to import into the tunnel.
 *
 * "Bypass the local network" cannot be done by dropping packets at the forwarding
 * layer — that traffic would never reach the local network. The correct approach is
 * to carve the private ranges out of 0.0.0.0/0 and only declare the remainder to the
 * TUN, so private addresses keep using the physical NIC.
 */
object RouteCalculator {

    /** RFC 1918 private ranges, plus loopback, link-local, multicast and reserved ranges. */
    private val EXCLUDED = listOf(
        cidr(0, 0, 0, 0, 8), // "this network"
        cidr(10, 0, 0, 0, 8), // private class A
        cidr(127, 0, 0, 0, 8), // loopback
        cidr(169, 254, 0, 0, 16), // link-local
        cidr(172, 16, 0, 0, 12), // private class B
        cidr(192, 168, 0, 0, 16), // private class C
        cidr(224, 0, 0, 0, 4), // multicast
        cidr(240, 0, 0, 0, 4), // reserved
    )

    /** The whole default route. */
    val DEFAULT: List<Route> = listOf(Route(0, 0))

    /** Minimal covering set of the default route minus the private ranges. */
    val BYPASS_PRIVATE: List<Route> by lazy {
        buildList { subtract(Route(0, 0), this) }
    }

    /**
     * Collects the parts of [route] that do not overlap the excluded ranges into [output].
     *
     * Fully excluded routes are discarded; partially overlapping ones are split in two
     * and processed recursively, so the result is naturally the minimum number of routes
     * covering the same address space.
     */
    private fun subtract(route: Route, output: MutableList<Route>) {
        if (EXCLUDED.any { route.isContainedIn(it) }) return
        if (EXCLUDED.none { route.overlaps(it) }) {
            output += route
            return
        }
        // Still overlapping but not fully covered: refine one level and check again
        if (route.prefixLength >= 32) return
        val childPrefix = route.prefixLength + 1
        val step = 1 shl (32 - childPrefix)
        subtract(Route(route.address, childPrefix), output)
        subtract(Route(route.address + step, childPrefix), output)
    }

    private fun Route.mask(): Int =
        if (prefixLength == 0) 0 else (-1 shl (32 - prefixLength))

    private fun Route.isContainedIn(other: Route): Boolean =
        prefixLength >= other.prefixLength && (address and other.mask()) == other.address

    private fun Route.overlaps(other: Route): Boolean {
        val shared = if (prefixLength < other.prefixLength) mask() else other.mask()
        return (address and shared) == (other.address and shared)
    }

    private fun cidr(a: Int, b: Int, c: Int, d: Int, prefix: Int): Route =
        Route((a shl 24) or (b shl 16) or (c shl 8) or d, prefix)
}
