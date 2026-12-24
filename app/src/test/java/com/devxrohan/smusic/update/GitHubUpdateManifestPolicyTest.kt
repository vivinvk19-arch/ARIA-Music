package com.devxrohan.smusic.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubUpdateManifestPolicyTest {
    private val repo = "owner/ARIA-Music"
    private val stable = """{"draft":false,"prerelease":false,"body":"Notes\n<!-- aria-update: {\"versionCode\":5,\"versionName\":\"2.0.0\",\"assetName\":\"ARIA.apk\"} -->","assets":[{"name":"ARIA.apk","browser_download_url":"https://github.com/owner/ARIA-Music/releases/download/v2.0.0/ARIA.apk","size":123}]}"""

    @Test fun explicitVersionAndOfficialAsset() {
        val result = requireNotNull(GitHubUpdateManifestPolicy.parse(repo, stable))
        assertEquals(5, result.versionCode)
        assertEquals("2.0.0", result.versionName)
        assertEquals(123L, result.apkSize)
        assertEquals("Notes", result.changelog)
    }

    @Test fun ignorePreviewsDraftsAndMissingVersion() {
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("\"prerelease\":false", "\"prerelease\":true")))
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("\"draft\":false", "\"draft\":true")))
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("aria-update:", "release:")))
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("Notes", "<!-- aria-update: duplicate -->")))
    }

    @Test fun rejectOtherOriginsAndRepository() {
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("https://github.com/", "https://example.com/")))
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("/owner/ARIA-Music/", "/other/ARIA-Music/")))
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("\"name\":\"ARIA.apk\"", "\"name\":\"other.apk\"")))
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("github.com/", "github.com:444/")))
        assertNull(GitHubUpdateManifestPolicy.parse(repo, stable.replace("/v2.0.0/", "/%2e%2e/")))
    }
}
