package com.dontlistenufeel.app.data.backup

import com.dontlistenufeel.app.data.local.HistoryDao
import com.dontlistenufeel.app.data.local.ListeningHistoryEntity
import com.dontlistenufeel.app.data.local.PlaylistDao
import com.dontlistenufeel.app.data.local.PlaylistEntity
import com.dontlistenufeel.app.data.local.PlaylistTrackCrossRef
import com.dontlistenufeel.app.data.local.TrackDao
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.prefs.ThemeMode
import com.dontlistenufeel.app.data.prefs.UserPreferences
import com.dontlistenufeel.app.data.prefs.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupPreferencesSnapshot(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val amoledBlack: Boolean = false,
    val tempCacheCapMb: Int = UserPreferences.DEFAULT_TEMP_CACHE_MB,
    val clearTempOnExit: Boolean = false,
    val includeLocalInOfflineShuffle: Boolean = true,
    val excludeShortLocalClips: Boolean = true,
    val excludedLocalFolders: List<String> = emptyList(),
)

@Serializable
data class AppBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val preferences: BackupPreferencesSnapshot = BackupPreferencesSnapshot(),
    val tracks: List<TrackEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistTracks: List<PlaylistTrackCrossRef> = emptyList(),
    val listeningHistory: List<ListeningHistoryEntity> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class RestoreSummary(
    val tracksRestored: Int,
    val playlistsRestored: Int,
    val historyRestored: Int,
)

class BackupManager(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val historyDao: HistoryDao,
    private val preferencesRepository: UserPreferencesRepository,
) {
    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.preferences.first()
        val payload = AppBackupPayload(
            preferences = BackupPreferencesSnapshot(
                themeMode = prefs.themeMode.name,
                amoledBlack = prefs.amoledBlack,
                tempCacheCapMb = prefs.tempCacheCapMb,
                clearTempOnExit = prefs.clearTempOnExit,
                includeLocalInOfflineShuffle = prefs.includeLocalInOfflineShuffle,
                excludeShortLocalClips = prefs.excludeShortLocalClips,
                excludedLocalFolders = prefs.excludedLocalFolders.sorted(),
            ),
            tracks = trackDao.getAllSnapshot().map { track ->
                // Temp file paths are device-ephemeral; strip them from portable backups
                track.copy(isTempCached = false, tempCachePath = null, tempCacheBytes = 0L)
            },
            playlists = playlistDao.getAllPlaylists(),
            playlistTracks = playlistDao.getAllPlaylistTrackRefs(),
            listeningHistory = historyDao.getRecent(limit = 500),
        )
        serialize(payload)
    }

    suspend fun restoreFromJson(rawJson: String): RestoreSummary = withContext(Dispatchers.IO) {
        val payload = deserialize(rawJson)

        if (payload.tracks.isNotEmpty()) {
            val merged = payload.tracks.map { incoming ->
                val existing = trackDao.getById(incoming.id)
                if (existing != null) {
                    existing.copy(
                        lastPlayedAt = maxOfNullable(existing.lastPlayedAt, incoming.lastPlayedAt),
                    )
                } else {
                    incoming.copy(isTempCached = false, tempCachePath = null, tempCacheBytes = 0L)
                }
            }
            trackDao.upsertAll(merged)
        }

        payload.playlists.forEach { playlistDao.upsertPlaylist(it) }
        if (payload.playlistTracks.isNotEmpty()) {
            playlistDao.upsertPlaylistTracks(payload.playlistTracks)
        }
        payload.listeningHistory.forEach { entry ->
            historyDao.insert(entry.copy(id = 0L))
        }

        val p = payload.preferences
        preferencesRepository.setThemeMode(ThemeMode.fromStored(p.themeMode))
        preferencesRepository.setAmoledBlack(p.amoledBlack)
        preferencesRepository.setTempCacheCapMb(p.tempCacheCapMb)
        preferencesRepository.setClearTempOnExit(p.clearTempOnExit)
        preferencesRepository.setIncludeLocalInOfflineShuffle(p.includeLocalInOfflineShuffle)
        preferencesRepository.setExcludeShortLocalClips(p.excludeShortLocalClips)

        RestoreSummary(
            tracksRestored = payload.tracks.size,
            playlistsRestored = payload.playlists.size,
            historyRestored = payload.listeningHistory.size,
        )
    }

    private fun maxOfNullable(a: Long?, b: Long?): Long? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    companion object {
        private val backupJson = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun serialize(payload: AppBackupPayload): String = backupJson.encodeToString(payload)
        fun deserialize(raw: String): AppBackupPayload = backupJson.decodeFromString(raw)
    }
}
