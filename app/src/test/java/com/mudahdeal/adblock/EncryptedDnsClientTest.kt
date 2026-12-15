package com.mudahdeal.adblock

import com.mudahdeal.adblock.vpn.EncryptedDnsClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Server tiruan tanpa TLS: yang diuji adalah framing, pemakaian ulang koneksi, dan pengiriman ulang. */
class EncryptedDnsClientTest {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val connections = AtomicInteger()
    private val replies = LinkedBlockingQueue<Int>()
    private val health = LinkedBlockingQueue<Boolean>()
    private val client = client { Socket(server.inetAddress, server.localPort) }

    private fun client(connect: () -> Socket) =
        EncryptedDnsClient(connect, { replies.add(it[1].toInt()) }, { health.add(it) })

    private fun query(id: Int) = ByteArray(20).also { it[1] = id.toByte() }

    private fun serve(handle: (connection: Int, input: DataInputStream, output: DataOutputStream) -> Unit) {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try { server.accept() } catch (e: IOException) { return@thread }
                val number = connections.incrementAndGet()
                thread(isDaemon = true) {
                    try {
                        socket.use { handle(number, DataInputStream(it.getInputStream()), DataOutputStream(it.getOutputStream())) }
                    } catch (e: IOException) {
                        // Client menutup koneksi.
                    }
                }
            }
        }
    }

    private fun echo(input: DataInputStream, output: DataOutputStream) {
        val message = ByteArray(input.readUnsignedShort()).also(input::readFully)
        output.writeShort(message.size)
        output.write(message)
    }

    @After
    fun tearDown() {
        client.close()
        server.close()
    }

    @Test
    fun reusesOneConnection() {
        serve { _, input, output -> while (true) echo(input, output) }
        for (id in 1..20) client.send(query(id))
        assertEquals((1..20).toSet(), (1..20).map { replies.poll(3, TimeUnit.SECONDS) }.toSet())
        assertEquals(1, connections.get())
    }

    @Test
    fun resendsUnansweredQueryAfterDisconnect() {
        serve { connection, input, output ->
            if (connection == 1) input.readUnsignedShort() else while (true) echo(input, output)
        }
        client.send(query(7))
        assertEquals(7, replies.poll(3, TimeUnit.SECONDS))
        assertEquals(2, connections.get())
    }

    @Test
    fun givesUpWhenServerAlwaysDisconnects() {
        serve { _, input, _ -> input.readUnsignedShort() }
        client.send(query(7))
        assertNull(replies.poll(1, TimeUnit.SECONDS))
        assertEquals(2, connections.get())
    }

    @Test
    fun reportsUnreachableServer() {
        val broken = client { throw IOException("tidak terhubung") }
        broken.send(query(1))
        assertNull(health.poll(300, TimeUnit.MILLISECONDS))
        Thread.sleep(1_000)
        broken.send(query(2))
        assertEquals(false, health.poll(2, TimeUnit.SECONDS))
        broken.close()
    }
}
