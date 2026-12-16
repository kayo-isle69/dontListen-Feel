package com.dontlistenufeel.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class TrackSource {
    YOUTUBE_MUSIC,
    LOCAL_DEVICE,
}

@Serializable
@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val source: TrackSource = TrackSource.YOUTUBE_MUSIC,
    val streamId: String? = null,
    val localUri: String? = null,
    val downloadedUri: String? = null,
    val tempCachePath: String? = null,
    val tempCacheBytes: Long = 0L,
    val isDownloaded: Boolean = false,
    val isTempCached: Boolean = false,
    val addedAt: Long = 0L,
    val lastPlayedAt: Long? = null,
) {
    val isPlayableOffline: Boolean
        get() = source == TrackSource.LOCAL_DEVICE ||
            (isDownloaded && !downloadedUri.isNullOrBlank()) ||
            (isTempCached && !tempCachePath.isNullOrBlank())

    val canPromoteFromTemp: Boolean
        get() = !isDownloaded && isTempCached && !tempCachePath.isNullOrBlank()

    fun formattedDuration(): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}
