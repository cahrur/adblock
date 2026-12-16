package com.mudahdeal.adblock.filter

import com.mudahdeal.adblock.dns.toLowerCase
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Mengubah daftar domain (satu per baris, '#' untuk komentar) menjadi file hash terurut.
 * Isi daftar hanya dibaca sebagai teks; baris yang bukan domain dibuang dan tidak ada yang dijalankan.
 */
class BlocklistCompiler(private val exceptions: ListExceptions? = null) {
    private var hashes = LongArray(INITIAL_CAPACITY)
    private var count = 0
    private val line = ByteArray(MAX_LINE_LENGTH)

    @Throws(IOException::class)
    fun add(input: InputStream) {
        var totalBytes = 0L
        val buffer = ByteArray(BUFFER_SIZE)
        var lineLength = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            totalBytes += read
            if (totalBytes > MAX_BYTES) throw IOException("Daftar terlalu besar")
            for (i in 0 until read) {
                val byte = buffer[i]
                if (byte == NEW_LINE) {
                    addLine(lineLength)
                    lineLength = 0
                } else {
                    if (lineLength < MAX_LINE_LENGTH) line[lineLength] = toLowerCase(byte)
                    lineLength++
                }
            }
        }
        addLine(lineLength)
    }

    /** Menulis hasil ke [target] dan mengembalikan jumlah domain unik. */
    fun writeTo(target: File): Int {
        hashes.sort(0, count)
        var unique = 0
        DataOutputStream(target.outputStream().buffered(BUFFER_SIZE)).use { output ->
            for (i in 0 until count) {
                if (i > 0 && hashes[i] == hashes[i - 1]) continue
                output.writeLong(hashes[i])
                unique++
            }
        }
        return unique
    }

    private fun addLine(rawLength: Int) {
        val length = if (rawLength in 1..MAX_LINE_LENGTH && line[rawLength - 1] == CARRIAGE_RETURN) rawLength - 1 else rawLength
        if (!isDomain(length)) return
        val hash = DomainHash.of(line, 0, length)
        if (exceptions?.contains(line, length, hash) == true) return
        if (count == hashes.size) hashes = hashes.copyOf(count * 2)
        hashes[count++] = hash
    }

    /** Menolak komentar dan isi non-domain, misalnya halaman login Wi-Fi yang ikut terunduh. */
    private fun isDomain(length: Int): Boolean {
        if (length !in 3..MAX_LINE_LENGTH) return false
        var hasDot = false
        for (i in 0 until length) {
            when (line[i].toInt().toChar()) {
                '.' -> hasDot = true
                in 'a'..'z', in '0'..'9', '-', '_' -> Unit
                else -> return false
            }
        }
        return hasDot
    }

    private companion object {
        const val INITIAL_CAPACITY = 1 shl 18
        const val BUFFER_SIZE = 1 shl 16
        const val MAX_LINE_LENGTH = 253
        const val MAX_BYTES = 32L * 1024 * 1024
        const val NEW_LINE = '\n'.code.toByte()
        const val CARRIAGE_RETURN = '\r'.code.toByte()
    }
}
