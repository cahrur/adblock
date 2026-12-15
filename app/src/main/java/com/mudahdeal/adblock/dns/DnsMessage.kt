package com.mudahdeal.adblock.dns

/** Operasi pada pesan DNS mentah (RFC 1035). */
object DnsMessage {
    const val HEADER_SIZE = 12
    const val TYPE_A = 1
    const val TYPE_AAAA = 28

    private const val FLAG_RESPONSE = 0x8000
    private const val FLAG_TRUNCATED = 0x0200
    private const val FLAG_RECURSION_DESIRED = 0x0100
    private const val FLAG_RECURSION_AVAILABLE = 0x0080
    private const val NAME_POINTER_TO_QUESTION = 0xC000 or HEADER_SIZE
    private const val CLASS_IN = 1
    private const val BLOCKED_TTL_SECONDS = 60

    fun id(message: ByteArray, offset: Int) = readUInt16(message, offset)

    fun setId(message: ByteArray, offset: Int, id: Int) = writeUInt16(message, offset, id)

    fun isResponse(message: ByteArray, offset: Int) =
        readUInt16(message, offset + 2) and FLAG_RESPONSE != 0

    fun isTruncated(message: ByteArray, offset: Int) =
        readUInt16(message, offset + 2) and FLAG_TRUNCATED != 0

    fun questionCount(message: ByteArray, offset: Int) = readUInt16(message, offset + 4)

    /**
     * Menulis jawaban untuk domain yang diblokir: 0.0.0.0 / :: untuk A / AAAA, kosong untuk tipe lain.
     * Dipilih daripada NXDOMAIN karena jawabannya di-cache Android, jadi SDK iklan tidak terus bertanya.
     */
    fun writeBlockedReply(
        query: ByteArray, queryOffset: Int, question: DnsQuestion, target: ByteArray, targetOffset: Int,
    ): Int {
        System.arraycopy(query, queryOffset, target, targetOffset, question.endOffset)
        val addressSize = when (question.type) {
            TYPE_A -> 4
            TYPE_AAAA -> 16
            else -> 0
        }
        val recursionDesired = readUInt16(query, queryOffset + 2) and FLAG_RECURSION_DESIRED
        writeUInt16(target, targetOffset + 2, FLAG_RESPONSE or recursionDesired or FLAG_RECURSION_AVAILABLE)
        writeUInt16(target, targetOffset + 6, if (addressSize > 0) 1 else 0)
        writeUInt16(target, targetOffset + 8, 0)
        writeUInt16(target, targetOffset + 10, 0)
        if (addressSize == 0) return question.endOffset
        val end = writeZeroAddress(target, targetOffset + question.endOffset, question.type, addressSize)
        return end - targetOffset
    }

    private fun writeZeroAddress(target: ByteArray, start: Int, type: Int, addressSize: Int): Int {
        writeUInt16(target, start, NAME_POINTER_TO_QUESTION)
        writeUInt16(target, start + 2, type)
        writeUInt16(target, start + 4, CLASS_IN)
        writeUInt16(target, start + 6, 0)
        writeUInt16(target, start + 8, BLOCKED_TTL_SECONDS)
        writeUInt16(target, start + 10, addressSize)
        target.fill(0, start + 12, start + 12 + addressSize)
        return start + 12 + addressSize
    }
}
