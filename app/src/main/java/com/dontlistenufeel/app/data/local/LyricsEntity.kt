package com.dontlistenufeel.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

@Entity(tableName = "lyrics_cache")
data class LyricsEntity(
    @PrimaryKey val trackId: String,
    val syncedLrc: String? = null,
    val plainLyrics: String? = null,
    val instrumental: Boolean = false,
    val fetchedAt: Long = System.currentTimeMillis(),
)

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics_cache WHERE trackId = :trackId LIMIT 1")
    suspend fun getByTrackId(trackId: String): LyricsEntity?

    @Upsert
    suspend fun upsert(lyrics: LyricsEntity)
}
