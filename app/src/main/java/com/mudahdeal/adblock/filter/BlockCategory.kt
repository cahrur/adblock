package com.mudahdeal.adblock.filter

import com.mudahdeal.adblock.BuildConfig

/**
 * Jenis situs yang diblokir. Masing-masing punya daftar sendiri supaya bisa dinyalakan terpisah.
 * Urutan menentukan kategori yang dilaporkan bila sebuah domain ada di beberapa daftar.
 *
 * @property minDomains daftar yang lebih pendek dianggap rusak dan ditolak.
 * @property intendedDomains layanan penting yang memang sengaja diblokir kategori ini.
 */
enum class BlockCategory(
    val key: String,
    val url: String,
    val updateIntervalDays: Long = 3,
    val isOptional: Boolean = true,
    val isOnByDefault: Boolean = false,
    val minDomains: Int = 10_000,
    val intendedDomains: Set<String> = emptySet(),
) {
    GAMBLING("gambling", BuildConfig.GAMBLING_LIST_URL),

    // Situs penipuan cepat berganti, jadi diperbarui setiap hari.
    MALWARE("malware", BuildConfig.MALWARE_LIST_URL, updateIntervalDays = 1, isOnByDefault = true),
    ADULT("adult", BuildConfig.ADULT_LIST_URL),
    SOCIAL(
        "social",
        BuildConfig.SOCIAL_LIST_URL,
        minDomains = 2_000,
        intendedDomains = setOf("www.facebook.com", "www.instagram.com", "www.tiktok.com"),
    ),
    ADS("blocklist", BuildConfig.BLOCKLIST_URL, isOptional = false, isOnByDefault = true),
}
