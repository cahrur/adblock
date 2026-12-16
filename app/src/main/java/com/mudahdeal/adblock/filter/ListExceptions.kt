package com.mudahdeal.adblock.filter

/**
 * Entri yang dilewati saat daftar judi dan situs berbahaya diproses. Selain [domains], domain utama lembaga
 * resmi (misalnya "namakab.go.id") ikut dilewati: situs itu masuk daftar karena pernah diretas, dan
 * memblokirnya akan mematikan seluruh layanannya. Subdomain yang disebut khusus tetap diblokir.
 */
class ListExceptions(domains: List<String>) {
    private val hashes = domains.map(DomainHash::of).toLongArray().apply { sort() }

    fun contains(name: ByteArray, length: Int, hash: Long) =
        hashes.binarySearch(hash) >= 0 || isOfficialInstitution(name, length)

    private fun isOfficialInstitution(name: ByteArray, length: Int): Boolean {
        val suffix = OFFICIAL_SUFFIXES.find { endsWith(name, length, it) } ?: return false
        return (0 until length - suffix.size).none { name[it] == DOT }
    }

    private fun endsWith(name: ByteArray, length: Int, suffix: ByteArray): Boolean {
        val offset = length - suffix.size
        return offset > 0 && suffix.indices.all { name[offset + it] == suffix[it] }
    }

    private companion object {
        const val DOT = '.'.code.toByte()
        val OFFICIAL_SUFFIXES = listOf(".go.id", ".ac.id", ".sch.id", ".mil.id", ".desa.id").map { it.toByteArray() }
    }
}
