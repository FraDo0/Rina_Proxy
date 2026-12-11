package io.github.frado0.rinaproxy.vpn.net

/**
 * IP → domain reverse-lookup table, fed by DNS answers that pass through the tunnel.
 *
 * The tunnel only sees destination IPs; this table lets connection logs show
 * `github.com:443` instead of the uninformative `140.82.121.4:443`.
 */
object HostRegistry {

    private const val CAPACITY = 512

    private val lock = Any()

    // accessOrder = true makes the LinkedHashMap evict by access order, i.e. recently used names stay longer
    private val names = object : LinkedHashMap<Int, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>): Boolean =
            size > CAPACITY
    }

    fun remember(address: Int, name: String) {
        if (name.isEmpty()) return
        synchronized(lock) { names[address] = name }
    }

    fun lookup(address: Int): String? = synchronized(lock) { names[address] }

    /** Uses the domain name when known, otherwise falls back to dotted-decimal. */
    fun describe(address: Int, port: Int): String = "${lookup(address) ?: address.toIpv4String()}:$port"

    fun clear() {
        synchronized(lock) { names.clear() }
    }
}
