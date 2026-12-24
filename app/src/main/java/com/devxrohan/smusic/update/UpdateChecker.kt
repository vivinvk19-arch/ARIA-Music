package com.devxrohan.smusic.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches the update manifest and decides whether it describes something
 * newer than the build currently running.
 *
 * Ported from the SMusic (com.elite.music) project's UpdateChecker — same
 * worker endpoint, same manifest shape, same "newer than current build"
 * comparison. Uses plain HttpURLConnection rather than OkHttp since that's
 * what this project's networking already relies on for one-off unauthenticated
 * GETs (this app has no OkHttp dependency directly wired in).
 */
@Singleton
class UpdateChecker @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }

    /** Same worker this update system has always pointed at — now also serves the announcement.
     *  Kept out of source control: value comes from local.properties -> BuildConfig. */
    private val manifestUrl = com.devxrohan.smusic.BuildConfig.UPDATE_MANIFEST_URL

    /**
     * Fetches the combined manifest (update info + announcement) in one
     * network call. Null means the request/parse failed — callers treat
     * that the same as "nothing new to report" everywhere this is used.
     */
    suspend fun checkManifest(): AppManifest? = withContext(Dispatchers.IO) {
        runCatching {
            // Explicit private/custom manifest configuration remains authoritative.
            if (manifestUrl.isNotBlank()) {
                if (!UpdateTrustPolicy.isHttps(manifestUrl)) return@runCatching null
                json.decodeFromString(AppManifest.serializer(), readManifest(manifestUrl))
            } else {
                // Debug previews cannot install production-signed updates.
                if (com.devxrohan.smusic.BuildConfig.DEBUG) return@runCatching null
                val repo = com.devxrohan.smusic.BuildConfig.GITHUB_REPO
                if (!GitHubUpdateManifestPolicy.validRepo(repo)) return@runCatching null
                val body = readManifest("https://api.github.com/repos/$repo/releases/latest")
                GitHubUpdateManifestPolicy.parse(repo, body)?.let { AppManifest(update = it) }
            }
        }.getOrNull()
    }

    private fun readManifest(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "GET"
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.setRequestProperty("Accept", "application/json")
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            check(connection.responseCode in 200..299)
            return connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= GitHubUpdateManifestPolicy.MAX_BYTES)
                    output.write(buffer, 0, count)
                }
                output.toByteArray().toString(Charsets.UTF_8)
            }
        } finally { connection.disconnect() }
    }

    /**
     * Null means "nothing to offer" — covers both a genuine network/parse
     * failure and a manifest that doesn't beat the running build. Those two
     * cases are handled identically everywhere this is called (silently do
     * nothing), so there's no reason to make callers distinguish them.
     */
    suspend fun checkForUpdate(): UpdateInfo? {
        val info = checkManifest()?.update ?: return null
        return info.takeIf { it.versionCode > com.devxrohan.smusic.BuildConfig.VERSION_CODE && UpdateTrustPolicy.isHttps(it.apkUrl) }
    }
}
