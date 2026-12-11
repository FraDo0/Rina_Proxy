package io.github.frado0.rinaproxy.vpn.net

/** A connection 4-tuple, used as the session table key. */
data class SessionKey(
    val sourceIp: Int,
    val sourcePort: Int,
    val destIp: Int,
    val destPort: Int,
) {
    override fun toString(): String =
        "${sourceIp.toIpv4String()}:$sourcePort → ${destIp.toIpv4String()}:$destPort"
}

/**
 * Sequence numbers are cyclic modulo 2^32 and cannot be compared directly.
 * Order is judged by the 32-bit signed difference, which handles wraparound correctly.
 */
internal fun seqLessThan(a: Long, b: Long): Boolean = (a - b).toInt() < 0

internal fun seqLessOrEqual(a: Long, b: Long): Boolean = (a - b).toInt() <= 0

/** Advances the sequence number by [delta] bytes, staying within the 32-bit range. */
internal fun seqAdvance(seq: Long, delta: Int): Long = (seq + delta) and 0xFFFFFFFFL
