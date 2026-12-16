package com.mudahdeal.adblock.filter

import com.mudahdeal.adblock.BuildConfig

/**
 * Jenis situs yang diblokir. Masing-masing punya daftar sendiri supaya bisa dinyalakan terpisah.
 * Urutan menentukan kategori yang dilaporkan bila sebuah domain ada di beberapa daftar.
 */
enum class BlockCategory(
    val key: String,
    val url: String,
    val updateIntervalDays: Long,
    val isOptional: Boolean,
    val isOnByDefault: Boolean,
) {
    GAMBLING("gambling", BuildConfig.GAMBLING_LIST_URL, updateIntervalDays = 3, isOptional = true, isOnByDefault = false),

    // Situs penipuan cepat berganti, jadi diperbarui setiap hari.
    MALWARE("malware", BuildConfig.MALWARE_LIST_URL, updateIntervalDays = 1, isOptional = true, isOnByDefault = true),
    ADS("blocklist", BuildConfig.BLOCKLIST_URL, updateIntervalDays = 3, isOptional = false, isOnByDefault = true),
}
