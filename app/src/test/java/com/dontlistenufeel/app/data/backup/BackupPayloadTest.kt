package com.dontlistenufeel.app.data.backup

import com.dontlistenufeel.app.data.local.ListeningHistoryEntity
import com.dontlistenufeel.app.data.local.PlaylistEntity
import com.dontlistenufeel.app.data.local.PlaylistTrackCrossRef
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupPayloadTest {
    @Test
    fun `AppBackupPayload round-trips cleanly through JSON serialization`() {
        val original = AppBackupPayload(
            exportedAt = 1_700_000_000_000L,
            preferences = BackupPreferencesSnapshot(
                themeMode = "DARK",
                amoledBlack = true,
                tempCacheCapMb = 1024,
                clearTempOnExit = false,
                includeLocalInOfflineShuffle = true,
                excludeShortLocalClips = true,
                excludedLocalFolders = listOf("Podcasts"),
            ),
            tracks = listOf(
                TrackEntity(
                    id = "yt_abc",
                    title = "Midnight City",
                    artist = "M83",
                    durationMs = 243_000L,
                    source = TrackSource.YOUTUBE_MUSIC,
                    streamId = "abc",
                )
            ),
            playlists = listOf(
                PlaylistEntity(id = "pl_1", name = "Night Drive", sourceTag = "Spotify URL", createdAt = 100L, updatedAt = 200L)
            ),
            playlistTracks = listOf(
                PlaylistTrackCrossRef(playlistId = "pl_1", trackId = "yt_abc", position = 0, addedAt = 150L)
            ),
            listeningHistory = listOf(
                ListeningHistoryEntity(id = 1L, trackId = "yt_abc", playedAt = 300L, playedDurationMs = 240_000L)
            ),
        )

        val encoded = BackupManager.serialize(original)
        val decoded = BackupManager.deserialize(encoded)
        assertEquals(original, decoded)
    }
}
