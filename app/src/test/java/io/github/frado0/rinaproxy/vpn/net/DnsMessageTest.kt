package io.github.frado0.rinaproxy.vpn.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class DnsMessageTest {

    private fun header(
        questionCount: Int,
        answerCount: Int,
        flags: Int = 0x0100,
    ): ByteArray = ByteArrayOutputStream().apply {
        write(0x12); write(0x34) // ID
        write(flags ushr 8); write(flags and 0xFF)
        write(0); write(questionCount)
        write(0); write(answerCount)
        write(0); write(0) // NSCOUNT
        write(0); write(0) // ARCOUNT
    }.toByteArray()

    private fun labels(name: String): ByteArray = ByteArrayOutputStream().apply {
        name.split('.').forEach { label ->
            write(label.length)
            write(label.toByteArray(Charsets.US_ASCII))
        }
        write(0)
    }.toByteArray()

    private fun query(name: String, type: Int): ByteArray = ByteArrayOutputStream().apply {
        write(header(questionCount = 1, answerCount = 0))
        write(labels(name))
        write(0); write(type)
        write(0); write(1) // CLASS IN
    }.toByteArray()

    @Test
    fun `parses domain name and type from an A query`() {
        val packet = query("google.com", DnsQuestion.TYPE_A)
        val question = DnsMessage.readQuestion(packet, 0, packet.size)
        assertEquals("google.com", question?.name)
        assertEquals("A", question?.typeName)
    }

    @Test
    fun `parses AAAA and multi-level subdomains`() {
        val packet = query("play.googleapis.com", DnsQuestion.TYPE_AAAA)
        val question = DnsMessage.readQuestion(packet, 0, packet.size)
        assertEquals("play.googleapis.com", question?.name)
        assertEquals("AAAA", question?.typeName)
    }

    @Test
    fun `extracts A records from an answer using compression pointers`() {
        val packet = ByteArrayOutputStream().apply {
            write(header(questionCount = 1, answerCount = 1, flags = 0x8180))
            write(labels("example.com"))
            write(0); write(DnsQuestion.TYPE_A)
            write(0); write(1)
            // The answer's NAME uses a compression pointer back to the question section (offset 12)
            write(0xC0); write(0x0C)
            write(0); write(DnsQuestion.TYPE_A)
            write(0); write(1)
            write(0); write(0); write(1); write(0x2C) // TTL
            write(0); write(4) // RDLENGTH
            write(93); write(184); write(216); write(34)
        }.toByteArray()

        val answers = DnsMessage.readAnswers(packet, 0, packet.size)
        assertEquals(1, answers.size)
        assertEquals("example.com", answers[0].first)
        assertEquals("93.184.216.34", answers[0].second.toIpv4String())
    }

    @Test
    fun `skips non-A records`() {
        val packet = ByteArrayOutputStream().apply {
            write(header(questionCount = 1, answerCount = 1, flags = 0x8180))
            write(labels("example.com"))
            write(0); write(DnsQuestion.TYPE_AAAA)
            write(0); write(1)
            write(0xC0); write(0x0C)
            write(0); write(DnsQuestion.TYPE_AAAA)
            write(0); write(1)
            write(0); write(0); write(1); write(0x2C)
            write(0); write(16) // RDLENGTH for AAAA
            repeat(16) { write(0) }
        }.toByteArray()

        assertTrue(DnsMessage.readAnswers(packet, 0, packet.size).isEmpty())
    }

    @Test
    fun `malformed packets do not throw`() {
        assertNull(DnsMessage.readQuestion(ByteArray(4), 0, 4))
        assertNull(DnsMessage.readQuestion(ByteArray(0), 0, 0))
        // Label length out of bounds
        val truncated = ByteArrayOutputStream().apply {
            write(header(questionCount = 1, answerCount = 0))
            write(60) // claims a 60-byte label that is not actually there
            write("ab".toByteArray())
        }.toByteArray()
        assertNull(DnsMessage.readQuestion(truncated, 0, truncated.size))
    }

    @Test
    fun `self-referential compression pointer does not loop forever`() {
        val packet = ByteArrayOutputStream().apply {
            write(header(questionCount = 1, answerCount = 0))
            write(0xC0); write(0x0C) // points at its own location
            write(0); write(DnsQuestion.TYPE_A)
            write(0); write(1)
        }.toByteArray()

        // As long as it returns (null or an empty name), the jump limit took effect
        DnsMessage.readQuestion(packet, 0, packet.size)
    }

    @Test
    fun `reverse-lookup table stores by domain and evicts`() {
        HostRegistry.clear()
        val address = (140 shl 24) or (82 shl 16) or (121 shl 8) or 4
        HostRegistry.remember(address, "github.com")
        assertEquals("github.com", HostRegistry.lookup(address))
        assertEquals("github.com:443", HostRegistry.describe(address, 443))

        val unknown = (8 shl 24) or (8 shl 16) or (8 shl 8) or 8
        assertEquals("8.8.8.8:53", HostRegistry.describe(unknown, 53))
        HostRegistry.clear()
    }
}
