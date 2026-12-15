package com.mudahdeal.adblock.data

import android.content.Context

/** Pengaturan pengguna yang tersimpan di perangkat. */
class Settings(context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = preferences.getBoolean("enabled", false)
        set(value) = preferences.edit().putBoolean("enabled", value).apply()

    var allowedDomains: Set<String>
        get() = preferences.getStringSet("allowed_domains", null).orEmpty().toSet()
        set(value) = preferences.edit().putStringSet("allowed_domains", value).apply()

    var excludedApps: Set<String>
        get() = preferences.getStringSet("excluded_apps", null).orEmpty().toSet()
        set(value) = preferences.edit().putStringSet("excluded_apps", value).apply()

    /** Nama penyedia DNS terenkripsi, atau null untuk memakai DNS jaringan. */
    var encryptedDns: String?
        get() = preferences.getString("encrypted_dns", null)
        set(value) = preferences.edit().putString("encrypted_dns", value).apply()

    var blocklistEtag: String?
        get() = preferences.getString("blocklist_etag", null)
        set(value) = preferences.edit().putString("blocklist_etag", value).apply()

    var blocklistUpdatedAt: Long
        get() = preferences.getLong("blocklist_updated_at", 0)
        set(value) = preferences.edit().putLong("blocklist_updated_at", value).apply()

    /** Waktu pemasangan APK yang daftar bawaannya sudah diproses. */
    var blocklistInstallTime: Long
        get() = preferences.getLong("blocklist_install_time", 0)
        set(value) = preferences.edit().putLong("blocklist_install_time", value).apply()
}
