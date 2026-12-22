package com.dontlistenufeel.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val id: String,
    val kind: String, // "ARTIST" or "SONG"
    val query: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val trackId: String? = null,
    val streamId: String? = null,
    val durationMs: Long = 0L,
    val searchedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "followed_artists")
data class FollowedArtistEntity(
    @PrimaryKey val artistKey: String,
    val name: String,
    val artworkUrl: String? = null,
    val followedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "liked_tracks")
data class LikedTrackEntity(
    @PrimaryKey val trackId: String,
    val likedAt: Long = System.currentTimeMillis(),
)

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history WHERE kind = 'ARTIST' ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecentArtists(limit: Int = 10): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history WHERE kind = 'SONG' ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecentSongs(limit: Int = 20): Flow<List<SearchHistoryEntity>>

    @Upsert
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface FollowedArtistDao {
    @Query("SELECT * FROM followed_artists ORDER BY followedAt DESC")
    fun observeAll(): Flow<List<FollowedArtistEntity>>

    @Query("SELECT * FROM followed_artists ORDER BY followedAt DESC")
    suspend fun getAllSnapshot(): List<FollowedArtistEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM followed_artists WHERE artistKey = :artistKey)")
    suspend fun isFollowing(artistKey: String): Boolean

    @Upsert
    suspend fun upsert(artist: FollowedArtistEntity)

    @Upsert
    suspend fun upsertAll(artists: List<FollowedArtistEntity>)

    @Query("DELETE FROM followed_artists WHERE artistKey = :artistKey")
    suspend fun deleteByKey(artistKey: String)
}

@Dao
interface LikedTrackDao {
    @Query("SELECT trackId FROM liked_tracks ORDER BY likedAt DESC")
    fun observeLikedTrackIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM liked_tracks WHERE trackId = :trackId)")
    suspend fun isLiked(trackId: String): Boolean

    @Upsert
    suspend fun upsert(entry: LikedTrackEntity)

    @Query("DELETE FROM liked_tracks WHERE trackId = :trackId")
    suspend fun delete(trackId: String)
}
