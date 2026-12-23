package com.devxrohan.smusic.aria.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/** App-specific Drive storage. The Google access token is held only for the open screen session. */
class DrivePlaylistClient(private val token: String) {
    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val FILE_NAME = "aria-playlists-v1.json"
        private const val BASE = "https://www.googleapis.com"
    }
    data class Account(val id: String, val label: String)
    data class BackupVersion(val id: String, val createdTime: String)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun request(path: String, method: String = "GET", data: ByteArray? = null, type: String? = null): ByteArray {
        val connection = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.requestMethod = method
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (data != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", type ?: "application/json")
                connection.setFixedLengthStreamingMode(data.size)
                connection.outputStream.use { it.write(data) }
            }
            check(connection.responseCode in 200..299) { "Google Drive request failed (HTTP ${connection.responseCode})" }
            return connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                val output = ByteArrayOutputStream()
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    require(output.size() + read <= PlaylistSnapshotPolicy.MAX_BYTES) { "Response exceeds size limit" }
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        } finally { connection.disconnect() }
    }
    suspend fun account(): Account = withContext(Dispatchers.IO) {
        val user = JSONObject(request("/drive/v3/about?fields=" + enc("user(permissionId,emailAddress,displayName)")).toString(Charsets.UTF_8)).getJSONObject("user")
        val id = user.getString("permissionId")
        require(id.isNotBlank() && id.length <= 256)
        Account(id, user.optString("emailAddress").ifBlank { user.optString("displayName").ifBlank { "Google account" } })
    }
    suspend fun upload(snapshot: PlaylistSnapshot) = withContext(Dispatchers.IO) {
        require(account().id == snapshot.owner) { "Google account changed" }
        val bytes = PlaylistSnapshotPolicy.encode(snapshot)
        val boundary = "aria-" + UUID.randomUUID()
        val metadata = JSONObject().put("name", FILE_NAME).put("parents", JSONArray().put("appDataFolder")).toString()
        val prefix = ("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
            "--$boundary\r\nContent-Type: application/json\r\n\r\n").toByteArray(Charsets.UTF_8)
        val body = prefix + bytes + "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        request("/upload/drive/v3/files?uploadType=multipart&fields=id", "POST", body, "multipart/related; boundary=$boundary")
        Unit
    }
    /** List immutable snapshots in this account's appDataFolder. No remote files are modified. */
    suspend fun versions(expectedOwner: String): List<BackupVersion> = withContext(Dispatchers.IO) {
        require(account().id == expectedOwner) { "Google account changed" }
        val response = JSONObject(request("/drive/v3/files?spaces=appDataFolder&pageSize=20&orderBy=createdTime%20desc&fields=files(id,createdTime)&q=" +
            enc("name = '$FILE_NAME' and trashed = false")).toString(Charsets.UTF_8))
        val list = response.getJSONArray("files")
        (0 until list.length()).map { index ->
            val file = list.getJSONObject(index)
            val id = file.getString("id")
            require(id.matches(Regex("[A-Za-z0-9_-]{1,200}")))
            BackupVersion(id, file.optString("createdTime"))
        }
    }

    suspend fun download(expectedOwner: String, version: BackupVersion): PlaylistSnapshot = withContext(Dispatchers.IO) {
        require(account().id == expectedOwner) { "Google account changed" }
        require(version.id.matches(Regex("[A-Za-z0-9_-]{1,200}")))
        PlaylistSnapshotPolicy.decode(request("/drive/v3/files/${version.id}?alt=media"), expectedOwner)
    }

    suspend fun latest(expectedOwner: String): PlaylistSnapshot? =
        versions(expectedOwner).firstOrNull()?.let { download(expectedOwner, it) }
}
