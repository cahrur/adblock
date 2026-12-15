package com.mudahdeal.adblock

import com.mudahdeal.adblock.vpn.PendingQueries
import com.mudahdeal.adblock.vpn.PendingQuery
import com.mudahdeal.adblock.vpn.UpstreamSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class VpnLogicTest {
    private val first = InetAddress.getByName("192.0.2.1")
    private val second = InetAddress.getByName("192.0.2.2")

    private val selector = UpstreamSelector().apply { reset(listOf(first, second)) }

    @Test
    fun singleLostQueryDoesNotSwitchServer() {
        selector.next(0)
        assertEquals(first, selector.next(60_000))
        assertTrue(selector.onReplyFrom(first))
        assertEquals(first, selector.next(120_000))
    }

    @Test
    fun silentServerIsReplacedThenRetriedLater() {
        repeat(3) { assertEquals(first, selector.next(0)) }
        assertEquals(second, selector.next(3_000))
        assertTrue(selector.onReplyFrom(second))
        assertEquals(second, selector.next(10_000))
        selector.onReplyFrom(second)
        assertEquals(first, selector.next(310_000))
    }

    @Test
    fun ignoresRepliesFromUnknownServer() {
        assertFalse(selector.onReplyFrom(InetAddress.getByName("203.0.113.9")))
    }

    @Test
    fun pendingQueryNeedsMatchingIdAndName() {
        val pending = PendingQueries()
        val id = pending.add(PendingQuery(7, 1, 2, 3, nameHash = 99, message = ByteArray(0)))
        assertNull(pending.take(id, 98))
        assertNotNull(pending.take(id, 99))
        assertNull(pending.take(id, 99))
    }
}
