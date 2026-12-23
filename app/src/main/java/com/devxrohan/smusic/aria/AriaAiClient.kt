package com.devxrohan.smusic.aria

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class AriaAiHttpException(val statusCode: Int) : java.io.IOException("Assistant HTTP $statusCode")

data class AriaAiResult(val reply: String, val queries: List<String>)

object AriaAiClient {
    private fun request(endpoint: String, accessToken: String, path: String, prompt: String? = null): JSONObject {
        val base = requireNotNull(AriaEndpointPolicy.normalize(endpoint)) { "Invalid HTTPS backend URL" }
        require(AriaEndpointPolicy.validAccessToken(accessToken)) { "Invalid access token" }
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = if (prompt == null) "GET" else "POST"
            connection.connectTimeout = 10000
            connection.readTimeout = 35000
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            if (prompt != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val data = JSONObject().put("prompt", prompt.take(1000)).toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(data.size)
                connection.outputStream.use { it.write(data) }
            }
            val code = connection.responseCode
            if (code != 200) throw AriaAiHttpException(code)
            return connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= 32768) { "Assistant response too large" }
                    output.write(buffer, 0, count)
                }
                JSONObject(output.toByteArray().toString(Charsets.UTF_8))
            }
        } finally { connection.disconnect() }
    }

    /** Authenticated check without calling a paid or quota-limited AI model. */
    suspend fun check(endpoint: String, accessToken: String): Boolean = withContext(Dispatchers.IO) {
        request(endpoint, accessToken, "/session").optBoolean("authorized")
    }

    suspend fun ask(endpoint: String, accessToken: String, prompt: String): AriaAiResult = withContext(Dispatchers.IO) {
        val data = request(endpoint, accessToken, "/assistant", prompt)
        val queries = data.optJSONArray("queries")
        AriaAiResult(data.optString("reply").take(1000), (0 until minOf(queries?.length() ?: 0, 8)).mapNotNull {
            queries?.optString(it)?.trim()?.take(150)?.takeIf(String::isNotBlank)
        }.distinct())
    }
}
