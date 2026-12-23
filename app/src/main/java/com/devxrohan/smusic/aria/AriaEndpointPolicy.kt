package com.devxrohan.smusic.aria

import java.net.URI

object AriaEndpointPolicy {
    /** Accept only a configured HTTPS origin or reverse-proxy base path. */
    fun normalize(raw: String): String? = runCatching {
        val uri = URI(raw.trim())
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank())
        require(uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null)
        require(uri.port == -1 || uri.port in 1..65535)
        // URI.normalize() can leave leading parent segments intact.
        require(uri.rawPath.split('/').none { it == "." || it == ".." })
        require(uri.normalize().rawPath == uri.rawPath)
        require(!uri.rawPath.contains("%") && !uri.rawPath.contains("//"))
        uri.toASCIIString().trimEnd('/')
    }.getOrNull()

    fun validAccessToken(value: String): Boolean =
        value.length in 32..256 && value.all { it.code in 33..126 }
}
