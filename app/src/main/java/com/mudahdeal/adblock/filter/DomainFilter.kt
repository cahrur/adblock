package com.mudahdeal.adblock.filter

/**
 * Memutuskan apakah sebuah domain diblokir. Aturan berlaku untuk domain itu dan semua subdomainnya,
 * kecuali [officialSites]: situs perusahaan iklan yang dicocokkan persis agar server iklannya tetap diblokir.
 */
class DomainFilter(
    officialSites: Sequence<String> = emptySequence(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class ActiveList(val category: BlockCategory, val blocklist: Blocklist, val endTime: Long)

    private val officialSiteHashes = officialSites.mapTo(HashSet(), DomainHash::of)

    @Volatile
    private var activeLists: Array<ActiveList> = emptyArray()

    @Volatile
    private var allowedHashes: Set<Long> = emptySet()

    val size: Int get() = activeLists.sumOf { it.blocklist.size }

    fun sizeOf(category: BlockCategory): Int = activeLists.find { it.category == category }?.blocklist?.size ?: 0

    /** Memasang daftar untuk [category] sampai [endTime] (0 = seterusnya), atau melepasnya bila [blocklist] null. */
    @Synchronized
    fun setBlocklist(category: BlockCategory, blocklist: Blocklist?, endTime: Long = 0) {
        val others = activeLists.filter { it.category != category }
        val updated = if (blocklist == null) others else others + ActiveList(category, blocklist, endTime)
        activeLists = updated.sortedBy { it.category.ordinal }.toTypedArray()
    }

    fun setAllowedDomains(domains: Set<String>) {
        allowedHashes = domains.mapTo(HashSet(), DomainHash::of)
    }

    /** Kategori yang memblokir domain ini, atau null bila boleh dibuka. */
    fun match(name: ByteArray, length: Int): BlockCategory? {
        val lists = activeLists
        val allowed = allowedHashes
        var matched: BlockCategory? = null
        var start = 0
        while (start < length) {
            val hash = DomainHash.of(name, start, length)
            if (start == 0 && hash in officialSiteHashes) return null
            if (allowed.isNotEmpty() && hash in allowed) return null
            if (matched == null) matched = findCategory(lists, hash)
            if (matched != null && allowed.isEmpty()) return matched
            start = nextLabel(name, start, length)
        }
        return matched
    }

    private fun findCategory(lists: Array<ActiveList>, hash: Long): BlockCategory? {
        for (list in lists) if (list.blocklist.contains(hash) && !hasEnded(list)) return list.category
        return null
    }

    private fun hasEnded(list: ActiveList) = list.endTime != 0L && clock() >= list.endTime

    private fun nextLabel(name: ByteArray, start: Int, length: Int): Int {
        var position = start
        while (position < length && name[position] != DOT) position++
        return position + 1
    }

    private companion object {
        const val DOT = '.'.code.toByte()
    }
}
