package com.dontlistenufeel.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY COALESCE(lastPlayedAt, addedAt) DESC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isDownloaded = 1 ORDER BY addedAt DESC")
    fun observeDownloaded(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE source = :source ORDER BY title COLLATE NOCASE ASC")
    fun observeBySource(source: TrackSource): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isTempCached = 1 ORDER BY COALESCE(lastPlayedAt, addedAt) DESC")
    fun observeTempCached(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE lastPlayedAt IS NOT NULL ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT * FROM tracks
        WHERE title LIKE '%' || :query || '%' ESCAPE '\'
           OR artist LIKE '%' || :query || '%' ESCAPE '\'
           OR COALESCE(album, '') LIKE '%' || :query || '%' ESCAPE '\'
        ORDER BY COALESCE(lastPlayedAt, addedAt) DESC
        LIMIT :limit
        """
    )
    suspend fun searchLocal(query: String, limit: Int = 50): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TrackEntity?

    @Query("SELECT * FROM tracks")
    suspend fun getAllSnapshot(): List<TrackEntity>

    @Query("UPDATE tracks SET lastPlayedAt = :playedAt WHERE id = :id")
    suspend fun markPlayed(id: String, playedAt: Long)

    @Query(
        """
        UPDATE tracks
        SET isTempCached = 1, tempCachePath = :path, tempCacheBytes = :bytes
        WHERE id = :id
        """
    )
    suspend fun markTempCached(id: String, path: String, bytes: Long)

    @Query(
        """
        UPDATE tracks
        SET isTempCached = 0, tempCachePath = NULL, tempCacheBytes = 0
        WHERE id = :id
        """
    )
    suspend fun clearTempCacheForTrack(id: String)

    @Query("UPDATE tracks SET isTempCached = 0, tempCachePath = NULL, tempCacheBytes = 0 WHERE isTempCached = 1")
    suspend fun clearAllTempCache()

    @Query(
        """
        SELECT * FROM tracks
        WHERE isTempCached = 1
        ORDER BY COALESCE(lastPlayedAt, addedAt) ASC
        """
    )
    suspend fun getTempCachedOldestFirst(): List<TrackEntity>

    @Query("SELECT COALESCE(SUM(tempCacheBytes), 0) FROM tracks WHERE isTempCached = 1")
    fun observeTotalTempBytes(): Flow<Long>

    @Query(
        """
        UPDATE tracks
        SET isDownloaded = 1, downloadedUri = :downloadedUri,
            isTempCached = 0, tempCachePath = NULL, tempCacheBytes = 0
        WHERE id = :id
        """
    )
    suspend fun markDownloadedAndClearTemp(id: String, downloadedUri: String)

    @Query("SELECT downloadedUri FROM tracks WHERE isDownloaded = 1 AND downloadedUri IS NOT NULL")
    suspend fun getAllDownloadedUris(): List<String>

    @Query("SELECT id FROM tracks WHERE source = :source")
    suspend fun getTrackIdsBySource(source: TrackSource): List<String>

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Upsert
    suspend fun upsert(track: TrackEntity)

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteById(id: String)
}
