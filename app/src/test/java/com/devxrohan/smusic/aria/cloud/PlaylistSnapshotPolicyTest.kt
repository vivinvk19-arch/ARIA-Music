package com.devxrohan.smusic.aria.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistSnapshotPolicyTest {
    private val snapshot = PlaylistSnapshot(owner = "account-A", createdAt = 1,
        playlists = listOf(BackupPlaylist("LPabcdefgh", "Favourites", listOf(BackupTrack("abc1234_def", "Song", listOf("Artist"))))))
    @Test fun roundTrip() = assertEquals(snapshot, PlaylistSnapshotPolicy.decode(PlaylistSnapshotPolicy.encode(snapshot), "account-A"))
    @Test(expected = IllegalArgumentException::class)
    fun crossAccountRejected() { PlaylistSnapshotPolicy.decode(PlaylistSnapshotPolicy.encode(snapshot), "account-B") }
    @Test(expected = IllegalArgumentException::class)
    fun duplicatePlaylistsRejected() { PlaylistSnapshotPolicy.encode(snapshot.copy(playlists = snapshot.playlists + snapshot.playlists)) }
    @Test(expected = IllegalArgumentException::class)
    fun hugePayloadRejected() { PlaylistSnapshotPolicy.decode(ByteArray(PlaylistSnapshotPolicy.MAX_BYTES + 1), "account-A") }
    @Test fun selectedRestorePreservesExistingAndUnselectedPlaylists() {
        val second = BackupPlaylist("LPsecond", "Second", emptyList())
        val third = BackupPlaylist("LPthird", "Third", emptyList())
        val combined = snapshot.copy(playlists = snapshot.playlists + second + third)
        val existing = setOf(snapshot.playlists.first().id)
        assertEquals(listOf(second, third), PlaylistSnapshotPolicy.missingPlaylists(combined, "account-A", existing))
        val restored = PlaylistSnapshotPolicy.selectedRestore(combined, "account-A", existing + second.id, existing)
        assertEquals(listOf(second), restored.playlists)
        assertEquals(combined.owner, restored.owner)
        assertEquals(emptyList<BackupPlaylist>(), PlaylistSnapshotPolicy.selectedRestore(combined, "account-A", emptySet(), existing).playlists)
    }
    @Test(expected = IllegalArgumentException::class)
    fun selectedRestoreRejectsWrongAccount() {
        PlaylistSnapshotPolicy.selectedRestore(snapshot, "account-B", setOf("LPabcdefgh"), emptySet())
    }
    @Test(expected = IllegalArgumentException::class)
    fun selectedRestoreRejectsUnknownIds() {
        PlaylistSnapshotPolicy.selectedRestore(snapshot, "account-A", setOf("LPunknown"), emptySet())
    }
    @Test fun supportedIds() {
        assertTrue(PlaylistSnapshotPolicy.supportedTrack("abc1234_def"))
        assertTrue(PlaylistSnapshotPolicy.supportedTrack("JS:ABC12"))
        assertFalse(PlaylistSnapshotPolicy.supportedTrack("file:///storage/emulated/0/music.mp3"))
        assertFalse(PlaylistSnapshotPolicy.supportedPlaylist("LP_LIKED"))
        assertFalse(PlaylistSnapshotPolicy.supportedPlaylist("LP_DOWNLOADED"))
    }
}
