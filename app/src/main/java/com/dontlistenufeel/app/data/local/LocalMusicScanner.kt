package com.dontlistenufeel.app.data.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.dontlistenufeel.app.data.prefs.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class LocalScanSummary(
    val previousCount: Int = 0,
    val newFoundCount: Int = 0,
    val scannedCount: Int = 0,
    val discoveredFolders: List<String> = emptyList(),
    val isScanning: Boolean = false,
    val hasCompletedScan: Boolean = false,
) {
    val totalCount: Int
        get() = scannedCount

    fun formattedReport(): String =
        "Had $previousCount songs · Found $newFoundCount new · Total: $totalCount"
}

object LocalScanDeltaCalculator {
    fun compute(existingIds: Set<String>, freshIds: Set<String>): Triple<Int, Int, Int> {
        val previous = existingIds.size
        val newlyFound = (freshIds - existingIds).size
        val total = freshIds.size
        return Triple(previous, newlyFound, total)
    }
}

class LocalMusicScanner(
    context: Context,
    private val trackDao: TrackDao,
    private val preferencesRepository: UserPreferencesRepository,
) {
    private val appContext = context.applicationContext

    private val _scanSummary = MutableStateFlow(LocalScanSummary())
    val scanSummary: StateFlow<LocalScanSummary> = _scanSummary.asStateFlow()

    suspend fun scanDeviceAudio(): LocalScanSummary = withContext(Dispatchers.IO) {
        _scanSummary.value = _scanSummary.value.copy(isScanning = true)
        try {
            val prefs = preferencesRepository.preferences.first()
            val downloadedUris = trackDao.getAllDownloadedUris().toHashSet()
            val discoveredTracks = mutableListOf<TrackEntity>()
            val allFolders = linkedSetOf<String>()

            val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.RELATIVE_PATH
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Audio.Media.DATA
            }

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                pathColumn,
            )

            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
            val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val pathCol = cursor.getColumnIndexOrThrow(pathColumn)

                val now = System.currentTimeMillis()
                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId,
                    ).toString()
                    val title = cursor.getString(titleCol).orEmpty().ifBlank { "Unknown Track" }
                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                    val rawAlbum = cursor.getString(albumCol)
                    val album = rawAlbum?.takeUnless { it.isBlank() || it == "<unknown>" }
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val rawPath = cursor.getString(pathCol).orEmpty()
                    val folderPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawPath
                    } else {
                        rawPath.substringBeforeLast('/', "")
                    }

                    val folderName = LocalAudioFilter.extractFolderDisplayName(folderPath)
                    if (folderName.lowercase() !in LocalAudioFilter.DEFAULT_IGNORED_FOLDER_TOKENS) {
                        allFolders.add(folderName)
                    }

                    val candidate = LocalAudioCandidate(
                        contentUri = contentUri,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        folderPath = folderPath,
                    )

                    if (!LocalAudioFilter.shouldInclude(
                            candidate = candidate,
                            excludeShortClips = prefs.excludeShortLocalClips,
                            minDurationSec = prefs.minLocalDurationSec,
                            excludedFolders = prefs.excludedLocalFolders,
                            existingDownloadedUris = downloadedUris,
                        )
                    ) {
                        continue
                    }

                    val albumArtUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId,
                        ).toString()
                    } else {
                        null
                    }

                    discoveredTracks.add(
                        TrackEntity(
                            id = "local_$mediaId",
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = durationMs,
                            artworkUrl = albumArtUri,
                            source = TrackSource.LOCAL_DEVICE,
                            localUri = contentUri,
                            addedAt = now,
                        )
                    )
                }
            }

            // Preserve lastPlayedAt for existing local tracks and prune deleted files
            val existingLocalIds = trackDao.getTrackIdsBySource(TrackSource.LOCAL_DEVICE).toHashSet()
            val newIds = discoveredTracks.map { it.id }.toHashSet()
            val (previousCount, newFoundCount, totalCount) = LocalScanDeltaCalculator.compute(
                existingIds = existingLocalIds,
                freshIds = newIds,
            )

            val toDelete = (existingLocalIds - newIds).toList()
            if (toDelete.isNotEmpty()) {
                trackDao.deleteByIds(toDelete)
            }
            if (discoveredTracks.isNotEmpty()) {
                val merged = discoveredTracks.map { fresh ->
                    val prev = trackDao.getById(fresh.id)
                    if (prev != null) {
                        fresh.copy(addedAt = prev.addedAt, lastPlayedAt = prev.lastPlayedAt)
                    } else {
                        fresh
                    }
                }
                trackDao.upsertAll(merged)
            }

            val summary = LocalScanSummary(
                previousCount = previousCount,
                newFoundCount = newFoundCount,
                scannedCount = totalCount,
                discoveredFolders = allFolders.sorted(),
                isScanning = false,
                hasCompletedScan = true,
            )
            _scanSummary.value = summary
            summary
        } catch (_: SecurityException) {
            val failed = _scanSummary.value.copy(isScanning = false)
            _scanSummary.value = failed
            failed
        }
    }
}
