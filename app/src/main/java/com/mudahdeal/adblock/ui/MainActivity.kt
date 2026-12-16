package com.mudahdeal.adblock.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateUtils
import android.view.View
import android.widget.ImageButton
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.mudahdeal.adblock.AdBlockApp
import com.mudahdeal.adblock.BuildConfig
import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.data.BlockStats.RecentDomain
import com.mudahdeal.adblock.filter.BlockCategory
import com.mudahdeal.adblock.filter.BlocklistUpdateJob
import com.mudahdeal.adblock.vpn.AdBlockVpnService
import com.mudahdeal.adblock.vpn.EncryptedDnsServer
import java.io.IOException
import java.text.NumberFormat
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private class ProtectionRow(val viewId: Int, val title: Int, val offInfo: Int)

    private val app get() = application as AdBlockApp
    private val handler = Handler(Looper.getMainLooper())
    private val numberFormat = NumberFormat.getIntegerInstance()
    private val adapter by lazy { RecentDomainsAdapter(layoutInflater) }
    private val protectionRows = mapOf(
        BlockCategory.GAMBLING to ProtectionRow(R.id.gambling, R.string.block_gambling, R.string.gambling_off),
        BlockCategory.MALWARE to ProtectionRow(R.id.malware, R.string.block_malware, R.string.malware_off),
    )

    @Volatile
    private var isUpdating = false
    private val refreshTask = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val list = findViewById<ListView>(R.id.list)
        val header = layoutInflater.inflate(R.layout.header_main, list, false)
        list.addHeaderView(header, null, false)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            confirmAllow(adapter.getItem(position - list.headerViewsCount))
        }
        header.findViewById<View>(R.id.toggle).setOnClickListener { toggleProtection() }
        header.findViewById<View>(R.id.excluded_apps).setOnClickListener { showExcludedApps() }
        header.findViewById<View>(R.id.allowed_domains).setOnClickListener { showAllowedDomains() }
        header.findViewById<View>(R.id.encrypted_dns).setOnClickListener { showEncryptedDns() }
        header.findViewById<View>(R.id.encrypted_dns_warning).setOnClickListener { showEncryptedDns() }
        header.findViewById<View>(R.id.update_list).setOnClickListener { updateBlocklist() }
        header.findViewById<View>(R.id.source_code).setOnClickListener { openLink(BuildConfig.REPOSITORY_URL) }
        header.findViewById<View>(R.id.donate).setOnClickListener { openLink(BuildConfig.DONATE_URL) }
        header.findViewById<View>(R.id.always_on).setOnClickListener { openSettings(Settings.ACTION_VPN_SETTINGS) }
        header.findViewById<View>(R.id.private_dns_warning).setOnClickListener { openSettings(Settings.ACTION_WIRELESS_SETTINGS) }
        setUpProtectionRows(header)
        BlocklistUpdateJob.schedule(this)
        thread(name = "blocklist-load") { loadBlocklist() }
    }

    override fun onStart() {
        super.onStart()
        refreshTask.run()
    }

    override fun onStop() {
        handler.removeCallbacks(refreshTask)
        super.onStop()
    }

    @Deprecated("API platform; tanpa AndroidX supaya aplikasi tetap kecil")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_VPN && resultCode == RESULT_OK) startProtection()
    }

    private fun loadBlocklist() {
        try {
            app.blocklists.load()
            if (app.settings.isCategoryEnabled(BlockCategory.MALWARE) && app.filter.sizeOf(BlockCategory.MALWARE) == 0) {
                downloadList(BlockCategory.MALWARE)
            }
        } catch (e: IOException) {
            runOnUiThread { toast(getString(R.string.list_load_failed)) }
        }
    }

    private fun setUpProtectionRows(header: View) = protectionRows.forEach { (category, row) ->
        header.findViewById<View>(row.viewId).findViewById<Switch>(R.id.protection_switch).apply {
            setText(row.title)
            // Kedua baris memakai layout yang sama, jadi status bawaan Android akan tertukar saat layar dibuat ulang.
            isSaveEnabled = false
            setOnClickListener { setCategoryEnabled(category, isChecked) }
        }
    }

    private fun setCategoryEnabled(category: BlockCategory, isEnabled: Boolean) {
        thread(name = "blocklist-toggle") {
            app.blocklists.setEnabled(category, isEnabled)
            if (isEnabled && app.filter.sizeOf(category) == 0) downloadList(category)
            runOnUiThread { reloadProtection() }
        }
    }

    private fun downloadList(category: BlockCategory) {
        isUpdating = true
        try {
            app.blocklists.update(category)
        } catch (e: IOException) {
            runOnUiThread { toast(getString(R.string.list_update_failed)) }
        } finally {
            isUpdating = false
        }
    }

    private fun renderProtectionRows() = protectionRows.forEach { (category, row) ->
        val view = findViewById<View>(row.viewId)
        val isEnabled = app.settings.isCategoryEnabled(category)
        val size = app.filter.sizeOf(category)
        view.findViewById<Switch>(R.id.protection_switch).let { if (it.isChecked != isEnabled) it.isChecked = isEnabled }
        val info = when {
            !isEnabled -> getString(row.offInfo)
            size > 0 -> getString(R.string.protection_on, numberFormat.format(size))
            isUpdating -> getString(R.string.protection_downloading)
            else -> getString(R.string.protection_missing)
        }
        view.findViewById<TextView>(R.id.protection_info).let { if (it.text.toString() != info) it.text = info }
    }

    private fun toggleProtection() {
        if (AdBlockVpnService.isActive) {
            AdBlockVpnService.stop(this)
            return
        }
        val consent = VpnService.prepare(this)
        if (consent == null) startProtection() else startActivityForResult(consent, REQUEST_VPN)
    }

    private fun startProtection() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        }
        AdBlockVpnService.start(this)
    }

    private fun render() {
        val active = AdBlockVpnService.isActive
        findViewById<ImageButton>(R.id.toggle).apply {
            val action = getString(if (active) R.string.turn_off else R.string.turn_on)
            if (isActivated != active) isActivated = active
            if (contentDescription != action) contentDescription = action
        }
        showText(R.id.status, getString(if (active) R.string.status_on else R.string.status_off))
        val stats = app.stats.snapshot()
        showText(R.id.blocked_today, numberFormat.format(stats.today))
        showText(R.id.blocked_total, numberFormat.format(stats.total))
        showText(R.id.list_info, listInfo())
        renderProtectionRows()
        showText(R.id.encrypted_dns_info, app.settings.encryptedDns ?: getString(R.string.encrypted_dns_off))
        adapter.submit(stats.recent)
        val isDnsFailing = active && AdBlockVpnService.isEncryptedDnsFailing
        findViewById<View>(R.id.encrypted_dns_warning).visibility = if (isDnsFailing) View.VISIBLE else View.GONE
        findViewById<View>(R.id.private_dns_warning).visibility = if (isPrivateDnsForced()) View.VISIBLE else View.GONE
    }

    /** Hanya menulis saat berubah, supaya layar tidak digambar ulang dan TalkBack tidak mengulang bacaan. */
    private fun showText(viewId: Int, text: String) {
        val view = findViewById<TextView>(viewId)
        if (view.text.toString() != text) view.text = text
    }

    private fun listInfo(): String {
        val count = numberFormat.format(app.filter.size)
        val updatedAt = app.settings.updatedAt(BlockCategory.ADS)
        if (updatedAt == 0L) return getString(R.string.list_info_bundled, count)
        return getString(R.string.list_info, count, DateUtils.getRelativeTimeSpanString(updatedAt))
    }

    /** Private DNS dengan server khusus melewati VPN, sehingga iklan tidak terfilter. */
    private fun isPrivateDnsForced(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val connectivity = getSystemService(ConnectivityManager::class.java)
        return connectivity.getLinkProperties(connectivity.activeNetwork)?.privateDnsServerName != null
    }

    private fun confirmAllow(domain: RecentDomain) {
        val isDangerous = domain.category == BlockCategory.MALWARE
        AlertDialog.Builder(this)
            .setTitle(domain.name)
            .setMessage(if (isDangerous) R.string.allow_malware_message else R.string.allow_message)
            .setPositiveButton(R.string.allow) { _, _ -> saveAllowedDomains(app.settings.allowedDomains + domain.name) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showEncryptedDns() {
        val names = EncryptedDnsServer.ALL.map { it.name }
        val labels = listOf(getString(R.string.encrypted_dns_off)) + names
        AlertDialog.Builder(this)
            .setTitle(R.string.encrypted_dns)
            .setSingleChoiceItems(labels.toTypedArray(), names.indexOf(app.settings.encryptedDns) + 1) { dialog, index ->
                app.settings.encryptedDns = names.getOrNull(index - 1)
                reloadProtection()
                render()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun saveAllowedDomains(domains: Set<String>) {
        app.setAllowedDomains(domains)
        reloadProtection()
    }

    /** VPN dibuat ulang supaya pengaturan berlaku seketika; cache DNS Android ikut terhapus. */
    private fun reloadProtection() {
        if (AdBlockVpnService.isActive) AdBlockVpnService.start(this)
    }

    private fun showAllowedDomains() {
        val domains = app.settings.allowedDomains.sorted()
        if (domains.isEmpty()) {
            toast(getString(R.string.allowed_empty))
            return
        }
        showChecklist(R.string.allowed_domains, domains, domains.toSet(), onSave = ::saveAllowedDomains)
    }

    private fun showExcludedApps() = thread(name = "app-list") {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .sortedBy { it.second.lowercase() }
        runOnUiThread {
            if (isFinishing) return@runOnUiThread
            val packages = apps.map { it.first }
            showChecklist(R.string.excluded_apps, packages, app.settings.excludedApps, apps.map { it.second }) {
                app.settings.excludedApps = it
                reloadProtection()
            }
        }
    }

    private fun showChecklist(
        title: Int, values: List<String>, selected: Set<String>, labels: List<String> = values, onSave: (Set<String>) -> Unit,
    ) {
        val result = selected.intersect(values.toSet()).toMutableSet()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMultiChoiceItems(labels.toTypedArray(), BooleanArray(values.size) { values[it] in result }) { _, index, checked ->
                if (checked) result += values[index] else result -= values[index]
            }
            .setPositiveButton(R.string.save) { _, _ -> onSave(result) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun updateBlocklist() {
        toast(getString(R.string.list_updating))
        thread(name = "blocklist-update") {
            val message = try {
                if (app.blocklists.updateAll(onlyStale = false)) R.string.list_updated else R.string.list_current
            } catch (e: IOException) {
                R.string.list_update_failed
            }
            runOnUiThread { toast(getString(message)) }
        }
    }

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun openLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            toast(getString(R.string.no_browser))
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REQUEST_VPN = 1
        const val REQUEST_NOTIFICATIONS = 2
        const val REFRESH_INTERVAL_MS = 1_000L
    }
}
