package com.dontlistenufeel.app.player

import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OfflineFlowSelectorTest {
    private val onlineOnly = TrackEntity("online", "Online", "A", source = TrackSource.YOUTUBE_MUSIC)
    private val tempTrack = TrackEntity(
        "temp", "Temp Song", "B", source = TrackSource.YOUTUBE_MUSIC,
        isTempCached = true, tempCachePath = "/cache/temp.m4a",
    )
    private val downloadedTrack = TrackEntity(
        "dl", "Saved Song", "C", source = TrackSource.YOUTUBE_MUSIC,
        isDownloaded = true, downloadedUri = "content://media/1",
    )
    private val localTrack = TrackEntity(
        "local", "Phone Song", "D", source = TrackSource.LOCAL_DEVICE,
        localUri = "content://media/2",
    )

    @Test
    fun `prioritizes temp cached tracks and respects includeLocalDevice flag`() {
        val all = listOf(onlineOnly, tempTrack, downloadedTrack, localTrack)

        val withoutLocal = OfflineFlowSelector.buildOfflineQueue(
            allTracks = all,
            includeLocalDevice = false,
            random = Random(42),
        )
        assertEquals(listOf("temp", "dl"), withoutLocal.map { it.id })
        assertFalse(withoutLocal.any { it.id == "online" || it.id == "local" })

        val withLocal = OfflineFlowSelector.buildOfflineQueue(
            allTracks = all,
            includeLocalDevice = true,
            excludeTrackId = "dl",
            random = Random(42),
        )
        assertEquals("temp", withLocal.first().id)
        assertTrue(withLocal.any { it.id == "local" })
        assertFalse(withLocal.any { it.id == "dl" })
    }
}
