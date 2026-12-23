package com.devxrohan.smusic.update

import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse

class UpdateTrustPolicyTest {
    private fun accepted(pkg: String = "aria", code: Long = 4, signers: Set<String> = setOf("A"), expected: Long = 4) =
        UpdateTrustPolicy.accepts("aria", 3, setOf("A"), pkg, code, signers, expected)

    @Test fun genuineNewerUpdate() = assertTrue(accepted())
    @Test fun wrongPackage() = assertFalse(accepted(pkg = "other"))
    @Test fun downgrade() = assertFalse(accepted(code = 2, expected = 2))
    @Test fun sameVersion() = assertFalse(accepted(code = 3, expected = 3))
    @Test fun wrongVersion() = assertFalse(accepted(code = 5))
    @Test fun wrongSigner() = assertFalse(accepted(signers = setOf("B")))
    @Test fun unsigned() = assertFalse(accepted(signers = emptySet()))
    @Test fun extraSigner() = assertFalse(accepted(signers = setOf("A", "B")))
    @Test fun httpsOnly() {
        assertTrue(UpdateTrustPolicy.isHttps("https://github.com/aria/release.apk"))
        assertFalse(UpdateTrustPolicy.isHttps("http://github.com/aria/release.apk"))
        assertFalse(UpdateTrustPolicy.isHttps("https://user@github.com/a.apk"))
        assertFalse(UpdateTrustPolicy.isHttps("file:///tmp/a.apk"))
    }
}
