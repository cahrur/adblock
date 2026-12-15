package com.mudahdeal.adblock

import com.mudahdeal.adblock.dns.DnsMessage
import com.mudahdeal.adblock.dns.DnsQuestion
import com.mudahdeal.adblock.dns.UdpPacket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class DnsTest {
    private val question = DnsQuestion()

    private fun query(domain: String, type: Int) = ByteArrayOutputStream().apply {
        write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        domain.split('.').forEach { write(it.length); write(it.toByteArray()) }
        write(byteArrayOf(0, 0, type.toByte(), 0, 1))
    }.toByteArray()

    @Test
    fun parsesNameAsLowerCase() {
        val message = query("Ads.Example.COM", DnsMessage.TYPE_A)
        assertTrue(question.parse(message, 0, message.size))
        assertEquals("ads.example.com", question.nameAsString())
        assertEquals(message.size, question.endOffset)
    }

    @Test
    fun rejectsEveryTruncatedQuery() {
        val message = query("ads.example.com", DnsMessage.TYPE_A)
        for (length in 0 until message.size) assertFalse(question.parse(message, 0, length))
    }

    @Test
    fun rejectsCompressionPointerInQuestion() {
        val message = query("ads.example.com", DnsMessage.TYPE_A)
        message[DnsMessage.HEADER_SIZE] = 0xC0.toByte()
        assertFalse(question.parse(message, 0, message.size))
    }

    @Test
    fun blockedReplyHasZeroAddressForAAndAaaa() {
        for ((type, size) in listOf(DnsMessage.TYPE_A to 4, DnsMessage.TYPE_AAAA to 16, 65 to 0)) {
            val message = query("ads.example.com", type)
            question.parse(message, 0, message.size)
            val target = ByteArray(512) { 0x7F }
            val length = DnsMessage.writeBlockedReply(message, 0, question, target, 0)
            assertEquals(0x1234, DnsMessage.id(target, 0))
            assertTrue(DnsMessage.isResponse(target, 0))
            assertEquals(if (size > 0) 1 else 0, target[7].toInt())
            assertEquals(message.size + if (size > 0) 12 + size else 0, length)
            assertTrue(target.slice(length - size until length).all { it.toInt() == 0 })
        }
    }

    @Test
    fun replyHeadersAreValid() {
        val packet = ByteArray(100)
        val length = UdpPacket.writeReplyHeaders(packet, 40, 0x0A6FDE02, 0x0A6FDE01, 40000)
        assertEquals(68, length)
        assertEquals(0, UdpPacket.ipChecksum(packet))
        assertEquals(0x0A6FDE02, UdpPacket.sourceAddress(packet))
        assertEquals(0x0A6FDE01, UdpPacket.destinationAddress(packet))
    }

    @Test
    fun acceptsOnlyDnsPackets() {
        val packet = ByteArray(60)
        UdpPacket.writeReplyHeaders(packet, 32, 1, 2, UdpPacket.DNS_PORT)
        assertEquals(UdpPacket.HEADERS_SIZE, UdpPacket.dnsPayloadOffset(packet, 60))
        assertEquals(-1, UdpPacket.dnsPayloadOffset(packet, 10))
        packet[9] = 6
        assertEquals(-1, UdpPacket.dnsPayloadOffset(packet, 60))
    }
}
