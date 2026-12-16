package com.mudahdeal.adblock.security

import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PIN pengunci pengaturan. Yang disimpan hanya hash bersalt di perangkat ini, bukan PIN-nya.
 * [clock] memakai waktu sejak HP menyala supaya masa tunggu tidak bisa dilewati dengan mengubah jam.
 */
class PinLock(private val preferences: SharedPreferences, private val clock: () -> Long) {

    val isEnabled: Boolean get() = preferences.contains(KEY_HASH)

    fun setPin(pin: String) {
        require(isValid(pin)) { "PIN harus $MIN_LENGTH sampai $MAX_LENGTH angka" }
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        preferences.edit()
            .putString(KEY_SALT, encode(salt))
            .putString(KEY_HASH, encode(hash(pin, salt)))
            .remove(KEY_FAILURES)
            .remove(KEY_FAILED_AT)
            .apply()
    }

    fun remove() = preferences.edit().clear().apply()

    /** Selalu gagal selama masa tunggu, walau PIN benar. Lambat dengan sengaja; jangan panggil dari thread UI. */
    @Synchronized
    fun verify(pin: String): Boolean {
        if (remainingWaitMs() > 0) return false
        val salt = decode(KEY_SALT) ?: return false
        val expected = decode(KEY_HASH) ?: return false
        val isCorrect = MessageDigest.isEqual(hash(pin, salt), expected)
        val failures = if (isCorrect) 0 else preferences.getInt(KEY_FAILURES, 0) + 1
        preferences.edit().putInt(KEY_FAILURES, failures).putLong(KEY_FAILED_AT, clock()).apply()
        return isCorrect
    }

    /** Sisa masa tunggu setelah terlalu banyak salah, atau 0 bila boleh mencoba. */
    fun remainingWaitMs(): Long {
        val excess = preferences.getInt(KEY_FAILURES, 0) - FREE_ATTEMPTS
        if (excess < 0) return 0
        val now = clock()
        val failedAt = preferences.getLong(KEY_FAILED_AT, 0)
        if (now < failedAt) {
            // HP baru dinyalakan ulang, jadi masa tunggu dihitung dari awal.
            preferences.edit().putLong(KEY_FAILED_AT, now).apply()
            return waitFor(excess)
        }
        return (waitFor(excess) - (now - failedAt)).coerceAtLeast(0)
    }

    private fun waitFor(excess: Int) = (FIRST_WAIT_MS shl excess.coerceAtMost(MAX_DOUBLINGS)).coerceAtMost(MAX_WAIT_MS)

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, HASH_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
    private fun decode(key: String) = preferences.getString(key, null)?.let(Base64.getDecoder()::decode)

    companion object {
        const val MIN_LENGTH = 4
        const val MAX_LENGTH = 8

        private const val KEY_SALT = "salt"
        private const val KEY_HASH = "hash"
        private const val KEY_FAILURES = "failures"
        private const val KEY_FAILED_AT = "failed_at"
        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256
        private const val ITERATIONS = 120_000
        private const val FREE_ATTEMPTS = 5
        private const val FIRST_WAIT_MS = 30_000L
        private const val MAX_DOUBLINGS = 7
        private const val MAX_WAIT_MS = 3_600_000L

        fun isValid(pin: String) = pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }
    }
}
