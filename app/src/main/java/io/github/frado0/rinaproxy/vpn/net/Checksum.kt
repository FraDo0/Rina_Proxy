package io.github.frado0.rinaproxy.vpn.net

/** 16-bit one's complement sum as defined by RFC 1071. */
object Checksum {

    /** Computes the one's complement sum over [length] bytes; [initial] continues the sum from a pseudo-header. */
    fun compute(data: ByteArray, offset: Int, length: Int, initial: Long = 0L): Int {
        var sum = initial
        var index = offset
        val end = offset + length
        while (index + 1 < end) {
            sum += data.u16(index)
            index += 2
        }
        // For odd lengths, the final byte is zero-padded and aligned to the high byte
        if (index < end) sum += data.u8(index) shl 8
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    /** Pseudo-header covered by the TCP/UDP checksum: source address, dest address, protocol number and transport length. */
    fun pseudoHeaderSum(sourceIp: Int, destIp: Int, protocol: Int, transportLength: Int): Long {
        var sum = 0L
        sum += ((sourceIp ushr 16) and 0xFFFF).toLong()
        sum += (sourceIp and 0xFFFF).toLong()
        sum += ((destIp ushr 16) and 0xFFFF).toLong()
        sum += (destIp and 0xFFFF).toLong()
        sum += protocol.toLong()
        sum += transportLength.toLong()
        return sum
    }
}
