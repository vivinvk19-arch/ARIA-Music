package com.devxrohan.smusic.update

import java.net.URI

/** Conservative release policy: exact package and current signer continuity. */
object UpdateTrustPolicy {
    fun isHttps(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
            uri.rawUserInfo == null && uri.fragment == null
    }.getOrDefault(false)

    fun accepts(
        installedPackage: String,
        installedVersion: Long,
        installedSigners: Set<String>,
        archivePackage: String,
        archiveVersion: Long,
        archiveSigners: Set<String>,
        expectedVersion: Long,
    ): Boolean = installedPackage.isNotBlank() &&
        installedPackage == archivePackage &&
        archiveVersion > installedVersion && archiveVersion == expectedVersion &&
        installedSigners.isNotEmpty() && installedSigners == archiveSigners
}
