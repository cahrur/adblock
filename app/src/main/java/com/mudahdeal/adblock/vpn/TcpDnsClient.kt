package com.mudahdeal.adblock.vpn

import com.mudahdeal.adblock.dns.UdpPacket
import java.io.DataInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Mengulang permintaan lewat TCP ketika jawaban UDP terpotong (RFC 7766). */
object TcpDnsClient {
    private const val TIMEOUT_MS = 4_000

    fun query(server: InetAddress, message: ByteArray): ByteArray = Socket().use { socket ->
        socket.soTimeout = TIMEOUT_MS
        socket.connect(InetSocketAddress(server, UdpPacket.DNS_PORT), TIMEOUT_MS)
        val frame = ByteArray(message.size + 2)
        frame[0] = (message.size ushr 8).toByte()
        frame[1] = message.size.toByte()
        message.copyInto(frame, 2)
        socket.getOutputStream().write(frame)
        val input = DataInputStream(socket.getInputStream())
        ByteArray(input.readUnsignedShort()).also(input::readFully)
    }
}
