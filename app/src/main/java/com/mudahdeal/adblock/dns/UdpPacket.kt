package com.mudahdeal.adblock.dns

/** Membaca dan menulis paket IPv4/UDP yang lewat di antarmuka VPN. */
object UdpPacket {
    const val HEADERS_SIZE = 28
    const val DNS_PORT = 53

    private const val IP_HEADER_SIZE = 20
    private const val UDP_HEADER_SIZE = 8
    private const val PROTOCOL_UDP = 17
    private const val VERSION_4_HEADER_20 = 0x45
    private const val TIME_TO_LIVE = 64
    private const val FRAGMENT_MASK = 0x3FFF

    /** Mengembalikan posisi payload, atau -1 jika paket bukan permintaan DNS IPv4/UDP yang utuh. */
    fun dnsPayloadOffset(packet: ByteArray, length: Int): Int {
        if (length < HEADERS_SIZE || (packet[0].toInt() ushr 4) and 0xF != 4) return -1
        val headerSize = (packet[0].toInt() and 0xF) * 4
        val payloadOffset = headerSize + UDP_HEADER_SIZE
        val isWholeUdp = headerSize >= IP_HEADER_SIZE && payloadOffset <= length &&
            packet[9].toInt() == PROTOCOL_UDP && readUInt16(packet, 6) and FRAGMENT_MASK == 0
        if (!isWholeUdp || readUInt16(packet, headerSize + 2) != DNS_PORT) return -1
        return payloadOffset
    }

    fun sourceAddress(packet: ByteArray) = readInt32(packet, 12)

    fun destinationAddress(packet: ByteArray) = readInt32(packet, 16)

    fun sourcePort(packet: ByteArray, payloadOffset: Int) = readUInt16(packet, payloadOffset - UDP_HEADER_SIZE)

    /** Melengkapi header untuk payload yang sudah ditulis mulai [HEADERS_SIZE]; mengembalikan panjang paket. */
    fun writeReplyHeaders(
        packet: ByteArray, payloadLength: Int, serverAddress: Int, clientAddress: Int, clientPort: Int,
    ): Int {
        val totalLength = HEADERS_SIZE + payloadLength
        packet.fill(0, 0, HEADERS_SIZE)
        packet[0] = VERSION_4_HEADER_20.toByte()
        writeUInt16(packet, 2, totalLength)
        packet[8] = TIME_TO_LIVE.toByte()
        packet[9] = PROTOCOL_UDP.toByte()
        writeInt32(packet, 12, serverAddress)
        writeInt32(packet, 16, clientAddress)
        writeUInt16(packet, 10, ipChecksum(packet))
        writeUInt16(packet, IP_HEADER_SIZE, DNS_PORT)
        writeUInt16(packet, IP_HEADER_SIZE + 2, clientPort)
        // Checksum UDP dibiarkan 0: sah untuk IPv4, dan paket ini tidak pernah keluar dari perangkat.
        writeUInt16(packet, IP_HEADER_SIZE + 4, UDP_HEADER_SIZE + payloadLength)
        return totalLength
    }

    internal fun ipChecksum(packet: ByteArray): Int {
        var sum = 0
        for (i in 0 until IP_HEADER_SIZE step 2) sum += readUInt16(packet, i)
        while (sum ushr 16 != 0) sum = (sum and 0xFFFF) + (sum ushr 16)
        return sum.inv() and 0xFFFF
    }

    private fun readInt32(source: ByteArray, offset: Int) =
        (readUInt16(source, offset) shl 16) or readUInt16(source, offset + 2)

    private fun writeInt32(target: ByteArray, offset: Int, value: Int) {
        writeUInt16(target, offset, value ushr 16)
        writeUInt16(target, offset + 2, value and 0xFFFF)
    }
}
