package com.mudahdeal.adblock.filter

import android.content.res.AssetManager

/** Membaca daftar domain kecil dari assets tanpa komentar dan baris kosong. */
fun AssetManager.readDomains(name: String): List<String> =
    open(name).bufferedReader().useLines { lines -> lines.filterNot { it.isBlank() || it.startsWith('#') }.toList() }
