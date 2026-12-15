package com.mudahdeal.adblock

import android.app.Application
import com.mudahdeal.adblock.data.BlockStats
import com.mudahdeal.adblock.data.Settings
import com.mudahdeal.adblock.filter.BlocklistRepository
import com.mudahdeal.adblock.filter.DomainFilter

/** Tempat semua dependensi dirakit; service, job, dan layar memakai instance yang sama. */
class AdBlockApp : Application() {
    val settings by lazy { Settings(this) }
    val stats by lazy { BlockStats(this) }
    val filter by lazy { createFilter() }
    val blocklists by lazy { BlocklistRepository(this, filter, settings) }

    fun setAllowedDomains(domains: Set<String>) {
        settings.allowedDomains = domains
        filter.setAllowedDomains(domains)
    }

    private fun createFilter(): DomainFilter = assets.open(OFFICIAL_SITES).bufferedReader().useLines { lines ->
        DomainFilter(lines.filterNot { it.isBlank() || it.startsWith('#') })
    }.apply { setAllowedDomains(settings.allowedDomains) }

    private companion object {
        const val OFFICIAL_SITES = "allowed-sites.txt"
    }
}
