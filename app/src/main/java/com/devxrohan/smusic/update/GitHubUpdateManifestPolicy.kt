package com.devxrohan.smusic.update

import java.net.URI
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Only stable-release metadata with an explicit Android version code is eligible. */
object GitHubUpdateManifestPolicy {
    const val MAX_BYTES = 512 * 1024
    private const val MARKER = "<!-- aria-update:"
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable private data class Release(
        val draft: Boolean,
        val prerelease: Boolean,
        val body: String? = null,
        val assets: List<Asset> = emptyList()
    )
    @Serializable private data class Asset(val name: String, val browser_download_url: String, val size: Long)
    @Serializable private data class Marker(val versionCode: Int, val versionName: String, val assetName: String)

    fun validRepo(repo: String): Boolean = Regex("[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+").matches(repo) &&
        repo.substringAfter('/') !in setOf(".", "..")

    fun parse(repo: String, response: String): UpdateInfo? = runCatching {
        require(validRepo(repo) && response.toByteArray(Charsets.UTF_8).size <= MAX_BYTES)
        val release = json.decodeFromString(Release.serializer(), response)
        require(!release.draft && !release.prerelease)
        val body = requireNotNull(release.body)
        val start = body.indexOf(MARKER)
        require(start >= 0 && body.indexOf(MARKER, start + MARKER.length) == -1)
        val end = body.indexOf("-->", start + MARKER.length)
        require(end >= 0)
        val marker = json.decodeFromString(Marker.serializer(), body.substring(start + MARKER.length, end).trim())
        require(marker.versionCode > 0 && marker.versionName.isNotBlank() && marker.versionName.length <= 100)
        require(Regex("[A-Za-z0-9_.-]+\\.apk").matches(marker.assetName))
        val asset = release.assets.single { it.name == marker.assetName }
        require(asset.size > 0)
        val uri = URI(asset.browser_download_url)
        require(UpdateTrustPolicy.isHttps(asset.browser_download_url) && uri.host.equals("github.com", ignoreCase = true))
        require((uri.port == -1 || uri.port == 443) && uri.rawQuery == null &&
            uri.rawPath == uri.normalize().rawPath && !uri.rawPath.contains('%'))
        val prefix = "/$repo/releases/download/"
        require(uri.rawPath.startsWith(prefix) && uri.rawPath.removePrefix(prefix).split('/').let {
            it.size == 2 && it[0].isNotBlank() && it[0] !in setOf(".", "..") && it[1] == marker.assetName
        })
        UpdateInfo(marker.versionCode, marker.versionName, asset.browser_download_url,
            body.removeRange(start, end + 3).trim().take(10000), asset.size)
    }.getOrNull()
}
