package com.mudahdeal.adblock.filter

import java.io.File
import java.io.RandomAccessFile
import java.nio.LongBuffer
import java.nio.channels.FileChannel

/** Kumpulan hash domain terurut. Dipetakan langsung dari file sehingga tidak membebani heap. */
class Blocklist private constructor(private val hashes: LongBuffer) {
    val size: Int get() = hashes.limit()

    fun contains(hash: Long): Boolean {
        var low = 0
        var high = size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val value = hashes.get(middle)
            when {
                value < hash -> low = middle + 1
                value > hash -> high = middle - 1
                else -> return true
            }
        }
        return false
    }

    companion object {
        val EMPTY = Blocklist(LongBuffer.allocate(0))

        fun open(file: File): Blocklist = RandomAccessFile(file, "r").use {
            Blocklist(it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.length()).asLongBuffer())
        }
    }
}
