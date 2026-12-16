package com.dontlistenufeel.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(entry: ListeningHistoryEntity)

    @Query("SELECT * FROM listening_history ORDER BY playedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<ListeningHistoryEntity>>

    @Query("SELECT * FROM listening_history ORDER BY playedAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 500): List<ListeningHistoryEntity>

    @Query("DELETE FROM listening_history")
    suspend fun clearAll()
}
