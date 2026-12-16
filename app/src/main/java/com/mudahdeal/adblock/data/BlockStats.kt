package com.mudahdeal.adblock.data

import android.content.Context
import com.mudahdeal.adblock.filter.BlockCategory
import java.time.LocalDate

/** Jumlah domain yang diblokir dan domain terakhir. Daftar domain hanya ada di memori, tidak disimpan. */
class BlockStats(context: Context) {
    private val preferences = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
    private val recentDomains = LinkedHashMap<String, RecentDomain>()
    private var day = preferences.getLong("day", 0)
    private var todayCount = preferences.getInt("today", 0)
    private var totalCount = preferences.getLong("total", 0)
    private var savedAt = 0L

    data class Snapshot(val today: Int, val total: Long, val recent: List<RecentDomain>)
    data class RecentDomain(val name: String, val category: BlockCategory, val count: Int)

    @Synchronized
    fun recordBlocked(domain: String, category: BlockCategory) {
        startNewDayIfNeeded()
        todayCount++
        totalCount++
        val previousCount = recentDomains.remove(domain)?.count ?: 0
        recentDomains[domain] = RecentDomain(domain, category, previousCount + 1)
        if (recentDomains.size > MAX_RECENT) recentDomains.remove(recentDomains.keys.first())
        if (System.currentTimeMillis() - savedAt > SAVE_INTERVAL_MS) save()
    }

    @Synchronized
    fun snapshot(): Snapshot {
        startNewDayIfNeeded()
        return Snapshot(todayCount, totalCount, recentDomains.values.reversed())
    }

    @Synchronized
    fun save() {
        savedAt = System.currentTimeMillis()
        preferences.edit().putLong("day", day).putInt("today", todayCount).putLong("total", totalCount).apply()
    }

    private fun startNewDayIfNeeded() {
        val today = LocalDate.now().toEpochDay()
        if (today == day) return
        day = today
        todayCount = 0
    }

    private companion object {
        const val MAX_RECENT = 100
        const val SAVE_INTERVAL_MS = 30_000L
    }
}
