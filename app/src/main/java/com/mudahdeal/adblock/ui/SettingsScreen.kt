package com.mudahdeal.adblock.ui

import android.app.AlertDialog
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import android.view.View
import android.widget.TextView
import com.mudahdeal.adblock.BuildConfig
import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.filter.BlockCategory
import com.mudahdeal.adblock.vpn.AdBlockVpnService
import com.mudahdeal.adblock.vpn.EncryptedDnsServer
import java.io.IOException
import java.text.NumberFormat
import kotlin.concurrent.thread

/** Setelan: kunci PIN, pengecualian, jaringan, dan daftar. */
class SettingsScreen(private val activity: MainActivity, private val root: View) {
    private val app = activity.app
    private val numberFormat = NumberFormat.getIntegerInstance()

    init {
        onClick(R.id.pin_lock, ::showPinOptions)
        onClick(R.id.excluded_apps) { activity.pinGate.require(::showExcludedApps) }
        onClick(R.id.allowed_domains, ::showAllowedDomains)
        onClick(R.id.encrypted_dns, ::showEncryptedDns)
        onClick(R.id.always_on) { activity.openSettings(Settings.ACTION_VPN_SETTINGS) }
        onClick(R.id.update_list, ::updateLists)
        onClick(R.id.notification, ::toggleNotification)
        onClick(R.id.source_code) { activity.openLink(BuildConfig.REPOSITORY_URL) }
        onClick(R.id.donate) { activity.openLink(BuildConfig.DONATE_URL) }
    }

    fun render() {
        val pinInfo = if (app.pinLock.isEnabled) R.string.pin_lock_on else R.string.pin_lock_off
        text(R.id.pin_lock_info).showText(activity.getString(pinInfo))
        text(R.id.encrypted_dns_info).showText(app.settings.encryptedDns ?: activity.getString(R.string.encrypted_dns_off))
        text(R.id.list_info).showText(listInfo())
        val isNotificationShown = app.settings.showsNotification && AdBlockVpnService.isNotificationAllowed(activity)
        val notificationInfo = if (isNotificationShown) R.string.notification_on else R.string.notification_off
        text(R.id.notification_info).showText(activity.getString(notificationInfo))
    }

    fun showEncryptedDns() {
        val names = EncryptedDnsServer.ALL.map { it.name }
        val labels = listOf(activity.getString(R.string.encrypted_dns_off)) + names
        AlertDialog.Builder(activity)
            .setTitle(R.string.encrypted_dns)
            .setSingleChoiceItems(labels.toTypedArray(), names.indexOf(app.settings.encryptedDns) + 1) { dialog, index ->
                app.settings.encryptedDns = names.getOrNull(index - 1)
                activity.reloadProtection()
                render()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showPinOptions() {
        if (!app.pinLock.isEnabled) {
            activity.pinGate.createPin()
            return
        }
        activity.pinGate.require {
            val options = arrayOf(activity.getString(R.string.pin_change), activity.getString(R.string.pin_remove))
            AlertDialog.Builder(activity)
                .setTitle(R.string.pin_lock)
                .setItems(options) { _, index -> if (index == 0) activity.pinGate.createPin() else removePin() }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun removePin() {
        app.pinLock.remove()
        activity.toast(R.string.pin_removed)
        render()
    }

    private fun listInfo(): String {
        val count = numberFormat.format(app.filter.size)
        val updatedAt = app.settings.updatedAt(BlockCategory.ADS)
        if (updatedAt == 0L) return activity.getString(R.string.list_info_bundled, count)
        return activity.getString(R.string.list_info, count, DateUtils.getRelativeTimeSpanString(updatedAt))
    }

    private fun updateLists() {
        activity.toast(R.string.list_updating)
        thread(name = "blocklist-update") {
            val message = try {
                if (app.blocklists.updateAll(onlyStale = false)) R.string.list_updated else R.string.list_current
            } catch (e: IOException) {
                R.string.list_update_failed
            }
            activity.runOnUiThread { activity.toast(message) }
        }
    }

    private fun showAllowedDomains() {
        val domains = app.settings.allowedDomains.sorted()
        if (domains.isEmpty()) {
            activity.toast(R.string.allowed_empty)
            return
        }
        showChecklist(R.string.allowed_domains, domains, domains.toSet(), onSave = activity::saveAllowedDomains)
    }

    private fun showExcludedApps() {
        thread(name = "app-list") {
            val packageManager = activity.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packageManager.queryIntentActivities(launcher, 0)
                .filter { it.activityInfo.packageName != activity.packageName }
                .distinctBy { it.activityInfo.packageName }
                .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
                .sortedBy { it.second.lowercase() }
            activity.runOnUiThread { if (!activity.isFinishing) chooseExcludedApps(apps) }
        }
    }

    private fun chooseExcludedApps(apps: List<Pair<String, String>>) {
        val packages = apps.map { it.first }
        showChecklist(R.string.excluded_apps, packages, app.settings.excludedApps, apps.map { it.second }) {
            app.settings.excludedApps = it
            activity.reloadProtection()
        }
    }

    private fun showChecklist(
        title: Int, values: List<String>, selected: Set<String>, labels: List<String> = values, onSave: (Set<String>) -> Unit,
    ) {
        val result = selected.intersect(values.toSet()).toMutableSet()
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMultiChoiceItems(labels.toTypedArray(), BooleanArray(values.size) { values[it] in result }) { _, index, checked ->
                if (checked) result += values[index] else result -= values[index]
            }
            .setPositiveButton(R.string.save) { _, _ -> onSave(result) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun toggleNotification() {
        val isAllowed = AdBlockVpnService.isNotificationAllowed(activity)
        app.settings.showsNotification = !(app.settings.showsNotification && isAllowed)
        AdBlockVpnService.updateNotification(activity)
        render()
        // Izinnya hanya bisa dinyalakan di setelan Android.
        if (app.settings.showsNotification && !isAllowed) openNotificationSettings()
    }

    private fun openNotificationSettings() = activity.openSettings(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName),
    )

    private fun onClick(id: Int, action: () -> Unit) = root.findViewById<View>(id).setOnClickListener { action() }
    private fun text(id: Int) = root.findViewById<TextView>(id)
}
