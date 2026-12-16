package com.mudahdeal.adblock

import android.app.Application
import android.os.SystemClock
import com.mudahdeal.adblock.data.BlockStats
import com.mudahdeal.adblock.data.Settings
import com.mudahdeal.adblock.filter.BlocklistRepository
import com.mudahdeal.adblock.filter.DomainFilter
import com.mudahdeal.adblock.filter.readDomains
import com.mudahdeal.adblock.security.PinLock

/** Tempat semua dependensi dirakit; service, job, dan layar memakai instance yang sama. */
class AdBlockApp : Application() {
    val settings by lazy { Settings(this) }
    val stats by lazy { BlockStats(this) }
    val pinLock by lazy { PinLock(getSharedPreferences("pin", MODE_PRIVATE), SystemClock::elapsedRealtime) }
    val filter by lazy { createFilter() }
    val blocklists by lazy { BlocklistRepository(this, filter, settings) }

    fun setAllowedDomains(domains: Set<String>) {
        settings.allowedDomains = domains
        filter.setAllowedDomains(domains)
    }

    private fun createFilter() = DomainFilter(assets.readDomains(OFFICIAL_SITES).asSequence())
        .apply { setAllowedDomains(settings.allowedDomains) }

    private companion object {
        const val OFFICIAL_SITES = "allowed-sites.txt"
    }
}
