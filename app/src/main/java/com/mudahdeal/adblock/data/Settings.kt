package com.mudahdeal.adblock.data

import android.content.Context
import com.mudahdeal.adblock.filter.BlockCategory

/** Pengaturan pengguna yang tersimpan di perangkat. */
class Settings(context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = preferences.getBoolean("enabled", false)
        set(value) = preferences.edit().putBoolean("enabled", value).apply()

    /** Notifikasi "Perlindungan aktif"; bawaannya tidak ditampilkan. */
    var showsNotification: Boolean
        get() = preferences.getBoolean("shows_notification", false)
        set(value) = preferences.edit().putBoolean("shows_notification", value).apply()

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

    fun isCategoryEnabled(category: BlockCategory) =
        !category.isOptional ||
            preferences.getBoolean("${category.key}_enabled", category.isOnByDefault) && !hasEnded(category)

    fun setCategoryEnabled(category: BlockCategory, isEnabled: Boolean, endTime: Long) = preferences.edit()
        .putBoolean("${category.key}_enabled", isEnabled)
        .putLong("${category.key}_end_time", endTime)
        .apply()

    /** Waktu kategori ini mati sendiri, atau 0 bila tanpa batas. */
    fun endTimeOf(category: BlockCategory): Long = preferences.getLong("${category.key}_end_time", 0)

    private fun hasEnded(category: BlockCategory) =
        endTimeOf(category).let { it != 0L && System.currentTimeMillis() >= it }

    fun etagOf(category: BlockCategory): String? = preferences.getString("${category.key}_etag", null)

    fun updatedAt(category: BlockCategory): Long = preferences.getLong("${category.key}_updated_at", 0)

    fun rememberDownload(category: BlockCategory, etag: String?, time: Long) =
        preferences.edit().putString("${category.key}_etag", etag).putLong("${category.key}_updated_at", time).apply()

    fun forgetDownload(category: BlockCategory) = rememberDownload(category, null, 0)

    /** Waktu pemasangan APK yang daftar bawaannya sudah diproses. */
    var blocklistInstallTime: Long
        get() = preferences.getLong("blocklist_install_time", 0)
        set(value) = preferences.edit().putLong("blocklist_install_time", value).apply()
}
