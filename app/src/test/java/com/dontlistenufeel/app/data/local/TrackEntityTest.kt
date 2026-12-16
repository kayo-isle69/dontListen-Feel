package com.dontlistenufeel.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackEntityTest {
    @Test
    fun `offline availability and temp promotion states behave accurately`() {
        val onlineOnly = TrackEntity(
            id = "yt_1",
            title = "Midnight City",
            artist = "M83",
            durationMs = 243_000L,
            source = TrackSource.YOUTUBE_MUSIC,
        )
        assertFalse(onlineOnly.isPlayableOffline)
        assertFalse(onlineOnly.canPromoteFromTemp)

        val tempCached = onlineOnly.copy(
            isTempCached = true,
            tempCachePath = "/cache/temp/yt_1.m4a",
        )
        assertTrue(tempCached.isPlayableOffline)
        assertTrue(tempCached.canPromoteFromTemp)

        val downloaded = tempCached.copy(
            isDownloaded = true,
            downloadedUri = "content://media/external/audio/media/42",
        )
        assertTrue(downloaded.isPlayableOffline)
        assertFalse(downloaded.canPromoteFromTemp)

        val localTrack = TrackEntity(
            id = "local_9",
            title = "Phone Recording",
            artist = "Unknown",
            source = TrackSource.LOCAL_DEVICE,
            localUri = "content://media/external/audio/media/9",
        )
        assertTrue(localTrack.isPlayableOffline)
        assertFalse(localTrack.canPromoteFromTemp)
    }

    @Test
    fun `formattedDuration handles negative, minutes, and hours`() {
        assertEquals("0:00", TrackEntity(id = "1", title = "A", artist = "B", durationMs = -500L).formattedDuration())
        assertEquals("4:03", TrackEntity(id = "2", title = "A", artist = "B", durationMs = 243_000L).formattedDuration())
        assertEquals("1:05:09", TrackEntity(id = "3", title = "A", artist = "B", durationMs = 3_909_000L).formattedDuration())
    }
}
