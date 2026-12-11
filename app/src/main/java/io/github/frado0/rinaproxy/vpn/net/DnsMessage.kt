package io.github.frado0.rinaproxy.vpn.net

/** The question section of a DNS query. */
data class DnsQuestion(val name: String, val type: Int) {
    val typeName: String
        get() = when (type) {
            TYPE_A -> "A"
            TYPE_AAAA -> "AAAA"
            TYPE_CNAME -> "CNAME"
            TYPE_HTTPS -> "HTTPS"
            TYPE_TXT -> "TXT"
            TYPE_PTR -> "PTR"
            else -> "TYPE$type"
        }

    companion object {
        const val TYPE_A = 1
        const val TYPE_CNAME = 5
        const val TYPE_PTR = 12
        const val TYPE_TXT = 16
        const val TYPE_AAAA = 28
        const val TYPE_HTTPS = 65
    }
}

/**
 * Minimal DNS message reader.
 *
 * Extracts two things: the queried domain name and the A records in the answer.
 * The latter feeds an IP → domain reverse-lookup table so connection logs can show
 * a domain name instead of a bare IP.
 */
object DnsMessage {

    private const val HEADER_SIZE = 12
    private const val MAX_POINTER_JUMPS = 16

    /** Reads the first Question; returns null for anything that is not a valid query. */
    fun readQuestion(data: ByteArray, offset: Int, length: Int): DnsQuestion? {
        if (length < HEADER_SIZE + 5) return null
        val end = offset + length
        val questionCount = data.u16(offset + 4)
        if (questionCount < 1) return null

        val (name, afterName) = readName(data, offset + HEADER_SIZE, offset, end) ?: return null
        if (afterName + 4 > end) return null
        return DnsQuestion(name, data.u16(afterName))
    }

    /** Reads all A records in the answer, returning domain → IPv4 pairs. */
    fun readAnswers(data: ByteArray, offset: Int, length: Int): List<Pair<String, Int>> {
        if (length < HEADER_SIZE) return emptyList()
        val end = offset + length
        val questionCount = data.u16(offset + 4)
        val answerCount = data.u16(offset + 6)
        if (answerCount < 1) return emptyList()

        var cursor = offset + HEADER_SIZE
        repeat(questionCount) {
            val (_, next) = readName(data, cursor, offset, end) ?: return emptyList()
            cursor = next + 4 // QTYPE + QCLASS
            if (cursor > end) return emptyList()
        }

        val results = mutableListOf<Pair<String, Int>>()
        repeat(answerCount) {
            val (name, afterName) = readName(data, cursor, offset, end) ?: return results
            if (afterName + 10 > end) return results
            val type = data.u16(afterName)
            val dataLength = data.u16(afterName + 8)
            val recordStart = afterName + 10
            if (recordStart + dataLength > end) return results
            if (type == DnsQuestion.TYPE_A && dataLength == 4) {
                results += name to data.ipv4(recordStart)
            }
            cursor = recordStart + dataLength
        }
        return results
    }

    /**
     * Reads a possibly compressed domain name.
     *
     * @return the name and "the position after the name"; when a compression pointer is
     * encountered, the latter points just past the pointer itself, not past the jump target.
     */
    private fun readName(
        data: ByteArray,
        start: Int,
        messageStart: Int,
        end: Int,
    ): Pair<String, Int>? {
        val builder = StringBuilder()
        var cursor = start
        var afterName = -1
        var jumps = 0

        while (cursor < end) {
            val labelLength = data.u8(cursor)
            when {
                labelLength == 0 -> {
                    if (afterName < 0) afterName = cursor + 1
                    return builder.toString() to afterName
                }
                // Top two bits 11 mean a compression pointer to elsewhere in the message
                (labelLength and 0xC0) == 0xC0 -> {
                    if (cursor + 1 >= end) return null
                    if (++jumps > MAX_POINTER_JUMPS) return null // guards against cyclic pointers
                    if (afterName < 0) afterName = cursor + 2
                    cursor = messageStart + (((labelLength and 0x3F) shl 8) or data.u8(cursor + 1))
                    if (cursor < messageStart || cursor >= end) return null
                }

                else -> {
                    val labelStart = cursor + 1
                    if (labelStart + labelLength > end) return null
                    if (builder.isNotEmpty()) builder.append('.')
                    builder.append(String(data, labelStart, labelLength, Charsets.US_ASCII))
                    cursor = labelStart + labelLength
                }
            }
        }
        return null
    }
}
