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
    @Test fun supportedIds() {
        assertTrue(PlaylistSnapshotPolicy.supportedTrack("abc1234_def"))
        assertTrue(PlaylistSnapshotPolicy.supportedTrack("JS:ABC12"))
        assertFalse(PlaylistSnapshotPolicy.supportedTrack("file:///storage/emulated/0/music.mp3"))
        assertFalse(PlaylistSnapshotPolicy.supportedPlaylist("LP_LIKED"))
        assertFalse(PlaylistSnapshotPolicy.supportedPlaylist("LP_DOWNLOADED"))
    }
}
