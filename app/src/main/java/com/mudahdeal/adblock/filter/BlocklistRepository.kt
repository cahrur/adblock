package com.mudahdeal.adblock.filter

import android.content.Context
import com.mudahdeal.adblock.BuildConfig
import com.mudahdeal.adblock.data.Settings
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Menyediakan blocklist: versi bawaan APK saat pertama dibuka, lalu versi unduhan terbaru. */
class BlocklistRepository(
    private val context: Context,
    private val filter: DomainFilter,
    private val settings: Settings,
) {
    private val compiledFile = File(context.filesDir, "blocklist.bin")

    @Synchronized
    fun load() {
        if (filter.blocklist.size > 0) return
        val installTime = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val isUsable = compiledFile.length() >= MIN_DOMAINS * Long.SIZE_BYTES
        if (isUsable && settings.blocklistInstallTime == installTime) {
            filter.blocklist = Blocklist.open(compiledFile)
            return
        }
        // Aplikasi baru dipasang atau diperbarui: pakai daftar bawaan APK, lalu biarkan pembaruan mengunduh penuh.
        context.assets.open(BUNDLED_LIST).use(::install)
        settings.blocklistEtag = null
        settings.blocklistUpdatedAt = 0
        settings.blocklistInstallTime = installTime
    }

    /** Mengunduh daftar terbaru; mengembalikan false jika daftar sudah yang terbaru. */
    @Synchronized
    @Throws(IOException::class)
    fun update(): Boolean {
        val connection = URL(BuildConfig.BLOCKLIST_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            // User-Agent bawaan Android memuat model HP dan versi sistem.
            connection.setRequestProperty("User-Agent", USER_AGENT)
            settings.blocklistEtag?.let { connection.setRequestProperty("If-None-Match", it) }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_NOT_MODIFIED) {
                if (status != HttpURLConnection.HTTP_OK) throw IOException("HTTP $status")
                connection.inputStream.use(::install)
                settings.blocklistEtag = connection.getHeaderField("ETag")
            }
            settings.blocklistUpdatedAt = System.currentTimeMillis()
            return status == HttpURLConnection.HTTP_OK
        } finally {
            connection.disconnect()
        }
    }

    private fun install(domains: InputStream) {
        val temporary = File(context.filesDir, "blocklist.tmp")
        val compiler = BlocklistCompiler()
        compiler.add(domains)
        context.assets.open(EXTRA_LIST).use(compiler::add)
        val count = compiler.writeTo(temporary)
        // Daftar yang terlalu pendek berarti unduhan rusak; daftar lama tetap dipakai.
        if (count < MIN_DOMAINS) throw IOException("Daftar tidak valid: $count domain")
        if (!temporary.renameTo(compiledFile)) throw IOException("Gagal menyimpan daftar")
        filter.blocklist = Blocklist.open(compiledFile)
    }

    private companion object {
        const val BUNDLED_LIST = "blocklist.txt"
        const val EXTRA_LIST = "blocklist-extra.txt"
        const val MIN_DOMAINS = 10_000
        const val TIMEOUT_MS = 30_000
        const val USER_AGENT = "AdBlock"
    }
}
