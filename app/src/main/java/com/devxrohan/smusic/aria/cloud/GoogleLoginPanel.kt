package com.devxrohan.smusic.aria.cloud

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.devxrohan.smusic.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

private data class VerifiedProfile(val subject: String, val email: String, val name: String)

/** A verified local profile, not a bearer session or permission to any cloud data. */
private object GoogleLoginState {
    var profile by mutableStateOf<VerifiedProfile?>(null)
}

private object GoogleLoginClient {
    private val base = BuildConfig.ARIA_GOOGLE_LOGIN_BASE_URL.trimEnd('/')
    val clientId = BuildConfig.ARIA_GOOGLE_WEB_CLIENT_ID.trim()
    val configured: Boolean get() = runCatching {
        val uri = URI(base)
        uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.rawUserInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null &&
            clientId.endsWith(".apps.googleusercontent.com")
    }.getOrDefault(false)

    private suspend fun post(path: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        require(configured)
        val conn = URL(base + path).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Cache-Control", "no-store")
            val data = body.toString().toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(data.size)
            conn.outputStream.use { it.write(data) }
            check(conn.responseCode == 200)
            val response = conn.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(output.size() + n <= 16384)
                    output.write(buffer, 0, n)
                }
                output.toByteArray()
            }
            JSONObject(response.toString(Charsets.UTF_8))
        } finally { conn.disconnect() }
    }

    suspend fun challenge(): String = post("/google/challenge", JSONObject()).getString("nonce")
        .also { require(it.matches(Regex("[A-Za-z0-9_-]{43}"))) }

    suspend fun verify(nonce: String, token: String): VerifiedProfile {
        val result = post("/google/verify", JSONObject().put("nonce", nonce).put("idToken", token))
        return VerifiedProfile(result.getString("subject"), result.getString("email"), result.optString("name"))
            .also { require(it.subject.isNotBlank() && it.email.isNotBlank()) }
    }
}

@Composable
internal fun GoogleLoginPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { CredentialManager.create(context) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val profile = GoogleLoginState.profile

    Text("Optional Google sign-in", style = MaterialTheme.typography.titleMedium)
    if (profile != null) {
        Text(if (profile.name.isBlank()) profile.email else profile.name)
        if (profile.name.isNotBlank()) Text(profile.email, style = MaterialTheme.typography.bodySmall)
        TextButton(enabled = !busy, onClick = {
            GoogleLoginState.profile = null
            busy = true
            scope.launch {
                try { manager.clearCredentialState(ClearCredentialStateRequest()) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { status = "Signed out locally. Google credential state could not be cleared." }
                finally { busy = false }
            }
        }) { Text("Sign out") }
    } else {
        Text("Sign in to your verified profile. Listening remains available without an account.")
        Button(enabled = !busy && GoogleLoginClient.configured, onClick = {
            scope.launch {
                busy = true
                status = ""
                try {
                    val nonce = GoogleLoginClient.challenge()
                    val option = GetSignInWithGoogleOption.Builder(GoogleLoginClient.clientId).setNonce(nonce).build()
                    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                    val credential = manager.getCredential(context = context, request = request).credential
                    require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                    val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    GoogleLoginState.profile = GoogleLoginClient.verify(nonce, token)
                    status = "Google profile verified."
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { status = "Sign-in could not be verified. Check configuration or try again." }
                finally { busy = false }
            }
        }) { Text("Sign in with Google") }
        if (!GoogleLoginClient.configured) Text("Google login setup is required before sign-in is available.", style = MaterialTheme.typography.bodySmall)
    }
    if (busy) CircularProgressIndicator(modifier = androidx.compose.ui.Modifier.size(24.dp))
    if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
    Text("Drive access is a separate permission. This profile stays only until the app process closes.", style = MaterialTheme.typography.bodySmall)
}
