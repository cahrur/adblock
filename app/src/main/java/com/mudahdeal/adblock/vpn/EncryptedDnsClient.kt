package com.mudahdeal.adblock.vpn

import com.mudahdeal.adblock.dns.DnsMessage
import java.io.DataInputStream
import java.io.IOException
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Mengirim permintaan DNS lewat satu koneksi TLS yang dipakai bersama. Koneksi ditutup setelah menganggur
 * supaya radio HP bisa tidur, dan permintaan yang belum terjawab dikirim ulang bila koneksinya putus.
 */
class EncryptedDnsClient(
    private val connect: () -> Socket,
    private val onReply: (ByteArray) -> Unit,
    private val onHealthChanged: (Boolean) -> Unit,
) {
    private class Query(val message: ByteArray, val createdAt: Long) {
        var sentAt = NOT_SENT
        var attempts = 0
    }

    private class Connection(val socket: Socket) {
        @Volatile
        var lastReadAt = now()
    }

    private val waiting = LinkedHashMap<Int, Query>()
    private val executor = ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS, LinkedBlockingQueue())
        .apply { allowCoreThreadTimeOut(true) }

    @Volatile
    private var connection: Connection? = null

    @Volatile
    private var isClosed = false

    @Volatile
    private var failedConnects = 0
    private var retryAt = 0L

    fun send(message: ByteArray) {
        synchronized(waiting) {
            waiting[DnsMessage.id(message, 0)] = Query(message, now())
            if (waiting.size > MAX_WAITING) waiting.remove(waiting.keys.first())
        }
        execute(::flush)
    }

    /** Dipanggil saat HP berpindah jaringan; koneksi lama sudah tidak berlaku. */
    fun reconnect() = execute {
        disconnect()
        retryAt = 0
        flush()
    }

    fun close() {
        isClosed = true
        connection?.let(::closeQuietly)
        executor.shutdownNow()
    }

    private fun flush() {
        repeat(MAX_ATTEMPTS) {
            if (takeUnsent(markSent = false).isEmpty()) return
            val active = usableConnection() ?: return
            try {
                takeUnsent(markSent = true).forEach { writeFrame(active.socket, it.message) }
                return
            } catch (e: IOException) {
                disconnect()
            }
        }
    }

    private fun takeUnsent(markSent: Boolean): List<Query> = synchronized(waiting) {
        val now = now()
        waiting.values.removeAll { now - it.createdAt > EXPIRES_AFTER_MS || (it.sentAt == NOT_SENT && it.attempts >= MAX_ATTEMPTS) }
        waiting.values.filter { it.sentAt == NOT_SENT }.onEach {
            if (markSent) {
                it.sentAt = now
                it.attempts++
            }
        }
    }

    private fun usableConnection(): Connection? {
        connection?.let { if (isUnresponsive(it)) disconnect() else return it }
        if (now() < retryAt) {
            synchronized(waiting) { waiting.clear() }
            return null
        }
        return try {
            open()
        } catch (e: IOException) {
            retryAt = now() + RETRY_DELAY_MS
            synchronized(waiting) { waiting.clear() }
            if (++failedConnects >= FAILURES_BEFORE_WARNING) onHealthChanged(false)
            null
        }
    }

    private fun open(): Connection? {
        val opened = Connection(connect())
        opened.socket.soTimeout = IDLE_TIMEOUT_MS
        connection = opened
        if (isClosed) {
            closeQuietly(opened)
            return null
        }
        thread(name = "dns-tls-reader", isDaemon = true) { readReplies(opened) }
        return opened
    }

    private fun readReplies(source: Connection) {
        try {
            val input = DataInputStream(source.socket.getInputStream().buffered())
            while (true) {
                val reply = ByteArray(input.readUnsignedShort()).also(input::readFully)
                if (reply.size < DnsMessage.HEADER_SIZE) continue
                source.lastReadAt = now()
                failedConnects = 0
                synchronized(waiting) { waiting.remove(DnsMessage.id(reply, 0)) }
                onHealthChanged(true)
                onReply(reply)
            }
        } catch (e: IOException) {
            // Ditutup server atau menganggur: normal. Yang belum terjawab dikirim ulang lewat koneksi baru.
            closeQuietly(source)
            execute {
                if (connection === source) {
                    disconnect()
                    flush()
                }
            }
        }
    }

    /** Koneksi bisa mati tanpa kabar, misalnya setelah HP lama tertidur. */
    private fun isUnresponsive(target: Connection): Boolean = synchronized(waiting) {
        waiting.values.any {
            it.sentAt != NOT_SENT && it.sentAt > target.lastReadAt && now() - it.sentAt > UNRESPONSIVE_AFTER_MS
        }
    }

    private fun disconnect() {
        connection?.let(::closeQuietly)
        connection = null
        synchronized(waiting) { waiting.values.forEach { it.sentAt = NOT_SENT } }
    }

    private fun writeFrame(socket: Socket, message: ByteArray) {
        val frame = ByteArray(message.size + 2)
        frame[0] = (message.size ushr 8).toByte()
        frame[1] = message.size.toByte()
        message.copyInto(frame, 2)
        socket.getOutputStream().write(frame)
    }

    private fun closeQuietly(target: Connection) {
        try {
            target.socket.close()
        } catch (e: IOException) {
            // Koneksi memang sudah putus.
        }
    }

    private fun execute(task: () -> Unit) {
        try {
            executor.execute(task)
        } catch (e: RejectedExecutionException) {
            // Client sudah ditutup.
        }
    }

    private companion object {
        const val NOT_SENT = -1L
        const val MAX_WAITING = 256
        const val MAX_ATTEMPTS = 2
        const val EXPIRES_AFTER_MS = 5_000L
        const val UNRESPONSIVE_AFTER_MS = 2_000L
        const val RETRY_DELAY_MS = 1_000L
        const val IDLE_TIMEOUT_MS = 20_000
        const val FAILURES_BEFORE_WARNING = 2

        fun now() = System.nanoTime() / 1_000_000
    }
}
