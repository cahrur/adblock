package com.mudahdeal.adblock

import android.content.SharedPreferences
import com.mudahdeal.adblock.security.PinLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class PinLockTest {
    private val stored = HashMap<String, Any?>()
    private var now = 1_000_000L
    private val lock = PinLock(fakePreferences(), clock = { now })

    @Test
    fun acceptsOnlyTheRightPinAndNeverStoresIt() {
        assertFalse(lock.isEnabled)
        lock.setPin("4821")
        assertTrue(lock.isEnabled)
        assertTrue(lock.verify("4821"))
        assertFalse(lock.verify("4822"))
        assertTrue(stored.values.none { it.toString().contains("4821") })
        lock.remove()
        assertFalse(lock.isEnabled)
    }

    @Test
    fun makesGuessingWait() {
        lock.setPin("4821")
        repeat(5) { assertFalse(lock.verify("0000")) }
        assertEquals(30_000, lock.remainingWaitMs())
        assertFalse("PIN benar pun ditolak selama menunggu", lock.verify("4821"))
        now += 30_000
        assertFalse(lock.verify("0000"))
        assertEquals(60_000, lock.remainingWaitMs())
        now = 5_000
        assertEquals("Menyalakan ulang HP tidak menghapus masa tunggu", 60_000, lock.remainingWaitMs())
        now += 60_000
        assertTrue(lock.verify("4821"))
        assertEquals(0, lock.remainingWaitMs())
    }

    @Test
    fun validatesFormat() {
        assertTrue(PinLock.isValid("1234"))
        listOf("", "123", "123456789", "12a4").forEach { assertFalse(it, PinLock.isValid(it)) }
    }

    private fun fakePreferences(): SharedPreferences {
        lateinit var editor: SharedPreferences.Editor
        editor = proxy { name, args ->
            when {
                name.startsWith("put") -> stored[args[0] as String] = args[1]
                name == "remove" -> stored.remove(args[0])
                name == "clear" -> stored.clear()
            }
            if (name == "apply") null else editor
        }
        return proxy { name, args ->
            when (name) {
                "edit" -> editor
                "contains" -> args[0] in stored
                else -> stored[args[0]] ?: args[1]
            }
        }
    }

    private inline fun <reified T> proxy(crossinline handle: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            handle(method.name, args ?: emptyArray())
        } as T
}
