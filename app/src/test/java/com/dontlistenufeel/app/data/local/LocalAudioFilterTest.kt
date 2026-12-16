package com.dontlistenufeel.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAudioFilterTest {
    private fun candidate(
        uri: String = "content://media/external/audio/media/10",
        durationMs: Long = 200_000L,
        folderPath: String = "Music/Favorites/",
    ) = LocalAudioCandidate(
        contentUri = uri,
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = durationMs,
        folderPath = folderPath,
    )

    @Test
    fun `excludes app download folder, already-downloaded URIs, short clips, and voice note folders`() {
        assertFalse(
            LocalAudioFilter.shouldInclude(
                candidate = candidate(folderPath = "Music/DontListenUFeel/"),
                excludeShortClips = true,
                minDurationSec = 30,
                excludedFolders = emptySet(),
                existingDownloadedUris = emptySet(),
            )
        )
        assertFalse(
            LocalAudioFilter.shouldInclude(
                candidate = candidate(uri = "content://media/42"),
                excludeShortClips = true,
                minDurationSec = 30,
                excludedFolders = emptySet(),
                existingDownloadedUris = setOf("content://media/42"),
            )
        )
        assertFalse(
            LocalAudioFilter.shouldInclude(
                candidate = candidate(durationMs = 12_000L),
                excludeShortClips = true,
                minDurationSec = 30,
                excludedFolders = emptySet(),
                existingDownloadedUris = emptySet(),
            )
        )
        assertFalse(
            LocalAudioFilter.shouldInclude(
                candidate = candidate(folderPath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/"),
                excludeShortClips = false,
                minDurationSec = 30,
                excludedFolders = emptySet(),
                existingDownloadedUris = emptySet(),
            )
        )
    }

    @Test
    fun `includes normal music folders and respects user excluded folders`() {
        assertTrue(
            LocalAudioFilter.shouldInclude(
                candidate = candidate(folderPath = "Music/Gym/"),
                excludeShortClips = true,
                minDurationSec = 30,
                excludedFolders = setOf("Podcasts"),
                existingDownloadedUris = emptySet(),
            )
        )
        assertFalse(
            LocalAudioFilter.shouldInclude(
                candidate = candidate(folderPath = "Music/Podcasts/"),
                excludeShortClips = true,
                minDurationSec = 30,
                excludedFolders = setOf("Podcasts"),
                existingDownloadedUris = emptySet(),
            )
        )
        assertEquals("Gym", LocalAudioFilter.extractFolderDisplayName("Music/Gym/"))
    }
}
