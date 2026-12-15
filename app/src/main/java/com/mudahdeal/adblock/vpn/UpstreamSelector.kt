package com.mudahdeal.adblock.vpn

import java.net.InetAddress

/**
 * Memilih server DNS tujuan. Server cadangan hanya dipakai bila yang utama benar-benar diam,
 * lalu server utama (milik jaringan) dicoba lagi setelah beberapa menit.
 */
class UpstreamSelector {
    private var servers: List<InetAddress> = emptyList()
    private var index = 0
    private var unanswered = 0
    private var firstUnansweredAt = 0L
    private var switchedAt = 0L

    fun reset(newServers: List<InetAddress>) {
        servers = newServers
        index = 0
        unanswered = 0
    }

    fun next(now: Long): InetAddress? {
        if (servers.isEmpty()) return null
        if (unanswered >= UNRESPONSIVE_QUERIES && now - firstUnansweredAt > UNRESPONSIVE_AFTER_MS) {
            switchTo((index + 1) % servers.size, now)
        } else if (index != 0 && now - switchedAt > RETRY_PRIMARY_AFTER_MS) {
            switchTo(0, now)
        }
        if (unanswered++ == 0) firstUnansweredAt = now
        return servers[index]
    }

    /** Dipanggil untuk setiap balasan; false jika pengirimnya bukan server DNS kita. */
    fun onReplyFrom(address: InetAddress): Boolean {
        if (address !in servers) return false
        if (address == servers[index]) unanswered = 0
        return true
    }

    private fun switchTo(newIndex: Int, now: Long) {
        index = newIndex
        switchedAt = now
        unanswered = 0
    }

    private companion object {
        const val UNRESPONSIVE_QUERIES = 3
        const val UNRESPONSIVE_AFTER_MS = 2_000L
        const val RETRY_PRIMARY_AFTER_MS = 300_000L
    }
}
