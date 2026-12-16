package com.mudahdeal.adblock.ui

import android.app.AlertDialog
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import android.view.View
import android.widget.ImageButton
import android.widget.Switch
import android.widget.TextView
import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.filter.BlockCategory
import com.mudahdeal.adblock.vpn.AdBlockVpnService
import java.io.IOException
import java.text.NumberFormat
import kotlin.concurrent.thread

/** Beranda: tombol utama, peringatan, dan saklar per jenis situs. */
class HomeScreen(private val activity: MainActivity, private val root: View) {
    private class Row(val viewId: Int, val title: Int, val offInfo: Int)
    private class FocusDuration(val label: String, val milliseconds: Long?)

    private val app = activity.app
    private val numberFormat = NumberFormat.getIntegerInstance()
    private val toggle = root.findViewById<ImageButton>(R.id.toggle)
    private val rows = mapOf(
        BlockCategory.MALWARE to Row(R.id.malware, R.string.block_malware, R.string.malware_off),
        BlockCategory.GAMBLING to Row(R.id.gambling, R.string.block_gambling, R.string.gambling_off),
        BlockCategory.ADULT to Row(R.id.adult, R.string.block_adult, R.string.adult_off),
        BlockCategory.SOCIAL to Row(R.id.social, R.string.block_social, R.string.social_off),
    )

    @Volatile
    private var downloading: BlockCategory? = null

    init {
        toggle.setOnClickListener { toggleProtection() }
        root.findViewById<View>(R.id.encrypted_dns_warning).setOnClickListener { activity.settingsScreen.showEncryptedDns() }
        root.findViewById<View>(R.id.private_dns_warning).setOnClickListener {
            activity.openSettings(Settings.ACTION_WIRELESS_SETTINGS)
        }
        rows.forEach { (category, row) -> setUpSwitch(category, row) }
    }

    fun render() {
        val isActive = AdBlockVpnService.isActive
        val action = activity.getString(if (isActive) R.string.turn_off else R.string.turn_on)
        if (toggle.isActivated != isActive) toggle.isActivated = isActive
        if (toggle.contentDescription != action) toggle.contentDescription = action
        text(R.id.status).showText(activity.getString(if (isActive) R.string.status_on else R.string.status_off))
        val today = numberFormat.format(app.stats.snapshot().today)
        text(R.id.today_summary).showText(activity.getString(R.string.today_summary, today))
        text(R.id.encrypted_dns_warning).showIf(isActive && AdBlockVpnService.isEncryptedDnsFailing)
        text(R.id.private_dns_warning).showIf(isPrivateDnsForced())
        rows.forEach { (category, row) -> renderRow(category, row) }
    }

    /** Daftar situs berbahaya menyala sejak awal tetapi tidak dibawa APK, jadi diunduh saat pertama dibuka. */
    fun loadLists() {
        try {
            app.blocklists.load()
            val missing = BlockCategory.entries.filter { app.settings.isCategoryEnabled(it) && app.filter.sizeOf(it) == 0 }
            missing.forEach(::download)
        } catch (e: IOException) {
            activity.runOnUiThread { activity.toast(R.string.list_load_failed) }
        }
    }

    private fun setUpSwitch(category: BlockCategory, row: Row) {
        root.findViewById<View>(row.viewId).findViewById<Switch>(R.id.protection_switch).apply {
            setText(row.title)
            // Semua baris memakai layout yang sama, jadi status bawaan Android akan tertukar saat layar dibuat ulang.
            isSaveEnabled = false
            setOnClickListener {
                when {
                    !isChecked -> activity.pinGate.require { setEnabled(category, false) }
                    category == BlockCategory.SOCIAL -> chooseFocusDuration()
                    else -> setEnabled(category, true)
                }
            }
        }
    }

    private fun chooseFocusDuration() {
        val resources = activity.resources
        val durations = listOf(
            FocusDuration(resources.getQuantityString(R.plurals.focus_minutes, 30, 30), 30 * DateUtils.MINUTE_IN_MILLIS),
            FocusDuration(resources.getQuantityString(R.plurals.focus_hours, 1, 1), DateUtils.HOUR_IN_MILLIS),
            FocusDuration(resources.getQuantityString(R.plurals.focus_hours, 2, 2), 2 * DateUtils.HOUR_IN_MILLIS),
            FocusDuration(resources.getQuantityString(R.plurals.focus_hours, 4, 4), 4 * DateUtils.HOUR_IN_MILLIS),
            FocusDuration(activity.getString(R.string.focus_unlimited), null),
        )
        AlertDialog.Builder(activity)
            .setTitle(R.string.focus_duration)
            .setItems(durations.map { it.label }.toTypedArray()) { _, index ->
                val endTime = durations[index].milliseconds?.let { System.currentTimeMillis() + it } ?: 0
                setEnabled(BlockCategory.SOCIAL, true, endTime)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { render() }
            .show()
    }

    private fun setEnabled(category: BlockCategory, isEnabled: Boolean, endTime: Long = 0) {
        thread(name = "blocklist-toggle") {
            app.blocklists.setEnabled(category, isEnabled, endTime)
            if (isEnabled && app.filter.sizeOf(category) == 0) download(category)
            activity.runOnUiThread {
                activity.reloadProtection()
                render()
            }
        }
    }

    private fun download(category: BlockCategory) {
        downloading = category
        try {
            app.blocklists.update(category)
        } catch (e: IOException) {
            activity.runOnUiThread { activity.toast(R.string.list_update_failed) }
        } finally {
            downloading = null
        }
    }

    private fun renderRow(category: BlockCategory, row: Row) {
        val view = root.findViewById<View>(row.viewId)
        val isEnabled = app.settings.isCategoryEnabled(category)
        view.findViewById<Switch>(R.id.protection_switch).let { if (it.isChecked != isEnabled) it.isChecked = isEnabled }
        view.findViewById<TextView>(R.id.protection_info).showText(infoFor(category, row, isEnabled))
    }

    private fun infoFor(category: BlockCategory, row: Row, isEnabled: Boolean): String {
        val size = app.filter.sizeOf(category)
        return when {
            !isEnabled -> activity.getString(row.offInfo)
            size == 0 && downloading == category -> activity.getString(R.string.protection_downloading)
            size == 0 -> activity.getString(R.string.protection_missing)
            category == BlockCategory.SOCIAL -> focusInfo()
            else -> activity.getString(R.string.protection_on, numberFormat.format(size))
        }
    }

    private fun focusInfo(): String {
        val endTime = app.settings.endTimeOf(BlockCategory.SOCIAL)
        if (endTime == 0L) return activity.getString(R.string.social_on)
        val time = DateUtils.formatDateTime(activity, endTime, DateUtils.FORMAT_SHOW_TIME)
        return activity.getString(R.string.social_on_until, time)
    }

    private fun toggleProtection() {
        if (AdBlockVpnService.isActive) activity.pinGate.require { AdBlockVpnService.stop(activity) } else activity.requestProtection()
    }

    /** Private DNS dengan server khusus melewati VPN, sehingga iklan tidak terfilter. */
    private fun isPrivateDnsForced(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val connectivity = activity.getSystemService(ConnectivityManager::class.java)
        return connectivity.getLinkProperties(connectivity.activeNetwork)?.privateDnsServerName != null
    }

    private fun text(id: Int) = root.findViewById<TextView>(id)
}
