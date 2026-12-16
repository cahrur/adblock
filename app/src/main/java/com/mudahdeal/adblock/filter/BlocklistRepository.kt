package com.mudahdeal.adblock.filter

import android.content.Context
import com.mudahdeal.adblock.data.Settings
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Menyediakan daftar domain per kategori. Daftar iklan dibawa APK supaya langsung berfungsi;
 * daftar lain diunduh saat dinyalakan supaya APK tetap kecil.
 */
class BlocklistRepository(
    private val context: Context,
    private val filter: DomainFilter,
    private val settings: Settings,
) {
    private val validator by lazy { BlocklistValidator(context.assets.readDomains(ESSENTIAL_DOMAINS)) }
    private val exceptions by lazy { ListExceptions(context.assets.readDomains(LIST_EXCEPTIONS)) }

    // Dipisah supaya VPN bisa menyala tanpa menunggu unduhan yang sedang berjalan.
    private val fileLock = Any()
    private val updateLock = Any()

    @Throws(IOException::class)
    fun load() = synchronized(fileLock) {
        val installTime = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val isNewInstall = settings.blocklistInstallTime != installTime
        if (isNewInstall) {
            // Aturan di APK bisa berubah, jadi semua daftar perlu diproses ulang pada pembaruan berikutnya.
            BlockCategory.entries.forEach(settings::forgetDownload)
        }
        if (isNewInstall || !isUsable(BlockCategory.ADS)) {
            context.assets.open(BUNDLED_LIST).use { activate(BlockCategory.ADS, compile(BlockCategory.ADS, it, "bundled")) }
            settings.blocklistInstallTime = installTime
        }
        BlockCategory.entries.filter { filter.sizeOf(it) == 0 }.forEach(::openFromDisk)
    }

    /**
     * Menyalakan atau mematikan kategori; [endTime] 0 berarti tanpa batas waktu.
     * Daftar yang belum ada perlu diunduh lewat [update].
     */
    fun setEnabled(category: BlockCategory, isEnabled: Boolean, endTime: Long = 0) = synchronized(fileLock) {
        settings.setCategoryEnabled(category, isEnabled, endTime)
        if (isEnabled) openFromDisk(category) else filter.setBlocklist(category, null)
    }

    /**
     * Memperbarui semua kategori yang menyala; true bila ada yang berubah. Kegagalan satu daftar tidak
     * menghentikan yang lain, tetapi tetap dilaporkan di akhir.
     */
    @Throws(IOException::class)
    fun updateAll(onlyStale: Boolean): Boolean {
        var isChanged = false
        var failure: IOException? = null
        for (category in BlockCategory.entries.filter(settings::isCategoryEnabled)) {
            if (onlyStale && !isStale(category)) continue
            try {
                isChanged = update(category) || isChanged
            } catch (e: IOException) {
                failure = e
            }
        }
        failure?.let { throw it }
        return isChanged
    }

    /** Mengunduh daftar terbaru; mengembalikan false jika daftar sudah yang terbaru. */
    @Throws(IOException::class)
    fun update(category: BlockCategory): Boolean = synchronized(updateLock) {
        val connection = URL(category.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            // User-Agent bawaan Android memuat model HP dan versi sistem.
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (isUsable(category)) settings.etagOf(category)?.let { connection.setRequestProperty("If-None-Match", it) }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_NOT_MODIFIED) {
                if (status != HttpURLConnection.HTTP_OK) throw IOException("HTTP $status")
                val compiled = connection.inputStream.use { compile(category, it, "download") }
                synchronized(fileLock) { activate(category, compiled) }
            }
            settings.rememberDownload(category, connection.getHeaderField("ETag"), System.currentTimeMillis())
            return status == HttpURLConnection.HTTP_OK
        } finally {
            connection.disconnect()
        }
    }

    private fun compile(category: BlockCategory, domains: InputStream, suffix: String): File {
        val temporary = File(context.filesDir, "${category.key}.$suffix.tmp")
        val compiler = BlocklistCompiler(if (category.isOptional) exceptions else null)
        compiler.add(domains)
        if (category == BlockCategory.ADS) context.assets.open(EXTRA_LIST).use(compiler::add)
        compiler.writeTo(temporary)
        // Bila ditolak, daftar lama tetap dipakai.
        validator.validate(Blocklist.open(temporary), category)
        return temporary
    }

    private fun activate(category: BlockCategory, compiled: File) {
        if (!compiled.renameTo(fileOf(category))) throw IOException("Gagal menyimpan daftar")
        openFromDisk(category)
    }

    private fun openFromDisk(category: BlockCategory) {
        if (settings.isCategoryEnabled(category) && isUsable(category)) {
            filter.setBlocklist(category, Blocklist.open(fileOf(category)), settings.endTimeOf(category))
        }
    }

    private fun isStale(category: BlockCategory): Boolean {
        // Dikurangi setengah hari karena jadwal pekerjaan Android tidak selalu tepat waktu.
        val maxAge = TimeUnit.DAYS.toMillis(category.updateIntervalDays) - TimeUnit.HOURS.toMillis(12)
        return !isUsable(category) || System.currentTimeMillis() - settings.updatedAt(category) > maxAge
    }

    private fun isUsable(category: BlockCategory) =
        fileOf(category).length() >= category.minDomains.toLong() * Long.SIZE_BYTES

    private fun fileOf(category: BlockCategory) = File(context.filesDir, "${category.key}.bin")

    private companion object {
        const val BUNDLED_LIST = "blocklist.txt"
        const val ESSENTIAL_DOMAINS = "essential-domains.txt"
        const val EXTRA_LIST = "blocklist-extra.txt"
        const val LIST_EXCEPTIONS = "list-exceptions.txt"
        const val TIMEOUT_MS = 30_000
        const val USER_AGENT = "AdBlock"
    }
}
