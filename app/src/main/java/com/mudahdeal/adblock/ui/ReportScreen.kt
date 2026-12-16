package com.mudahdeal.adblock.ui

import android.app.AlertDialog
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import android.widget.TextView
import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.data.BlockStats.RecentDomain
import com.mudahdeal.adblock.filter.BlockCategory
import java.text.NumberFormat

/** Laporan: jumlah yang diblokir per jenis dan domain terbaru. */
class ReportScreen(private val activity: MainActivity, list: ListView) {
    private val app = activity.app
    private val numberFormat = NumberFormat.getIntegerInstance()
    private val adapter = RecentDomainsAdapter(activity.layoutInflater)
    private val header = activity.layoutInflater.inflate(R.layout.header_report, list, false)
    private val countRows = createCountRows(header.findViewById(R.id.category_counts))

    init {
        list.addHeaderView(header, null, false)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            confirmAllow(adapter.getItem(position - list.headerViewsCount))
        }
    }

    fun render() {
        val stats = app.stats.snapshot()
        text(R.id.blocked_today).showText(numberFormat.format(stats.today))
        text(R.id.blocked_total).showText(numberFormat.format(stats.total))
        countRows.forEach { (category, row) ->
            val count = stats.todayByCategory.getValue(category)
            row.showIf(count > 0 || app.settings.isCategoryEnabled(category))
            row.findViewById<TextView>(R.id.category_count).showText(numberFormat.format(count))
        }
        text(R.id.recent_hint).showText(activity.getString(if (stats.recent.isEmpty()) R.string.recent_empty else R.string.recent_hint))
        adapter.submit(stats.recent)
    }

    private fun createCountRows(container: ViewGroup): Map<BlockCategory, View> {
        val ordered = listOf(BlockCategory.ADS) + (BlockCategory.entries - BlockCategory.ADS)
        return ordered.associateWith { category ->
            val row = activity.layoutInflater.inflate(R.layout.row_count, container, false)
            row.findViewById<TextView>(R.id.category_name).setText(category.label)
            container.addView(row)
            row
        }
    }

    private fun confirmAllow(domain: RecentDomain) {
        val isDangerous = domain.category == BlockCategory.MALWARE
        AlertDialog.Builder(activity)
            .setTitle(domain.name)
            .setMessage(if (isDangerous) R.string.allow_malware_message else R.string.allow_message)
            .setPositiveButton(R.string.allow) { _, _ ->
                activity.pinGate.require { activity.saveAllowedDomains(app.settings.allowedDomains + domain.name) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun text(id: Int) = header.findViewById<TextView>(id)
}
