package com.mudahdeal.adblock.filter

import java.io.IOException

/** Memeriksa daftar baru sebelum dipakai, karena sumbernya berada di luar kendali aplikasi ini. */
class BlocklistValidator(private val essentialDomains: List<String>) {

    @Throws(IOException::class)
    fun validate(blocklist: Blocklist) {
        if (blocklist.size < MIN_DOMAINS) throw IOException("Daftar terlalu pendek: ${blocklist.size} domain")
        val filter = DomainFilter().apply { setBlocklist(BlockCategory.ADS, blocklist) }
        val blocked = essentialDomains.find { domain ->
            val name = domain.toByteArray(Charsets.ISO_8859_1)
            filter.match(name, name.size) != null
        }
        if (blocked != null) throw IOException("Daftar ditolak karena memblokir $blocked")
    }

    companion object {
        const val MIN_DOMAINS = 10_000
    }
}
