package com.devxrohan.smusic.aria

import org.junit.Assert.*
import org.junit.Test

class AriaEndpointPolicyTest {
    @Test fun normalizeHttps() = assertEquals("https://example.com/aria", AriaEndpointPolicy.normalize(" https://example.com/aria/ "))
    @Test fun rejectHttpAndSecretsInUrl() {
        listOf("http://example.com", "https://user:pass@example.com", "https://example.com?key=secret", "https://example.com#secret", "https:///assistant", "https://example.com/../other").forEach {
            assertNull(AriaEndpointPolicy.normalize(it))
        }
    }
    @Test fun tokenBounds() {
        assertTrue(AriaEndpointPolicy.validAccessToken("a".repeat(32)))
        assertFalse(AriaEndpointPolicy.validAccessToken("a".repeat(31)))
        assertFalse(AriaEndpointPolicy.validAccessToken("a".repeat(32) + "\n"))
        assertFalse(AriaEndpointPolicy.validAccessToken("a".repeat(257)))
    }
}
