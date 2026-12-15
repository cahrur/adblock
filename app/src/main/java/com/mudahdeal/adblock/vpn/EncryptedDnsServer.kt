package com.mudahdeal.adblock.vpn

import com.mudahdeal.adblock.BuildConfig
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Penyedia DNS over TLS (RFC 7858) yang bisa dipilih pengguna. */
class EncryptedDnsServer(val name: String, private val address: String, private val hostname: String) {

    /** Membuka koneksi TLS. Sertifikat dan nama host wajib cocok; jika tidak, koneksi ditolak. */
    fun connect(): Socket {
        val socket = Socket()
        try {
            socket.soTimeout = TIMEOUT_MS
            socket.connect(InetSocketAddress(address, PORT), TIMEOUT_MS)
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val secure = factory.createSocket(socket, hostname, PORT, true) as SSLSocket
            secure.sslParameters = secure.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            secure.startHandshake()
            return secure
        } catch (e: Exception) {
            socket.close()
            throw e
        }
    }

    companion object {
        private const val PORT = 853
        private const val TIMEOUT_MS = 4_000

        val ALL: List<EncryptedDnsServer> = BuildConfig.ENCRYPTED_DNS.split(';').map { entry ->
            val (name, address, hostname) = entry.split('|')
            EncryptedDnsServer(name, address, hostname)
        }

        fun byName(name: String?) = ALL.find { it.name == name }
    }
}
