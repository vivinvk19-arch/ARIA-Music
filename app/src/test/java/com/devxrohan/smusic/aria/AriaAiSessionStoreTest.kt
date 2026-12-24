package com.devxrohan.smusic.aria

import org.junit.Assert.*
import org.junit.Test

class AriaAiSessionStoreTest {
    private val token = "test-" + "a".repeat(32)

    @Test fun connectionSurvivesScreenRecreationInSameProcess() {
        val store = AriaAiSessionStore()
        val connected = store.connect(" https://example.test/aria/ ", token)
        assertSame(connected, store.current())
        assertEquals("https://example.test/aria", connected.endpoint)
        assertFalse(connected.toString().contains(token))
        store.clear()
        assertNull(store.current())
    }

    @Test fun staleFailureDoesNotClearNewConnection() {
        val store = AriaAiSessionStore()
        val old = store.connect("https://old.example.test", token)
        val next = store.connect("https://new.example.test", token + "b")
        store.clearIfCurrent(old)
        assertSame(next, store.current())
        store.clearIfCurrent(next)
        assertNull(store.current())
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidEndpointRejected() { AriaAiSessionStore().connect("http://example.test", token) }

    @Test(expected = IllegalArgumentException::class)
    fun invalidTokenRejected() { AriaAiSessionStore().connect("https://example.test", "weak") }
}
