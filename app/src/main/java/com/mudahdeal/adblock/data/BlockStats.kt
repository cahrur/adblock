package com.mudahdeal.adblock.data

import android.content.Context
import com.mudahdeal.adblock.filter.BlockCategory
import java.time.LocalDate

/** Jumlah domain yang diblokir dan domain terakhir. Daftar domain hanya ada di memori, tidak disimpan. */
class BlockStats(context: Context) {
    private val preferences = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
    private val recentDomains = LinkedHashMap<String, RecentDomain>()
    private var day = preferences.getLong("day", 0)
    private val todayCounts = IntArray(BlockCategory.entries.size) { preferences.getInt(keyOf(BlockCategory.entries[it]), 0) }
    private var totalCount = preferences.getLong("total", 0)
    private var savedAt = 0L

    class Snapshot(val todayByCategory: Map<BlockCategory, Int>, val total: Long, val recent: List<RecentDomain>) {
        val today get() = todayByCategory.values.sum()
    }

    data class RecentDomain(val name: String, val category: BlockCategory, val count: Int)

    @Synchronized
    fun recordBlocked(domain: String, category: BlockCategory) {
        startNewDayIfNeeded()
        todayCounts[category.ordinal]++
        totalCount++
        val previousCount = recentDomains.remove(domain)?.count ?: 0
        recentDomains[domain] = RecentDomain(domain, category, previousCount + 1)
        if (recentDomains.size > MAX_RECENT) recentDomains.remove(recentDomains.keys.first())
        if (System.currentTimeMillis() - savedAt > SAVE_INTERVAL_MS) save()
    }

    @Synchronized
    fun snapshot(): Snapshot {
        startNewDayIfNeeded()
        return Snapshot(BlockCategory.entries.associateWith { todayCounts[it.ordinal] }, totalCount, recentDomains.values.reversed())
    }

    @Synchronized
    fun save() {
        savedAt = System.currentTimeMillis()
        val editor = preferences.edit().putLong("day", day).putLong("total", totalCount)
        BlockCategory.entries.forEach { editor.putInt(keyOf(it), todayCounts[it.ordinal]) }
        editor.apply()
    }

    private fun startNewDayIfNeeded() {
        val today = LocalDate.now().toEpochDay()
        if (today == day) return
        day = today
        todayCounts.fill(0)
    }

    // Kunci "today" dari versi lama dipakai kategori iklan supaya hitungan hari ini tidak hilang saat pembaruan.
    private fun keyOf(category: BlockCategory) = if (category == BlockCategory.ADS) "today" else "today_${category.key}"

    private companion object {
        const val MAX_RECENT = 100
        const val SAVE_INTERVAL_MS = 30_000L
    }
}
