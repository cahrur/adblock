package com.mudahdeal.adblock.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import com.mudahdeal.adblock.AdBlockApp
import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.filter.BlocklistUpdateJob
import com.mudahdeal.adblock.vpn.AdBlockVpnService
import kotlin.concurrent.thread

/** Kerangka tiga layar dengan navigasi bawah, dan tindakan yang dipakai bersama oleh layar-layar itu. */
class MainActivity : Activity() {
    private class Tab(val buttonId: Int, val screenId: Int)

    val app get() = application as AdBlockApp
    val pinGate by lazy { PinGate(this, app.pinLock, onClosed = ::render) }
    lateinit var settingsScreen: SettingsScreen
        private set
    private lateinit var homeScreen: HomeScreen
    private lateinit var reportScreen: ReportScreen

    private val tabs = listOf(
        Tab(R.id.tab_home, R.id.screen_home),
        Tab(R.id.tab_report, R.id.screen_report),
        Tab(R.id.tab_settings, R.id.screen_settings),
    )
    private var selectedTab = 0
    private val handler = Handler(Looper.getMainLooper())
    private val refreshTask = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settingsScreen = SettingsScreen(this, findViewById(R.id.screen_settings))
        homeScreen = HomeScreen(this, findViewById(R.id.screen_home))
        reportScreen = ReportScreen(this, findViewById(R.id.screen_report))
        tabs.forEachIndexed { index, tab -> findViewById<View>(tab.buttonId).setOnClickListener { selectTab(index) } }
        selectTab(savedInstanceState?.getInt(STATE_TAB) ?: 0)
        BlocklistUpdateJob.schedule(this)
        thread(name = "blocklist-load") { homeScreen.loadLists() }
    }

    override fun onStart() {
        super.onStart()
        refreshTask.run()
    }

    override fun onStop() {
        handler.removeCallbacks(refreshTask)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, selectedTab)
    }

    @Deprecated("API platform; tanpa AndroidX supaya aplikasi tetap kecil")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_VPN && resultCode == RESULT_OK) startProtection()
    }

    fun requestProtection() {
        val consent = VpnService.prepare(this)
        if (consent == null) startProtection() else startActivityForResult(consent, REQUEST_VPN)
    }

    /** VPN dibuat ulang supaya pengaturan berlaku seketika; cache DNS Android ikut terhapus. */
    fun reloadProtection() {
        if (AdBlockVpnService.isActive) AdBlockVpnService.start(this)
    }

    fun saveAllowedDomains(domains: Set<String>) {
        app.setAllowedDomains(domains)
        reloadProtection()
    }

    fun openSettings(action: String) {
        try {
            startActivity(Intent(action))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    fun openLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            toast(R.string.no_browser)
        }
    }

    private fun selectTab(index: Int) {
        selectedTab = index
        tabs.forEachIndexed { position, tab ->
            findViewById<View>(tab.buttonId).isSelected = position == index
            findViewById<View>(tab.screenId).showIf(position == index)
        }
        render()
    }

    private fun render() = when (selectedTab) {
        0 -> homeScreen.render()
        1 -> reportScreen.render()
        else -> settingsScreen.render()
    }

    private fun startProtection() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        }
        AdBlockVpnService.start(this)
    }

    private companion object {
        const val REQUEST_VPN = 1
        const val REQUEST_NOTIFICATIONS = 2
        const val REFRESH_INTERVAL_MS = 1_000L
        const val STATE_TAB = "tab"
    }
}
