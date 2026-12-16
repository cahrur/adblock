package com.mudahdeal.adblock.vpn

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants.AF_INET6
import android.system.OsConstants.POLLIN
import android.system.OsConstants.SOCK_DGRAM
import android.system.StructPollfd
import android.util.Log
import com.mudahdeal.adblock.dns.DnsMessage
import com.mudahdeal.adblock.dns.DnsQuestion
import com.mudahdeal.adblock.dns.UdpPacket
import com.mudahdeal.adblock.filter.BlockCategory
import com.mudahdeal.adblock.filter.DomainFilter
import com.mudahdeal.adblock.filter.DomainHash
import java.io.FileDescriptor
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Inti aplikasi: satu thread yang tidur di poll() sampai ada permintaan DNS atau jawaban server.
 * Tidak ada thread per permintaan dan tidak ada timer, jadi CPU tidak terpakai saat HP menganggur.
 */
class DnsProxy(
    private val tunnel: FileDescriptor,
    private val filter: DomainFilter,
    private val onBlocked: (String, BlockCategory) -> Unit,
    private val onFailure: () -> Unit,
    encryptedServer: EncryptedDnsServer? = null,
    onEncryptedHealthChanged: (Boolean) -> Unit = {},
) : Runnable {
    private val wakePipe = Os.pipe()
    private val question = DnsQuestion()
    private val packet = ByteArray(MTU)
    private val reply = ByteArray(MTU)
    private val pending = PendingQueries()
    private val upstreams = UpstreamSelector()
    private val sender = InetSocketAddress(0)
    private val encryptedReplies = ConcurrentLinkedQueue<ByteArray>()
    private val encryptedClient = encryptedServer?.let {
        EncryptedDnsClient(it::connect, ::onEncryptedReply, onEncryptedHealthChanged)
    }
    private val tcpExecutor = ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS, LinkedBlockingQueue(MAX_TCP_QUEUE))
        .apply { allowCoreThreadTimeOut(true) }

    @Volatile
    private var isRunning = true

    @Volatile
    private var newServers: List<InetAddress>? = null

    private var socket: FileDescriptor? = null

    fun setServers(servers: List<InetAddress>) {
        newServers = servers
        wake()
    }

    fun stop() {
        isRunning = false
        wake()
    }

    override fun run() {
        var failed = false
        try {
            while (isRunning) {
                applyNewServers()
                waitAndHandleEvents()
            }
        } catch (e: ErrnoException) {
            failed = isRunning
            Log.e(TAG, "Proxy DNS berhenti", e)
        } finally {
            isRunning = false
            tcpExecutor.shutdownNow()
            encryptedClient?.close()
            closeQuietly(socket)
            synchronized(wakePipe) { wakePipe.forEach(::closeQuietly) }
        }
        if (failed) onFailure()
    }

    private fun waitAndHandleEvents() {
        val descriptors = listOfNotNull(tunnel, wakePipe[0], socket)
            .map { StructPollfd().apply { fd = it; events = POLLIN.toShort() } }
            .toTypedArray()
        while (isRunning && newServers == null) {
            Os.poll(descriptors, WAIT_FOREVER)
            if (descriptors[1].revents.toInt() != 0) Os.read(wakePipe[0], ByteArray(WAKE_BUFFER), 0, WAKE_BUFFER)
            handleEncryptedReplies()
            if (descriptors.size > 2 && descriptors[2].revents.toInt() != 0) handleServerReply()
            if (descriptors[0].revents.toInt() != 0) handleClientPacket()
        }
    }

    private fun applyNewServers() {
        val servers = newServers ?: return
        newServers = null
        if (encryptedClient != null) {
            encryptedClient.reconnect()
            return
        }
        upstreams.reset(servers)
        pending.clear()
        closeQuietly(socket)
        socket = Os.socket(AF_INET6, SOCK_DGRAM, 0)
    }

    private fun handleClientPacket() {
        val length = Os.read(tunnel, packet, 0, packet.size)
        val payloadOffset = UdpPacket.dnsPayloadOffset(packet, length)
        if (payloadOffset < 0 || !question.parse(packet, payloadOffset, length - payloadOffset)) return
        if (DnsMessage.isResponse(packet, payloadOffset)) return
        val category = filter.match(question.name, question.nameLength)
        if (category != null) {
            replyBlocked(payloadOffset, category)
        } else {
            forward(payloadOffset, length - payloadOffset)
        }
    }

    private fun replyBlocked(payloadOffset: Int, category: BlockCategory) {
        val size = DnsMessage.writeBlockedReply(packet, payloadOffset, question, reply, UdpPacket.HEADERS_SIZE)
        sendToClient(
            reply, size, UdpPacket.destinationAddress(packet), UdpPacket.sourceAddress(packet),
            UdpPacket.sourcePort(packet, payloadOffset),
        )
        onBlocked(question.nameAsString(), category)
    }

    private fun forward(payloadOffset: Int, length: Int) {
        val message = packet.copyOfRange(payloadOffset, payloadOffset + length)
        val query = PendingQuery(
            originalId = DnsMessage.id(message, 0),
            clientAddress = UdpPacket.sourceAddress(packet),
            clientPort = UdpPacket.sourcePort(packet, payloadOffset),
            serverAddress = UdpPacket.destinationAddress(packet),
            nameHash = DomainHash.of(question.name, 0, question.nameLength),
            message = message,
        )
        DnsMessage.setId(message, 0, pending.add(query))
        if (encryptedClient != null) encryptedClient.send(message) else sendToNetworkServer(message)
    }

    private fun sendToNetworkServer(message: ByteArray) {
        val server = upstreams.next(System.nanoTime() / NANOS_PER_MILLI) ?: return
        try {
            Os.sendto(socket ?: return, message, 0, message.size, 0, server, UdpPacket.DNS_PORT)
        } catch (e: ErrnoException) {
            // Jaringan sedang putus atau berpindah; aplikasi akan bertanya lagi dengan sendirinya.
            Log.d(TAG, "Gagal meneruskan permintaan: ${e.message}")
        }
    }

    private fun handleServerReply() {
        val length = try {
            Os.recvfrom(socket, reply, UdpPacket.HEADERS_SIZE, reply.size - UdpPacket.HEADERS_SIZE, MSG_DONTWAIT, sender)
        } catch (e: ErrnoException) {
            return
        }
        val server = sender.address ?: return
        if (sender.port != UdpPacket.DNS_PORT || !upstreams.onReplyFrom(server)) return
        val query = takeQueryFor(length) ?: return
        if (DnsMessage.isTruncated(reply, UdpPacket.HEADERS_SIZE)) {
            retryOverTcp(server, query)
        } else {
            sendAnswer(reply, length, query)
        }
    }

    /** Dipanggil dari thread pembaca TLS; jawabannya tetap diproses di thread proxy. */
    private fun onEncryptedReply(message: ByteArray) {
        encryptedReplies.add(message)
        wake()
    }

    private fun handleEncryptedReplies() {
        while (true) {
            val message = encryptedReplies.poll() ?: return
            if (message.size > reply.size - UdpPacket.HEADERS_SIZE) continue
            message.copyInto(reply, UdpPacket.HEADERS_SIZE)
            takeQueryFor(message.size)?.let { sendAnswer(reply, message.size, it) }
        }
    }

    /** Mencocokkan jawaban di [reply] dengan permintaan yang menunggunya; null bila tidak diminta. */
    private fun takeQueryFor(length: Int): PendingQuery? {
        if (!question.parse(reply, UdpPacket.HEADERS_SIZE, length)) return null
        if (!DnsMessage.isResponse(reply, UdpPacket.HEADERS_SIZE)) return null
        val nameHash = DomainHash.of(question.name, 0, question.nameLength)
        return pending.take(DnsMessage.id(reply, UdpPacket.HEADERS_SIZE), nameHash)
    }

    private fun retryOverTcp(server: InetAddress, query: PendingQuery) {
        if (tcpExecutor.queue.remainingCapacity() == 0) return
        tcpExecutor.execute {
            try {
                val answer = TcpDnsClient.query(server, query.message)
                if (answer.size !in DnsMessage.HEADER_SIZE..MTU - UdpPacket.HEADERS_SIZE || !isRunning) return@execute
                val buffer = ByteArray(UdpPacket.HEADERS_SIZE + answer.size)
                answer.copyInto(buffer, UdpPacket.HEADERS_SIZE)
                sendAnswer(buffer, answer.size, query)
            } catch (e: IOException) {
                Log.d(TAG, "DNS lewat TCP gagal: ${e.message}")
            }
        }
    }

    private fun sendAnswer(buffer: ByteArray, length: Int, query: PendingQuery) {
        DnsMessage.setId(buffer, UdpPacket.HEADERS_SIZE, query.originalId)
        sendToClient(buffer, length, query.serverAddress, query.clientAddress, query.clientPort)
    }

    private fun sendToClient(buffer: ByteArray, payloadLength: Int, server: Int, client: Int, clientPort: Int) {
        val length = UdpPacket.writeReplyHeaders(buffer, payloadLength, server, client, clientPort)
        try {
            Os.write(tunnel, buffer, 0, length)
        } catch (e: ErrnoException) {
            Log.d(TAG, "Gagal menulis ke VPN: ${e.message}")
        }
    }

    private fun wake() = synchronized(wakePipe) {
        try {
            if (wakePipe[1].valid()) Os.write(wakePipe[1], byteArrayOf(0), 0, 1)
        } catch (e: ErrnoException) {
            Log.d(TAG, "Proxy sudah berhenti")
        }
    }

    private fun closeQuietly(descriptor: FileDescriptor?) {
        try {
            if (descriptor?.valid() == true) Os.close(descriptor)
        } catch (e: ErrnoException) {
            Log.d(TAG, "Gagal menutup descriptor: ${e.message}")
        }
    }

    companion object {
        const val MTU = 4096
        private const val TAG = "DnsProxy"
        private const val WAIT_FOREVER = -1
        private const val WAKE_BUFFER = 16
        private const val MAX_TCP_QUEUE = 32
        private const val MSG_DONTWAIT = 0x40
        private const val NANOS_PER_MILLI = 1_000_000
    }
}
