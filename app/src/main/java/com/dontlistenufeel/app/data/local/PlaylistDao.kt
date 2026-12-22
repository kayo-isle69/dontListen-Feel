package com.dontlistenufeel.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.description, p.artworkUrl, p.sourceTag,
               COUNT(pt.trackId) AS trackCount, p.updatedAt, p.lastPlayedAt
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY COALESCE(p.lastPlayedAt, p.updatedAt) DESC
        """
    )
    fun observePlaylistSummaries(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists ORDER BY COALESCE(lastPlayedAt, updatedAt) DESC")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    suspend fun getAllPlaylistTrackRefs(): List<PlaylistTrackCrossRef>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    fun observeTracksForPlaylist(playlistId: String): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    suspend fun getTracksForPlaylistSnapshot(playlistId: String): List<TrackEntity>

    @Query(
        """
        SELECT t.artist FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE t.artist IS NOT NULL AND t.artist != '' AND t.artist != 'Unknown Artist'
        GROUP BY LOWER(t.artist)
        ORDER BY COUNT(*) DESC
        LIMIT :limit
        """
    )
    suspend fun getTopArtistsAcrossPlaylists(limit: Int = 5): List<String>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: String): Int

    @Query("UPDATE playlists SET lastPlayedAt = :playedAt, updatedAt = :playedAt WHERE id = :playlistId")
    suspend fun markPlaylistPlayed(playlistId: String, playedAt: Long)

    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Upsert
    suspend fun upsertPlaylistTrack(ref: PlaylistTrackCrossRef)

    @Upsert
    suspend fun upsertPlaylistTracks(refs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)
}
