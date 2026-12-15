package com.mudahdeal.adblock.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.mudahdeal.adblock.AdBlockApp

/** Menyalakan kembali perlindungan setelah HP dinyalakan ulang atau aplikasi diperbarui. */
class StartupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val settings = (context.applicationContext as AdBlockApp).settings
        if (settings.isEnabled && VpnService.prepare(context) == null) AdBlockVpnService.start(context)
    }
}
