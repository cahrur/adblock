package com.mudahdeal.adblock.filter

/**
 * Memutuskan apakah sebuah domain diblokir. Aturan berlaku untuk domain itu dan semua subdomainnya,
 * kecuali [officialSites]: situs perusahaan iklan yang dicocokkan persis agar server iklannya tetap diblokir.
 */
class DomainFilter(officialSites: Sequence<String> = emptySequence()) {
    private val officialSiteHashes = officialSites.mapTo(HashSet(), DomainHash::of)

    @Volatile
    var blocklist: Blocklist = Blocklist.EMPTY

    @Volatile
    private var allowedHashes: Set<Long> = emptySet()

    fun setAllowedDomains(domains: Set<String>) {
        allowedHashes = domains.mapTo(HashSet(), DomainHash::of)
    }

    fun isBlocked(name: ByteArray, length: Int): Boolean {
        val list = blocklist
        val allowed = allowedHashes
        var blocked = false
        var start = 0
        while (start < length) {
            val hash = DomainHash.of(name, start, length)
            if (start == 0 && hash in officialSiteHashes) return false
            if (allowed.isNotEmpty() && hash in allowed) return false
            blocked = blocked || list.contains(hash)
            if (blocked && allowed.isEmpty()) return true
            start = nextLabel(name, start, length)
        }
        return blocked
    }

    private fun nextLabel(name: ByteArray, start: Int, length: Int): Int {
        var position = start
        while (position < length && name[position] != DOT) position++
        return position + 1
    }

    private companion object {
        const val DOT = '.'.code.toByte()
    }
}
