package com.mudahdeal.adblock

import com.mudahdeal.adblock.filter.BlockCategory
import com.mudahdeal.adblock.filter.Blocklist
import com.mudahdeal.adblock.filter.BlocklistCompiler
import com.mudahdeal.adblock.filter.DomainFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FilterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun DomainFilter.blocks(domain: String) = domain.toByteArray().let { match(it, it.size) != null }

    private fun filterOf(text: String): DomainFilter {
        val file = folder.newFile()
        BlocklistCompiler().apply { add(text.byteInputStream()) }.writeTo(file)
        return DomainFilter().apply { setBlocklist(BlockCategory.ADS, Blocklist.open(file)) }
    }

    @Test
    fun blocksDomainAndSubdomainsOnly() {
        val filter = filterOf("# komentar\nads.com\r\nX.Tracker.net")
        assertEquals(2, filter.size)
        assertTrue(filter.blocks("ads.com"))
        assertTrue(filter.blocks("a.b.ads.com"))
        assertTrue(filter.blocks("x.tracker.net"))
        assertFalse(filter.blocks("tracker.net"))
        assertFalse(filter.blocks("myads.com"))
        assertFalse(filter.blocks("ads.com.example.org"))
    }

    @Test
    fun allowedDomainWinsIncludingSubdomains() {
        val filter = filterOf("ads.com")
        filter.setAllowedDomains(setOf("ok.ads.com"))
        assertFalse(filter.blocks("ok.ads.com"))
        assertFalse(filter.blocks("cdn.ok.ads.com"))
        assertTrue(filter.blocks("other.ads.com"))
    }

    @Test
    fun ignoresHtmlAndDuplicates() {
        assertEquals(1, filterOf("<html>\n<a href=\"x.com\">login</a>\nads.com\nads.com\n").size)
    }

    @Test
    fun bundledListBlocksAdNetworksButNotEverydayServices() {
        val file = folder.newFile()
        val compiler = BlocklistCompiler()
        listOf("blocklist.txt", "blocklist-extra.txt").forEach { name ->
            File("src/main/assets/$name").inputStream().use(compiler::add)
        }
        assertTrue(compiler.writeTo(file) > 200_000)
        val sites = File("src/main/assets/allowed-sites.txt").readLines().filterNot { it.isBlank() || it.startsWith('#') }
        val filter = DomainFilter(sites.asSequence()).apply { setBlocklist(BlockCategory.ADS, Blocklist.open(file)) }
        assertEquals(emptyList<String>(), sites.filter { filter.blocks(it) })
        assertEquals(emptyList<String>(), AD_DOMAINS.filterNot { filter.blocks(it) })
        assertEquals(emptyList<String>(), EVERYDAY_DOMAINS.filter { filter.blocks(it) })
    }

    private companion object {
        val AD_DOMAINS = listOf(
            "googleads.g.doubleclick.net", "x1.doubleclick.net",
            "pagead2.googlesyndication.com", "www.googleadservices.com",
            "app-measurement.com", "config.unityads.unity3d.com", "auction.unityads.unity3d.com",
            "ms.applovin.com", "api.vungle.com", "config.inmobi.com", "init.supersonicads.com",
            "live.chartboost.com", "net.rayjump.com", "api.pangle.io", "ads.adcolony.com", "an.facebook.com",
            "req.startappservice.com", "sdk.moloco.com", "cdn.taboola.com", "widgets.outbrain.com",
            "bidder.criteo.com", "c.amazon-adsystem.com", "popads.net", "rt.applovin.com", "ads.vungle.com", "connect.tapjoy.com",
        )
        val EVERYDAY_DOMAINS = listOf(
            "google.com", "ads.google.com", "business.facebook.com", "www.google.co.id", "play.googleapis.com", "fcm.googleapis.com", "mtalk.google.com",
            "firebaseremoteconfig.googleapis.com", "facebook.com", "graph.facebook.com", "mmg.whatsapp.net",
            "www.instagram.com", "www.youtube.com", "googlevideo.com", "www.tiktok.com", "www.bca.co.id",
            "www.tokopedia.com", "shopee.co.id", "api.gojek.com", "www.detik.com", "www.kompas.com", "unity.com",
        )
    }
}
