package com.mudahdeal.adblock

import com.mudahdeal.adblock.filter.BlockCategory
import com.mudahdeal.adblock.filter.Blocklist
import com.mudahdeal.adblock.filter.BlocklistCompiler
import com.mudahdeal.adblock.filter.BlocklistValidator
import com.mudahdeal.adblock.filter.DomainFilter
import com.mudahdeal.adblock.filter.ListExceptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class CategoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun blocklistOf(text: String, exceptions: ListExceptions? = null): Blocklist {
        val file = folder.newFile()
        BlocklistCompiler(exceptions).apply { add(text.byteInputStream()) }.writeTo(file)
        return Blocklist.open(file)
    }

    private fun DomainFilter.categoryOf(domain: String) = domain.toByteArray().let { match(it, it.size) }

    @Test
    fun reportsCategoryAndCanBeSwitchedOff() {
        val filter = DomainFilter()
        filter.setBlocklist(BlockCategory.ADS, blocklistOf("ads.com\nshared.com"))
        filter.setBlocklist(BlockCategory.GAMBLING, blocklistOf("slot.com\nshared.com"))
        assertEquals(BlockCategory.ADS, filter.categoryOf("x.ads.com"))
        assertEquals(BlockCategory.GAMBLING, filter.categoryOf("www.slot.com"))
        assertEquals(BlockCategory.GAMBLING, filter.categoryOf("shared.com"))
        filter.setBlocklist(BlockCategory.GAMBLING, null)
        assertNull(filter.categoryOf("www.slot.com"))
        assertEquals(BlockCategory.ADS, filter.categoryOf("shared.com"))
    }

    @Test
    fun allowedDomainWinsInEveryCategory() {
        val filter = DomainFilter()
        filter.setBlocklist(BlockCategory.MALWARE, blocklistOf("bad.com"))
        filter.setAllowedDomains(setOf("bad.com"))
        assertNull(filter.categoryOf("www.bad.com"))
    }

    @Test
    fun skipsExceptionsAndOfficialInstitutionsButKeepsHackedSubdomains() {
        val exceptions = ListExceptions(listOf("365scores.com"))
        val filter = DomainFilter()
        val text = "365scores.com\nkab.go.id\nkampus.ac.id\nlogin.kampus.ac.id\nslot.com\ngo.id.evil.com"
        filter.setBlocklist(BlockCategory.MALWARE, blocklistOf(text, exceptions))
        assertNull(filter.categoryOf("www.365scores.com"))
        assertNull(filter.categoryOf("www.kab.go.id"))
        assertNull(filter.categoryOf("kampus.ac.id"))
        assertEquals(BlockCategory.MALWARE, filter.categoryOf("login.kampus.ac.id"))
        assertEquals(BlockCategory.MALWARE, filter.categoryOf("go.id.evil.com"))
        assertEquals(BlockCategory.MALWARE, filter.categoryOf("slot.com"))
    }

    @Test
    fun focusModeEndsOnTime() {
        var now = 1_000L
        val filter = DomainFilter(clock = { now })
        filter.setBlocklist(BlockCategory.SOCIAL, blocklistOf("social.com"), endTime = 2_000)
        assertEquals(BlockCategory.SOCIAL, filter.categoryOf("www.social.com"))
        now = 2_000
        assertNull(filter.categoryOf("www.social.com"))
    }

    @Test
    fun onlySocialListMayBlockSocialNetworks() {
        val text = (1..10_000).joinToString("\n") { "site$it.com" } + "\nfacebook.com"
        val validator = BlocklistValidator(listOf("www.facebook.com", "www.bank.co.id"))
        validator.validate(blocklistOf(text), BlockCategory.SOCIAL)
        assertThrows(IOException::class.java) { validator.validate(blocklistOf(text), BlockCategory.ADULT) }
        assertThrows(IOException::class.java) { validator.validate(blocklistOf("$text\nbank.co.id"), BlockCategory.SOCIAL) }
    }
}
