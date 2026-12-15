package com.mudahdeal.adblock.filter

/**
 * FNV-1a 64-bit. Blocklist disimpan sebagai hash, bukan teks: 240 ribu domain cukup ~2 MB,
 * dan peluang dua domain berbeda bertabrakan praktis nol.
 */
object DomainHash {
    private const val OFFSET_BASIS = -0x340d631b7bdddcdbL
    private const val PRIME = 0x100000001b3L

    fun of(source: ByteArray, start: Int, end: Int): Long {
        var hash = OFFSET_BASIS
        for (i in start until end) hash = (hash xor (source[i].toLong() and 0xFF)) * PRIME
        return hash
    }

    fun of(domain: String): Long = domain.lowercase().toByteArray(Charsets.ISO_8859_1).let { of(it, 0, it.size) }
}
