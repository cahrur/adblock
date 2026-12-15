package com.mudahdeal.adblock.dns

/**
 * Pertanyaan DNS hasil parsing. Objek ini dipakai ulang untuk setiap paket supaya jalur utama
 * tidak mengalokasikan memori.
 */
class DnsQuestion {
    /** Nama domain huruf kecil dalam bentuk teks, misalnya "ads.example.com". */
    val name = ByteArray(MAX_NAME_LENGTH)
    var nameLength = 0
        private set
    var type = 0
        private set

    /** Panjang header + bagian pertanyaan di dalam pesan DNS. */
    var endOffset = 0
        private set

    fun parse(message: ByteArray, offset: Int, length: Int): Boolean {
        if (length < DnsMessage.HEADER_SIZE || DnsMessage.questionCount(message, offset) != 1) return false
        val limit = offset + length
        var position = offset + DnsMessage.HEADER_SIZE
        nameLength = 0
        while (true) {
            if (position >= limit) return false
            val labelLength = message[position++].toInt() and 0xFF
            if (labelLength == 0) break
            if (labelLength > MAX_LABEL_LENGTH || position + labelLength > limit) return false
            if (!appendLabel(message, position, labelLength)) return false
            position += labelLength
        }
        if (position + TYPE_AND_CLASS_SIZE > limit) return false
        type = readUInt16(message, position)
        endOffset = position + TYPE_AND_CLASS_SIZE - offset
        return true
    }

    fun nameAsString() = String(name, 0, nameLength, Charsets.ISO_8859_1)

    private fun appendLabel(source: ByteArray, start: Int, length: Int): Boolean {
        val separator = if (nameLength == 0) 0 else 1
        if (nameLength + separator + length > MAX_NAME_LENGTH) return false
        if (separator == 1) name[nameLength++] = DOT
        for (i in start until start + length) name[nameLength++] = toLowerCase(source[i])
        return true
    }

    private companion object {
        const val MAX_NAME_LENGTH = 255
        const val MAX_LABEL_LENGTH = 63
        const val TYPE_AND_CLASS_SIZE = 4
        const val DOT = '.'.code.toByte()
    }
}

internal fun toLowerCase(byte: Byte): Byte =
    if (byte in 'A'.code..'Z'.code) (byte + 32).toByte() else byte

internal fun readUInt16(source: ByteArray, offset: Int): Int =
    ((source[offset].toInt() and 0xFF) shl 8) or (source[offset + 1].toInt() and 0xFF)

internal fun writeUInt16(target: ByteArray, offset: Int, value: Int) {
    target[offset] = (value ushr 8).toByte()
    target[offset + 1] = value.toByte()
}
