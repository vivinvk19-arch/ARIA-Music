package com.devxrohan.smusic.aria

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AriaAiResult(val reply: String, val queries: List<String>)

object AriaAiClient {
    suspend fun ask(endpoint: String, accessToken: String, prompt: String): AriaAiResult = withContext(Dispatchers.IO) {
        val url = URL(endpoint.trimEnd('/') + "/assistant")
        require(url.protocol == "https" && url.userInfo == null)
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.connectTimeout = 10000
            connection.readTimeout = 35000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            connection.outputStream.use { it.write(JSONObject().put("prompt", prompt.take(1000)).toString().toByteArray(Charsets.UTF_8)) }
            check(connection.responseCode == 200) { "Assistant unavailable" }
            val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val queries = data.optJSONArray("queries")
            AriaAiResult(data.optString("reply"), (0 until minOf(queries?.length() ?: 0, 8)).mapNotNull { queries?.optString(it)?.takeIf(String::isNotBlank) })
        } finally { connection.disconnect() }
    }
}
