package com.dontlistenufeel.app.data.repository

import com.dontlistenufeel.app.data.local.HistoryDao
import com.dontlistenufeel.app.data.local.ListeningHistoryEntity
import com.dontlistenufeel.app.data.local.PlaylistDao
import com.dontlistenufeel.app.data.local.PlaylistEntity
import com.dontlistenufeel.app.data.local.PlaylistSummary
import com.dontlistenufeel.app.data.local.PlaylistTrackCrossRef
import com.dontlistenufeel.app.data.local.TrackDao
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.remote.InnerTubeClient
import com.dontlistenufeel.app.data.remote.ResolvedAudioStream
import com.dontlistenufeel.app.data.remote.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class MusicRepository(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val historyDao: HistoryDao,
    private val innerTubeClient: InnerTubeClient,
    private val streamResolver: StreamResolver,
) {
    fun observeAllTracks(): Flow<List<TrackEntity>> = trackDao.observeAll()
    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<TrackEntity>> = trackDao.observeRecentlyPlayed(limit)
    fun observePlaylistSummaries(): Flow<List<PlaylistSummary>> = playlistDao.observePlaylistSummaries()
    fun observePlaylistTracks(playlistId: String): Flow<List<TrackEntity>> = playlistDao.observeTracksForPlaylist(playlistId)
    suspend fun getPlaylistTracksSnapshot(playlistId: String): List<TrackEntity> =
        playlistDao.getTracksForPlaylistSnapshot(playlistId)

    suspend fun searchOnline(query: String): Result<List<TrackEntity>> = runCatchingSuspend {
        innerTubeClient.searchSongs(query)
    }

    suspend fun searchLocal(query: String): List<TrackEntity> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return trackDao.searchLocal(escapeLike(trimmed))
    }

    suspend fun fetchHomeQuickPicks(): Result<List<TrackEntity>> = runCatchingSuspend {
        innerTubeClient.fetchHomeQuickPicks()
    }

    suspend fun fetchRadioUpNext(videoId: String): Result<List<TrackEntity>> = runCatchingSuspend {
        innerTubeClient.fetchRadioUpNext(videoId)
    }

    private suspend inline fun <T> runCatchingSuspend(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Result.failure(error)
    }

    suspend fun resolveStream(videoId: String, forceRefresh: Boolean = false): ResolvedAudioStream? =
        streamResolver.resolve(videoId, forceRefresh)

    suspend fun recordPlay(track: TrackEntity, playedDurationMs: Long = 0L): TrackEntity {
        val now = System.currentTimeMillis()
        val existing = trackDao.getById(track.id)
        val merged = if (existing != null) {
            existing.copy(
                title = track.title.ifBlank { existing.title },
                artist = track.artist.ifBlank { existing.artist },
                album = track.album ?: existing.album,
                durationMs = if (track.durationMs > 0L) track.durationMs else existing.durationMs,
                artworkUrl = track.artworkUrl ?: existing.artworkUrl,
                lastPlayedAt = now,
            )
        } else {
            track.copy(addedAt = now, lastPlayedAt = now)
        }
        trackDao.upsert(merged)
        historyDao.insert(
            ListeningHistoryEntity(
                trackId = merged.id,
                playedAt = now,
                playedDurationMs = playedDurationMs,
            )
        )
        return merged
    }

    suspend fun createPlaylist(name: String, description: String? = null, sourceTag: String? = null): PlaylistEntity {
        val now = System.currentTimeMillis()
        val playlist = PlaylistEntity(
            id = "pl_${UUID.randomUUID()}",
            name = name.trim().ifBlank { "Untitled Playlist" },
            description = description,
            sourceTag = sourceTag,
            createdAt = now,
            updatedAt = now,
        )
        playlistDao.upsertPlaylist(playlist)
        return playlist
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: TrackEntity) {
        val existing = trackDao.getById(track.id)
        if (existing == null) {
            trackDao.upsert(track.copy(addedAt = System.currentTimeMillis()))
        }
        val position = playlistDao.nextPosition(playlistId)
        playlistDao.upsertPlaylistTrack(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackId = track.id,
                position = position,
            )
        )
    }

    companion object {
        internal fun escapeLike(raw: String): String =
            raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
    }
}
