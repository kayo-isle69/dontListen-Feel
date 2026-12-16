package com.dontlistenufeel.app.player

import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import kotlin.random.Random

object OfflineFlowSelector {
    /**
     * Builds an offline shuffle playlist prioritizing temp-cached & downloaded songs,
     * optionally mixing in local phone audio, and keeping [excludeTrackId] out of the front.
     */
    fun buildOfflineQueue(
        allTracks: List<TrackEntity>,
        includeLocalDevice: Boolean,
        excludeTrackId: String? = null,
        random: Random = Random.Default,
    ): List<TrackEntity> {
        val eligible = allTracks.filter { track ->
            if (track.id == excludeTrackId) return@filter false
            when {
                track.isDownloaded && !track.downloadedUri.isNullOrBlank() -> true
                track.isTempCached && !track.tempCachePath.isNullOrBlank() -> true
                track.source == TrackSource.LOCAL_DEVICE -> includeLocalDevice
                else -> false
            }
        }

        // Keep recently heard temp-cached tracks weighted near the top while still shuffling
        val recentTemp = eligible.filter { it.isTempCached && !it.isDownloaded }.shuffled(random)
        val rest = eligible.filterNot { it.isTempCached && !it.isDownloaded }.shuffled(random)
        return recentTemp + rest
    }
}
