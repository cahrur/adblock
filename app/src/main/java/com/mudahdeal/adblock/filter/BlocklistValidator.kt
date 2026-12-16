package com.mudahdeal.adblock.filter

import java.io.IOException

/** Memeriksa daftar baru sebelum dipakai, karena sumbernya berada di luar kendali aplikasi ini. */
class BlocklistValidator(private val essentialDomains: List<String>) {

    @Throws(IOException::class)
    fun validate(blocklist: Blocklist, category: BlockCategory = BlockCategory.ADS) {
        if (blocklist.size < category.minDomains) throw IOException("Daftar terlalu pendek: ${blocklist.size} domain")
        val filter = DomainFilter().apply { setBlocklist(category, blocklist) }
        val blocked = (essentialDomains - category.intendedDomains).find { domain ->
            val name = domain.toByteArray(Charsets.ISO_8859_1)
            filter.match(name, name.size) != null
        }
        if (blocked != null) throw IOException("Daftar ditolak karena memblokir $blocked")
    }
}
