package com.dontlistenufeel.app.data.repository

import com.dontlistenufeel.app.data.local.LyricsDao
import com.dontlistenufeel.app.data.local.LyricsEntity
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.remote.LrcParser
import com.dontlistenufeel.app.data.remote.LrclibClient
import com.dontlistenufeel.app.data.remote.LyricLine
import kotlinx.coroutines.CancellationException

data class TrackLyrics(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val isInstrumental: Boolean = false,
    val fromCache: Boolean = false,
) {
    val hasLyrics: Boolean get() = syncedLines.isNotEmpty() || !plainLyrics.isNullOrBlank() || isInstrumental
}

class LyricsRepository(
    private val lyricsDao: LyricsDao,
    private val lrclibClient: LrclibClient,
) {
    suspend fun getLyrics(track: TrackEntity): Result<TrackLyrics?> {
        // 1. Offline-first check in Room cache
        lyricsDao.getByTrackId(track.id)?.let { cached ->
            return Result.success(cached.toDomain(fromCache = true))
        }

        // 2. Fetch from LRCLIB & cache locally
        return try {
            val response = lrclibClient.fetchLyrics(
                title = track.title,
                artist = track.artist,
                durationMs = track.durationMs,
            ) ?: return Result.success(null)

            val entity = LyricsEntity(
                trackId = track.id,
                syncedLrc = response.syncedLyrics,
                plainLyrics = response.plainLyrics,
                instrumental = response.instrumental,
            )
            lyricsDao.upsert(entity)
            Result.success(entity.toDomain(fromCache = false))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    private fun LyricsEntity.toDomain(fromCache: Boolean): TrackLyrics = TrackLyrics(
        syncedLines = syncedLrc?.let(LrcParser::parse).orEmpty(),
        plainLyrics = plainLyrics,
        isInstrumental = instrumental,
        fromCache = fromCache,
    )
}
