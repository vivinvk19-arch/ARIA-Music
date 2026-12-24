package com.devxrohan.smusic.aria.cloud

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupTrack(val id: String, val title: String, val artists: List<String>, val duration: Int = -1)
@Serializable
data class BackupPlaylist(val id: String, val name: String, val tracks: List<BackupTrack>)
@Serializable
data class PlaylistSnapshot(val schema: Int = 1, val owner: String, val createdAt: Long, val playlists: List<BackupPlaylist>)

object PlaylistSnapshotPolicy {
    const val MAX_BYTES = 2 * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true }
    private val onlineId = Regex("(?:[A-Za-z0-9_-]{11}|JS:[A-Za-z0-9_-]{1,64})")
    private val playlistId = Regex("LP[A-Za-z0-9_-]{1,80}")
    fun supportedTrack(id: String) = onlineId.matches(id)
    fun supportedPlaylist(id: String) = playlistId.matches(id) && id !in setOf("LP_LIKED", "LP_DOWNLOADED")
    private fun valid(snapshot: PlaylistSnapshot, owner: String): Boolean =
        snapshot.schema == 1 && owner.isNotBlank() && owner.length <= 256 && snapshot.owner == owner &&
        snapshot.playlists.size <= 500 &&
        snapshot.playlists.map { it.id }.distinct().size == snapshot.playlists.size &&
        snapshot.playlists.all { p ->
            supportedPlaylist(p.id) && p.name.isNotBlank() && p.name.length <= 500 &&
            p.tracks.size <= 5000 && p.tracks.all { t ->
                supportedTrack(t.id) && t.title.isNotBlank() && t.title.length <= 1000 &&
                t.artists.size <= 30 && t.artists.all { it.isNotBlank() && it.length <= 500 } &&
                t.duration in -1..86400
            }
        }
    /** Builds a non-destructive restore plan from an already validated, account-scoped snapshot. */
    fun missingPlaylists(snapshot: PlaylistSnapshot, owner: String, existingIds: Set<String>): List<BackupPlaylist> {
        require(valid(snapshot, owner)) { "Invalid or different-account backup" }
        return snapshot.playlists.filterNot { it.id in existingIds }
    }

    fun selectedRestore(snapshot: PlaylistSnapshot, owner: String, selectedIds: Set<String>, existingIds: Set<String>): PlaylistSnapshot {
        require(valid(snapshot, owner)) { "Invalid or different-account backup" }
        require(selectedIds.all { id -> snapshot.playlists.any { it.id == id } }) { "Unknown playlist selection" }
        return snapshot.copy(playlists = missingPlaylists(snapshot, owner, existingIds).filter { it.id in selectedIds })
    }

    fun encode(snapshot: PlaylistSnapshot): ByteArray {
        require(valid(snapshot, snapshot.owner)) { "Unsupported playlist metadata" }
        return json.encodeToString(PlaylistSnapshot.serializer(), snapshot).toByteArray(Charsets.UTF_8)
            .also { require(it.size <= MAX_BYTES) { "Backup exceeds size limit" } }
    }
    fun decode(bytes: ByteArray, owner: String): PlaylistSnapshot {
        require(bytes.size <= MAX_BYTES) { "Backup exceeds size limit" }
        return json.decodeFromString(PlaylistSnapshot.serializer(), bytes.toString(Charsets.UTF_8))
            .also { require(valid(it, owner)) { "Invalid or different-account backup" } }
    }
}
