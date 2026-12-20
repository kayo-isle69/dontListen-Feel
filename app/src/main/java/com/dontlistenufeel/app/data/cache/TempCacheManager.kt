package com.dontlistenufeel.app.data.cache

import android.content.Context
import com.dontlistenufeel.app.data.local.TrackDao
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.prefs.UserPreferencesRepository
import com.dontlistenufeel.app.data.remote.ResolvedAudioStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class TempCacheManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val trackDao: TrackDao,
    private val preferencesRepository: UserPreferencesRepository,
) {
    private val tempDir = File(context.applicationContext.cacheDir, "audio_temp").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Job>()

    fun observeTotalTempBytes(): Flow<Long> = trackDao.observeTotalTempBytes()

    fun getExistingTempFile(track: TrackEntity): File? {
        val path = track.tempCachePath ?: return null
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return null
        if (track.tempCacheBytes > 0L && file.length() != track.tempCacheBytes) return null
        if (!ChunkedAudioDownloader.isValidAudioContainer(file, file.extension)) return null
        return file
    }

    fun cacheTrackInBackground(
        track: TrackEntity,
        stream: ResolvedAudioStream,
        activeTrackIdProvider: () -> String? = { null },
    ) {
        if (track.isDownloaded) return
        if (getExistingTempFile(track) != null) return
        if (inFlight.containsKey(track.id)) return

        val job = scope.launch {
            try {
                downloadToTemp(track, stream)
                enforceCap(protectedTrackId = activeTrackIdProvider() ?: track.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // Best-effort background caching never interrupts active playback
            } finally {
                inFlight.remove(track.id)
            }
        }
        inFlight[track.id] = job
    }

    suspend fun ensureTrackCached(
        track: TrackEntity,
        stream: ResolvedAudioStream,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        getExistingTempFile(track)?.let { return@withContext it }
        inFlight[track.id]?.join()
        getExistingTempFile(track)?.let { return@withContext it }
        val file = downloadToTemp(track, stream, onProgress)
        enforceCap(protectedTrackId = track.id)
        file
    }

    suspend fun enforceCap(protectedTrackId: String? = null) = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.preferences.first()
        val cachedTracks = trackDao.getTempCachedOldestFirst()
        val entries = mutableListOf<CachedEntry>()

        for (track in cachedTracks) {
            val file = track.tempCachePath?.let(::File)
            if (file == null || !file.exists()) {
                trackDao.clearTempCacheForTrack(track.id)
                continue
            }
            entries.add(
                CachedEntry(
                    trackId = track.id,
                    path = file.absolutePath,
                    bytes = file.length(),
                    lastUsedAt = track.lastPlayedAt ?: track.addedAt,
                )
            )
        }

        val evictions = TempCachePlanner.selectEvictions(
            entries = entries,
            capBytes = prefs.tempCacheCapBytes,
            protectedTrackId = protectedTrackId,
        )
        for (evict in evictions) {
            runCatching { File(evict.path).delete() }
            trackDao.clearTempCacheForTrack(evict.trackId)
        }
    }

    suspend fun clearAllTemp() = withContext(Dispatchers.IO) {
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
        tempDir.listFiles()?.forEach { runCatching { it.delete() } }
        trackDao.clearAllTempCache()
    }

    private suspend fun downloadToTemp(
        track: TrackEntity,
        stream: ResolvedAudioStream,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File {
        tempDir.mkdirs()
        val safeId = track.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val ext = stream.fileExtension.ifBlank { "m4a" }
        val targetFile = File(tempDir, "$safeId.$ext")

        val expectedBytes = stream.contentLengthBytes?.takeIf { it > 0L }
        val alreadyComplete = targetFile.exists() &&
            targetFile.length() > 0L &&
            (expectedBytes == null || targetFile.length() == expectedBytes) &&
            ChunkedAudioDownloader.isValidAudioContainer(targetFile, ext)

        if (!alreadyComplete) {
            ChunkedAudioDownloader.downloadToFile(
                okHttpClient = okHttpClient,
                stream = stream,
                targetFile = targetFile,
                onProgress = onProgress,
            )
        } else {
            onProgress(targetFile.length(), targetFile.length())
        }

        val existing = trackDao.getById(track.id)
        if (existing == null) {
            trackDao.upsert(
                track.copy(
                    isTempCached = true,
                    tempCachePath = targetFile.absolutePath,
                    tempCacheBytes = targetFile.length(),
                    addedAt = System.currentTimeMillis(),
                )
            )
        } else {
            trackDao.markTempCached(
                id = track.id,
                path = targetFile.absolutePath,
                bytes = targetFile.length(),
            )
        }
        return targetFile
    }
}
