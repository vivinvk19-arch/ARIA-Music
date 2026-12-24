package com.devxrohan.smusic.aria

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.devxrohan.smusic.constants.MusicProviderKey
import com.devxrohan.smusic.utils.dataStore
import com.devxrohan.smusic.utils.getSuspend
import com.devxrohan.smusic.jiosaavn.JioSaavnApi
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.devxrohan.smusic.LocalPlayerConnection
import com.devxrohan.smusic.LocalDatabase
import com.devxrohan.smusic.db.entities.PlaylistEntity
import com.devxrohan.smusic.db.entities.PlaylistSongMap
import com.devxrohan.smusic.models.toMediaMetadata
import com.devxrohan.smusic.extensions.toMediaItem
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.playback.queues.ListQueue
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

@Composable
fun AriaAssistantScreen(nav: NavController) {
    val connection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    var preview by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var playlistTitle by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ask for music or control playback.") }
    var busy by remember { mutableStateOf(false) }
    var tamil by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val endpointPrefs = remember(context) { context.getSharedPreferences("aria_ai_settings", android.content.Context.MODE_PRIVATE) }
    val session by ariaAiSessionStore.sessions.collectAsState()
    var endpoint by remember { mutableStateOf(session?.endpoint ?: endpointPrefs.getString("endpoint", "").orEmpty()) }
    var accessToken by remember { mutableStateOf("") }
    val verified = session != null
    fun disconnect() {
        ariaAiSessionStore.clear()
        accessToken = ""
    }
    var showConfig by remember { mutableStateOf(false) }
    suspend fun catalogSearch(query: String): List<SongItem> {
        val provider = context.dataStore.getSuspend(MusicProviderKey, "YT")
        return if (provider == "JIOSAAVN") JioSaavnApi.searchSongs(query).getOrThrow()
        else YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrThrow().items.filterIsInstance<SongItem>()
    }
    fun submit(value: String) {
        if (busy || value.isBlank()) return
        val command = AriaCommandParser.parse(value)
        preview = emptyList()
        scope.launch {
            busy = true
            try {
                if (connection == null) { status = "Player unavailable. Try again."; return@launch }
                when (command) {
                    AriaCommand.Pause -> { connection.pause(); status = "Paused" }
                    AriaCommand.Resume -> { connection.play(); status = "Playing" }
                    AriaCommand.Next -> { connection.seekToNext(); status = "Skipped" }
                    AriaCommand.Previous -> { connection.seekToPrevious(); status = "Previous track" }
                    AriaCommand.CancelSleep -> { connection.service.sleepTimer.clear(); status = "Timer cancelled" }
                    is AriaCommand.Sleep -> { connection.service.sleepTimer.start(command.minutes); status = "Sleep timer: ${command.minutes} minutes" }
                    else -> {
                        val query = when (command) {
                            is AriaCommand.Search -> command.query
                            is AriaCommand.Mood -> command.description
                            is AriaCommand.Playlist -> command.description.replace(Regex("(?i)^create\\s+(?:a\\s+)?|\\bplaylist\\b"), "").trim()
                            is AriaCommand.Ask -> command.prompt
                            else -> value
                        }
                        var aiUnavailable = false
                        var aiError: String? = null
                        val active = ariaAiSessionStore.current()
                        val ai = if (active != null) {
                            try { AriaAiClient.ask(active.endpoint, active.accessToken, value) }
                            catch (e: CancellationException) { throw e }
                            catch (e: AriaAiHttpException) {
                                aiUnavailable = true
                                aiError = when (e.statusCode) {
                                    429 -> "AI quota or rate limit reached."
                                    401, 403 -> {
                                        ariaAiSessionStore.clearIfCurrent(active)
                                        accessToken = ""
                                        "AI authorization expired. Reconnect in Gemini settings."
                                    }
                                    else -> "AI unavailable."
                                }
                                null
                            }
                            catch (_: Exception) { aiUnavailable = true; null }
                        } else null
                        if (ai != null) {
                            val matches = mutableListOf<SongItem>()
                            for (phrase in ai.queries) {
                                try { catalogSearch(phrase).firstOrNull()?.let { matches.add(it) } }
                                catch (e: CancellationException) { throw e }
                                catch (_: Exception) { /* A single unavailable result is not a fake track. */ }
                            }
                            preview = matches.distinctBy { it.id }
                            playlistTitle = "ARIA AI Mix"
                            if (preview.isNotEmpty()) {
                                status = ai.reply.ifBlank { "Review the matching tracks." }
                                return@launch
                            }
                            if (command is AriaCommand.Ask && ai.queries.isEmpty()) {
                                status = ai.reply.ifBlank { "No music suggestions returned." }
                                return@launch
                            }
                            aiUnavailable = true
                        }
                        val fallback = if (aiUnavailable) (aiError ?: "AI unavailable or no verified matches.") + " Using regular music search. " else ""
                        if (command is AriaCommand.Playlist || command is AriaCommand.Mood) {
                            preview = catalogSearch(query).distinctBy { it.id }.take(20)
                            playlistTitle = query.ifBlank { "ARIA Mix" }
                            status = fallback + if (preview.isEmpty()) "No matching songs found." else "Review your suggested mix below."
                        } else if (command is AriaCommand.Search && command.autoplay) {
                            val songs = catalogSearch(query)
                            if (songs.isEmpty()) status = fallback + "No matching songs found."
                            else { connection.playQueue(ListQueue(query, songs.map { it.toMediaItem() })); status = fallback + "Playing results for $query" }
                        } else {
                            nav.navigate("search/" + android.net.Uri.encode(query))
                        }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = "Could not complete request. Check your connection and try again." }
            finally { busy = false }
        }
    }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { input = it; submit(it) }
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { nav.popBackStack() }) { Text("Back") }
        Text("ARIA Intelligence", style = MaterialTheme.typography.headlineMedium)
        Text(if (verified) "Private AI backend connected" else "Local command assistant")
        TextButton(onClick = { showConfig = !showConfig }) { Text("Gemini connection") }
        if (showConfig) {
            OutlinedTextField(endpoint, { newValue ->
                if (newValue != endpoint) {
                    disconnect() // Never carry an access token to a different endpoint.
                    endpoint = newValue
                }
            }, label = { Text("HTTPS backend URL") }, enabled = !busy, singleLine = true)
            OutlinedTextField(accessToken, { newValue ->
                if (session != null) disconnect()
                accessToken = newValue
            }, label = { Text("Private backend access token") },
                placeholder = { if (verified) Text("Connected token hidden") },
                enabled = !busy, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            Text("Only the HTTPS address is saved. A verified access token stays in memory when you leave this screen, and is cleared on disconnect or when the app process ends.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = {
                    val normalized = AriaEndpointPolicy.normalize(endpoint)
                    val token = if (accessToken.isBlank() && session?.endpoint == normalized) session?.accessToken.orEmpty() else accessToken
                    if (normalized == null || !AriaEndpointPolicy.validAccessToken(token)) {
                        status = "Enter a valid HTTPS backend URL and private access token."
                        return@Button
                    }
                    busy = true
                    scope.launch {
                        ariaAiSessionStore.clear()
                        try {
                            if (AriaAiClient.check(normalized, token)) {
                                endpoint = normalized
                                endpointPrefs.edit().putString("endpoint", normalized).apply()
                                ariaAiSessionStore.connect(normalized, token)
                                accessToken = ""
                                status = "Backend authorization verified. Gemini model availability is checked on your first request."
                            } else status = "Backend authorization failed."
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { status = "Connection failed. Check the backend URL, token and server deployment." }
                        finally { busy = false }
                    }
                }) { Text("Test connection") }
                TextButton(enabled = !busy, onClick = {
                    disconnect()
                    status = "AI disconnected. Basic music commands still work."
                }) { Text("Disconnect") }
            }
        }
        OutlinedTextField(input, { input = it }, label = { Text("Ask ARIA") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { submit(input) }, enabled = !busy && input.isNotBlank()) { Text("Go") }
        Row { TextButton(onClick = { tamil = !tamil }) { Text(if (tamil) "Tamil" else "English") }; TextButton(enabled = !busy, onClick = {
            try { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (tamil) "ta-IN" else "en-IN")) }
            catch (e: Exception) { status = "Speech recognition unavailable on this device." }
        }) { Text("Speak") } }
        Text(status)
        if (preview.isNotEmpty()) {
            Text("Suggested mix", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(playlistTitle, { playlistTitle = it }, label = { Text("Playlist name") })
            preview.forEach { Text(it.title) }
            Button(enabled = playlistTitle.isNotBlank(), onClick = {
                val songs = preview
                val playlist = PlaylistEntity(name = playlistTitle.trim(), bookmarkedAt = java.time.LocalDateTime.now())
                database.transaction {
                    insert(playlist)
                    songs.forEachIndexed { index, song ->
                        insert(song.toMediaMetadata())
                        insert(PlaylistSongMap(playlistId = playlist.id, songId = song.id, position = index))
                    }
                }
                preview = emptyList()
                status = "Playlist save requested. Check your library."
            }) { Text("Save playlist") }
            OutlinedButton(onClick = { connection?.playQueue(ListQueue(playlistTitle, preview.map { it.toMediaItem() })) }) { Text("Play mix") }
        }
        TextButton(onClick = { nav.navigate("aria_wrapped") }) { Text("ARIA Wrapped & statistics") }
        Text("Explore by mood", style = MaterialTheme.typography.titleMedium)
        listOf("Romantic Tamil songs", "Relaxing instrumental music", "Workout music", "Focus music").forEach { mood ->
            OutlinedButton(enabled = !busy, onClick = { submit("recommend $mood") }) { Text(mood) }
        }
        TextButton(enabled = !busy, onClick = { submit("sleep timer 30 minutes") }) { Text("Sleep in 30 minutes") }
        TextButton(enabled = !busy, onClick = { submit("cancel sleep timer") }) { Text("Cancel sleep timer") }
        Spacer(Modifier.height(120.dp))
    }
}
