package com.mudahdeal.adblock.vpn

import java.security.SecureRandom

/** Permintaan yang sudah diteruskan dan menunggu jawaban dari server DNS. */
class PendingQuery(
    val originalId: Int,
    val clientAddress: Int,
    val clientPort: Int,
    val serverAddress: Int,
    val nameHash: Long,
    val message: ByteArray,
)

/** ID acak dipakai ke arah server supaya jawaban palsu sulit ditebak. Yang tertua dibuang saat penuh. */
class PendingQueries {
    private val random = SecureRandom()
    private val queries = object : LinkedHashMap<Int, PendingQuery>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, PendingQuery>) = size > MAX_PENDING
    }

    fun add(query: PendingQuery): Int {
        var id: Int
        do id = random.nextInt(ID_RANGE) while (id in queries)
        queries[id] = query
        return id
    }

    fun take(id: Int, nameHash: Long): PendingQuery? {
        val query = queries[id] ?: return null
        if (query.nameHash != nameHash) return null
        return queries.remove(id)
    }

    fun clear() = queries.clear()

    private companion object {
        const val MAX_PENDING = 1024
        const val ID_RANGE = 1 shl 16
    }
}
