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
    var existingRestoreIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var restoreSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var versions by remember { mutableStateOf<List<DrivePlaylistClient.BackupVersion>>(emptyList()) }
    var status by remember { mutableStateOf("Authorize Google Drive separately to back up playlist metadata.") }
    var busy by remember { mutableStateOf(false) }
    var uploadCandidates by remember { mutableStateOf<List<BackupPlaylist>?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var excludedTracks by remember { mutableStateOf(0) }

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
        Text("Google account", style = MaterialTheme.typography.headlineMedium)
        GoogleLoginPanel()
        HorizontalDivider()
        Text("Private playlist backup", style = MaterialTheme.typography.titleLarge)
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
            Button(enabled = !busy, onClick = {
                scope.launch {
                    busy = true
                    try {
                        val result = withContext(Dispatchers.IO) {
                            var excluded = 0
                            val lists = db.editablePlaylistsByCreateDateAsc().first()
                            val backups = lists.filter { it.playlist.browseId == null && PlaylistSnapshotPolicy.supportedPlaylist(it.id) }.map { playlist ->
                                val tracks = db.playlistSongs(playlist.id).first().mapNotNull { entry ->
                                    val item = entry.song
                                    if (!PlaylistSnapshotPolicy.supportedTrack(item.id)) {
                                        excluded++
                                        null
                                    } else BackupTrack(
                                        item.id, item.title.take(1000), item.artists.map { it.name.take(500) }.filter { it.isNotBlank() }.take(30),
                                        item.song.duration.coerceIn(-1, 86400)
                                    )
                                }
                                BackupPlaylist(playlist.id, playlist.title.take(500), tracks)
                            }
                            backups to excluded
                        }
                        excludedTracks = result.second
                        selectedIds = emptySet()
                        if (result.first.isEmpty()) status = "No supported local playlists to back up."
                        else uploadCandidates = result.first
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { status = "Could not prepare playlist backup." }
                    finally { busy = false }
                }
            }) { Text("Back up playlists") }
            OutlinedButton(enabled = !busy, onClick = {
                val client = drive ?: return@OutlinedButton
                val owner = connected?.id ?: return@OutlinedButton
                scope.launch {
                    busy = true
                    preview = null
                    existingRestoreIds = emptySet(); restoreSelection = emptySet()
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
                        existingRestoreIds = emptySet(); restoreSelection = emptySet()
                        try {
                            val downloaded = client.download(owner, version)
                            val existing = withContext(Dispatchers.IO) {
                                downloaded.playlists.map { it.id }.filter { db.ariaPlaylistExists(it) }.toSet()
                            }
                            existingRestoreIds = existing
                            restoreSelection = emptySet()
                            preview = downloaded
                            status = "Choose the missing playlists to restore."
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { status = "Could not verify or read this backup." }
                        finally { busy = false }
                    }
                }) { Text(if (index == 0) "Latest · $label" else label) }
            }

            preview?.let { snapshot ->
                Text("${snapshot.playlists.size} playlists · ${snapshot.playlists.sumOf { it.tracks.size }} tracks", style = MaterialTheme.typography.titleMedium)
                val missing = remember(snapshot, existingRestoreIds) {
                    PlaylistSnapshotPolicy.missingPlaylists(snapshot, snapshot.owner, existingRestoreIds)
                }
                Text("${missing.size} missing · ${existingRestoreIds.size} already on this device")
                Text("Existing playlists are never overwritten. Select only the missing playlists you want.")
                TextButton(enabled = !busy && missing.isNotEmpty(), onClick = {
                    restoreSelection = if (restoreSelection.size == missing.size) emptySet() else missing.map { it.id }.toSet()
                }) { Text(if (missing.isNotEmpty() && restoreSelection.size == missing.size) "Clear selection" else "Select all missing") }
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    snapshot.playlists.forEach { playlist ->
                        val exists = playlist.id in existingRestoreIds
                        Row {
                            Checkbox(
                                checked = playlist.id in restoreSelection,
                                enabled = !busy && !exists,
                                onCheckedChange = { checked ->
                                    restoreSelection = if (checked) restoreSelection + playlist.id else restoreSelection - playlist.id
                                }
                            )
                            Column(Modifier.weight(1f).padding(top = 12.dp)) {
                                Text(playlist.name)
                                Text(if (exists) "Already on this device · skipped" else "${playlist.tracks.size} tracks", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Text("${restoreSelection.size} selected")
                Button(enabled = !busy && restoreSelection.isNotEmpty(), onClick = {
                    val client = drive ?: return@Button
                    val owner = connected?.id ?: return@Button
                    if (snapshot.owner != owner) return@Button
                    val selected = restoreSelection
                    scope.launch {
                        busy = true
                        try {
                            // Revalidate the authorized account just before touching the local library.
                            require(client.account().id == snapshot.owner) { "Google account changed" }
                            val inserted = withContext(Dispatchers.IO) {
                                val currentIds = snapshot.playlists.map { it.id }.filter { db.ariaPlaylistExists(it) }.toSet()
                                val plan = PlaylistSnapshotPolicy.selectedRestore(snapshot, owner, selected, currentIds)
                                db.restoreAriaPlaylistSnapshot(plan)
                            }
                            preview = null
                            existingRestoreIds = emptySet(); restoreSelection = emptySet()
                            status = "Restored $inserted new playlist(s). Existing playlists were retained."
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { status = "Restore failed. No completed restore was reported." }
                        finally { busy = false }
                    }
                }) { Text("Restore selected playlists") }
            }
            TextButton(enabled = !busy, onClick = {
                drive = null; account = null; preview = null; versions = emptyList()
                restoreSelection = emptySet(); existingRestoreIds = emptySet()
                uploadCandidates = null; selectedIds = emptySet()
                status = "Disconnected from this screen. Manage granted permissions in your Google account."
            }) { Text("Disconnect session") }
        }
        if (busy) CircularProgressIndicator()
        Spacer(Modifier.height(120.dp))
    }

    uploadCandidates?.let { candidates ->
        AlertDialog(
            onDismissRequest = { uploadCandidates = null; selectedIds = emptySet() },
            title = { Text("Choose playlists to back up") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("The device library is shared locally. Select only playlists you want to upload to ${account?.label.orEmpty()}.")
                    Text("This creates a new snapshot. Older backups are retained.")
                    if (excludedTracks > 0) Text("$excludedTracks unsupported track entries across eligible playlists will not be included.")
                    TextButton(onClick = {
                        selectedIds = if (selectedIds.size == candidates.size) emptySet() else candidates.map { it.id }.toSet()
                    }) { Text(if (selectedIds.size == candidates.size) "Clear selection" else "Select all") }
                    candidates.forEach { playlist ->
                        Row {
                            Checkbox(checked = playlist.id in selectedIds, onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + playlist.id else selectedIds - playlist.id
                            })
                            Column(Modifier.weight(1f).padding(top = 12.dp)) {
                                Text(playlist.name)
                                Text("${playlist.tracks.size} supported tracks", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text("${selectedIds.size} of ${candidates.size} selected")
                }
            },
            confirmButton = { TextButton(enabled = selectedIds.isNotEmpty() && !busy, onClick = {
                val client = drive ?: return@TextButton
                val owner = account?.id ?: return@TextButton
                val backups = candidates.filter { it.id in selectedIds }
                if (backups.isEmpty()) return@TextButton
                uploadCandidates = null
                selectedIds = emptySet()
                scope.launch {
                    busy = true
                    try {
                        client.upload(PlaylistSnapshot(owner = owner, createdAt = System.currentTimeMillis(), playlists = backups))
                        preview = null; versions = emptyList()
                        status = "Backed up ${backups.size} playlists to Google Drive. Older snapshots are retained."
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { status = "Backup failed. Check your connection, Google permission or backup size." }
                    finally { busy = false }
                }
            }) { Text("Back up selected") } },
            dismissButton = { TextButton(onClick = { uploadCandidates = null; selectedIds = emptySet() }) { Text("Cancel") } }
        )
    }
}
