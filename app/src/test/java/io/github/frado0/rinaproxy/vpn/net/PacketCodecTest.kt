package io.github.frado0.rinaproxy.vpn.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Build → parse round-trip tests.
 * Checksum self-checks use a property of the one's complement sum: re-summing the whole
 * segment including the checksum field must yield 0.
 */
class PacketCodecTest {

    private val sourceIp = (10 shl 24) or (0 shl 16) or (0 shl 8) or 1
    private val destIp = (93 shl 24) or (184 shl 16) or (216 shl 8) or 34

    @Test
    fun `TCP packet round-trips with identical fields`() {
        val buffer = ByteArray(1500)
        val payload = "GET / HTTP/1.1\r\n\r\n".toByteArray()
        val size = PacketBuilder.writeTcp(
            output = buffer,
            sourceIp = sourceIp,
            sourcePort = 443,
            destIp = destIp,
            destPort = 51234,
            sequence = 0xFFFF_FFF0L,
            acknowledgment = 12345L,
            flags = TcpHeader.ACK or TcpHeader.PSH,
            window = 65535,
            payload = payload,
            payloadOffset = 0,
            payloadLength = payload.size,
        )

        val ip = Ipv4Header.parse(buffer, size)
        assertNotNull(ip)
        ip!!
        assertEquals(PROTO_TCP, ip.protocol)
        assertEquals(sourceIp, ip.sourceIp)
        assertEquals(destIp, ip.destIp)
        assertEquals(size, ip.totalLength)

        val tcp = TcpHeader.parse(buffer, ip.headerLength, ip.payloadLength)
        assertNotNull(tcp)
        tcp!!
        assertEquals(443, tcp.sourcePort)
        assertEquals(51234, tcp.destPort)
        assertEquals(0xFFFF_FFF0L, tcp.sequence)
        assertEquals(12345L, tcp.acknowledgment)
        assertTrue(tcp.isAck)
        assertEquals(65535, tcp.window)

        val payloadOffset = ip.headerLength + tcp.dataOffset
        assertEquals(payload.size, size - payloadOffset)
        assertEquals(
            String(payload),
            String(buffer, payloadOffset, payload.size),
        )
    }

    @Test
    fun `IPv4 header checksum is self-consistent`() {
        val buffer = ByteArray(1500)
        val size = PacketBuilder.writeTcp(
            output = buffer,
            sourceIp = sourceIp,
            sourcePort = 80,
            destIp = destIp,
            destPort = 40000,
            sequence = 1,
            acknowledgment = 1,
            flags = TcpHeader.ACK,
            window = 8192,
        )
        assertEquals(40, size)
        // Re-sum including the checksum field; after inversion it must reach zero
        assertEquals(0, Checksum.compute(buffer, 0, Ipv4Header.MIN_SIZE))
    }

    @Test
    fun `TCP checksum is self-consistent`() {
        val buffer = ByteArray(1500)
        val payload = ByteArray(101) { it.toByte() } // odd length, covers the zero-padding branch
        val size = PacketBuilder.writeTcp(
            output = buffer,
            sourceIp = sourceIp,
            sourcePort = 8080,
            destIp = destIp,
            destPort = 1234,
            sequence = 7,
            acknowledgment = 9,
            flags = TcpHeader.ACK,
            window = 4096,
            payload = payload,
            payloadOffset = 0,
            payloadLength = payload.size,
        )
        val tcpLength = size - Ipv4Header.MIN_SIZE
        val pseudo = Checksum.pseudoHeaderSum(sourceIp, destIp, PROTO_TCP, tcpLength)
        assertEquals(0, Checksum.compute(buffer, Ipv4Header.MIN_SIZE, tcpLength, pseudo))
    }

    @Test
    fun `SYN-ACK carries the MSS option`() {
        val buffer = ByteArray(1500)
        val size = PacketBuilder.writeTcp(
            output = buffer,
            sourceIp = sourceIp,
            sourcePort = 443,
            destIp = destIp,
            destPort = 55555,
            sequence = 100,
            acknowledgment = 200,
            flags = TcpHeader.SYN or TcpHeader.ACK,
            window = 65535,
            mss = 1460,
        )
        val ip = Ipv4Header.parse(buffer, size)!!
        val tcp = TcpHeader.parse(buffer, ip.headerLength, ip.payloadLength)!!
        assertEquals(24, tcp.dataOffset) // 20-byte header + 4-byte MSS option
        assertTrue(tcp.isSyn && tcp.isAck)
        val optionOffset = ip.headerLength + TcpHeader.MIN_SIZE
        assertEquals(2, buffer[optionOffset].toInt()) // kind = MSS
        assertEquals(4, buffer[optionOffset + 1].toInt()) // length
        assertEquals(1460, buffer.u16(optionOffset + 2))
    }

    @Test
    fun `UDP packet round-trips with identical fields`() {
        val buffer = ByteArray(1500)
        val payload = ByteArray(53) { (it * 7).toByte() }
        val size = PacketBuilder.writeUdp(
            output = buffer,
            sourceIp = sourceIp,
            sourcePort = 53,
            destIp = destIp,
            destPort = 40404,
            payload = payload,
            payloadOffset = 0,
            payloadLength = payload.size,
        )

        val ip = Ipv4Header.parse(buffer, size)!!
        assertEquals(PROTO_UDP, ip.protocol)
        val udp = UdpHeader.parse(buffer, ip.headerLength, ip.payloadLength)!!
        assertEquals(53, udp.sourcePort)
        assertEquals(40404, udp.destPort)
        assertEquals(payload.size, udp.payloadLength)

        val udpLength = size - Ipv4Header.MIN_SIZE
        val pseudo = Checksum.pseudoHeaderSum(sourceIp, destIp, PROTO_UDP, udpLength)
        assertEquals(0, Checksum.compute(buffer, Ipv4Header.MIN_SIZE, udpLength, pseudo))
    }

    @Test
    fun `fragmented and non-IPv4 packets are rejected`() {
        val buffer = ByteArray(1500)
        PacketBuilder.writeTcp(
            output = buffer,
            sourceIp = sourceIp,
            sourcePort = 1,
            destIp = destIp,
            destPort = 2,
            sequence = 0,
            acknowledgment = 0,
            flags = TcpHeader.ACK,
            window = 100,
        )
        // Set the MF flag to simulate fragmentation
        buffer.putU16(6, 0x2000)
        assertNull(Ipv4Header.parse(buffer, 40))

        // Change the version to 6
        buffer.putU8(0, 0x65)
        assertNull(Ipv4Header.parse(buffer, 40))
    }

    @Test
    fun `sequence number wraparound compares correctly`() {
        assertTrue(seqLessThan(0xFFFF_FFF0L, 0x0000_0010L)) // across the wraparound point
        assertTrue(seqLessThan(100L, 200L))
        assertTrue(!seqLessThan(200L, 100L))
        assertEquals(0x0000_0004L, seqAdvance(0xFFFF_FFFFL, 5))
        assertTrue(seqLessOrEqual(500L, 500L))
    }
}
