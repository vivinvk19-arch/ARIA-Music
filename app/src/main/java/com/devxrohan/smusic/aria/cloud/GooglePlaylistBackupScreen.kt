package com.devxrohan.smusic.aria.cloud

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.devxrohan.smusic.LocalDatabase
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GooglePlaylistBackupScreen(nav: NavController) {
    val context = LocalContext.current
    val db = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val authorization = remember(context) { Identity.getAuthorizationClient(context) }
    var drive by remember { mutableStateOf<DrivePlaylistClient?>(null) }
    var account by remember { mutableStateOf<DrivePlaylistClient.Account?>(null) }
    var preview by remember { mutableStateOf<PlaylistSnapshot?>(null) }
    var versions by remember { mutableStateOf<List<DrivePlaylistClient.BackupVersion>>(emptyList()) }
    var status by remember { mutableStateOf("Connect your Google account to back up playlist metadata.") }
    var busy by remember { mutableStateOf(false) }
    var confirmUpload by remember { mutableStateOf(false) }

    fun accept(result: AuthorizationResult) {
        val token = result.accessToken
        if (token.isNullOrBlank() || result.grantedScopes.none { it.toString() == DrivePlaylistClient.SCOPE }) {
            status = "Google Drive permission was not granted."
            busy = false
            return
        }
        scope.launch {
            try {
                val client = DrivePlaylistClient(token)
                account = client.account()
                drive = client
                status = "Connected. Backups are manual and contain metadata only."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "Could not verify the Google Drive account." }
            finally { busy = false }
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            busy = false
            status = "Google authorization cancelled."
        } else {
            try { accept(authorization.getAuthorizationResultFromIntent(result.data)) }
            catch (_: Exception) { busy = false; status = "Google authorization failed. Check the OAuth configuration." }
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { nav.popBackStack() }) { Text("Back") }
        Text("Google playlist backup", style = MaterialTheme.typography.headlineMedium)
        Text(status)
        if (drive == null) {
            Button(enabled = !busy, onClick = {
                busy = true
                val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DrivePlaylistClient.SCOPE))).build()
                authorization.authorize(request)
                    .addOnSuccessListener { result ->
                        val pending = result.pendingIntent
                        if (result.hasResolution() && pending != null) {
                            try { consent.launch(IntentSenderRequest.Builder(pending.intentSender).build()) }
                            catch (_: Exception) { busy = false; status = "Could not open Google authorization." }
                        } else accept(result)
                    }
                    .addOnFailureListener { busy = false; status = "Google authorization unavailable. Check your OAuth configuration." }
            }) { Text("Connect Google Drive") }
        } else {
            val connected = account
            Text("Account: ${connected?.label.orEmpty()}")
            Text("Only supported online track metadata is saved. No audio, passwords or device file paths.")
            Button(enabled = !busy, onClick = { confirmUpload = true }) { Text("Back up playlists") }
            OutlinedButton(enabled = !busy, onClick = {
                val client = drive ?: return@OutlinedButton
                val owner = connected?.id ?: return@OutlinedButton
                scope.launch {
                    busy = true
                    preview = null
                    try {
                        versions = emptyList()
                        versions = client.versions(owner)
                        status = if (versions.isEmpty()) "No backup found for this Google account." else "Choose a backup to preview. Up to 20 recent snapshots are listed."
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { status = "Could not read backup. Reconnect Google Drive and retry." }
                    finally { busy = false }
                }
            }) { Text("Browse backups") }

            versions.forEachIndexed { index, version ->
                val label = version.createdTime.takeIf { it.isNotBlank() } ?: "Backup ${index + 1}"
                OutlinedButton(enabled = !busy, onClick = {
                    val client = drive ?: return@OutlinedButton
                    val owner = connected?.id ?: return@OutlinedButton
                    scope.launch {
                        busy = true
                        preview = null
                        try {
                            preview = client.download(owner, version)
                            status = "Review this backup before restoring."
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { status = "Could not verify or read this backup." }
                        finally { busy = false }
                    }
                }) { Text(if (index == 0) "Latest · $label" else label) }
            }

            preview?.let { snapshot ->
                Text("${snapshot.playlists.size} playlists · ${snapshot.playlists.sumOf { it.tracks.size }} tracks", style = MaterialTheme.typography.titleMedium)
                snapshot.playlists.take(30).forEach { Text("${it.name} (${it.tracks.size})") }
                if (snapshot.playlists.size > 30) Text("And ${snapshot.playlists.size - 30} more")
                Text("Existing playlist IDs are skipped. Nothing in your library is deleted or overwritten.")
                Button(enabled = !busy, onClick = {
                    val client = drive ?: return@Button
                    if (snapshot.owner != connected?.id) return@Button
                    scope.launch {
                        busy = true
                        try {
                            // Revalidate the authorized account just before touching the local library.
                            require(client.account().id == snapshot.owner) { "Google account changed" }
                            val inserted = withContext(Dispatchers.IO) { db.restoreAriaPlaylistSnapshot(snapshot) }
                            preview = null
                            status = "Restored $inserted new playlist(s). Existing playlists were retained."
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { status = "Restore failed. No completed restore was reported." }
                        finally { busy = false }
                    }
                }) { Text("Restore missing playlists") }
            }
            TextButton(enabled = !busy, onClick = {
                drive = null; account = null; preview = null; versions = emptyList()
                status = "Disconnected from this screen. Manage granted permissions in your Google account."
            }) { Text("Disconnect session") }
        }
        if (busy) CircularProgressIndicator()
        Spacer(Modifier.height(120.dp))
    }

    if (confirmUpload) {
        AlertDialog(
            onDismissRequest = { confirmUpload = false },
            title = { Text("Back up this device's playlists?") },
            text = { Text("A new metadata snapshot will be stored in the app's private Drive folder for ${account?.label.orEmpty()}. The device library is shared locally; only continue if it is your library.") },
            confirmButton = { TextButton(onClick = {
                confirmUpload = false
                val client = drive ?: return@TextButton
                val owner = account?.id ?: return@TextButton
                scope.launch {
                    busy = true
                    try {
                        val lists = db.editablePlaylistsByCreateDateAsc().first()
                        val backups = lists.filter { it.playlist.browseId == null && PlaylistSnapshotPolicy.supportedPlaylist(it.id) }.map { playlist ->
                            val tracks = db.playlistSongs(playlist.id).first().mapNotNull { entry ->
                                val item = entry.song
                                if (!PlaylistSnapshotPolicy.supportedTrack(item.id)) null else BackupTrack(
                                    item.id, item.title.take(1000), item.artists.map { it.name.take(500) }.filter { it.isNotBlank() }.take(30),
                                    item.song.duration.coerceIn(-1, 86400)
                                )
                            }
                            BackupPlaylist(playlist.id, playlist.title.take(500), tracks)
                        }
                        client.upload(PlaylistSnapshot(owner = owner, createdAt = System.currentTimeMillis(), playlists = backups))
                        preview = null; versions = emptyList()
                        status = "Backed up ${backups.size} playlists to Google Drive. Older snapshots are retained."
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { status = "Backup failed. Check your connection, Google permission or backup size." }
                    finally { busy = false }
                }
            }) { Text("Back up") } },
            dismissButton = { TextButton(onClick = { confirmUpload = false }) { Text("Cancel") } }
        )
    }
}
