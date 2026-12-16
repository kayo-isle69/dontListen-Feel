package com.dontlistenufeel.app.data.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.dontlistenufeel.app.data.cache.TempCacheManager
import com.dontlistenufeel.app.data.local.TrackDao
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import com.dontlistenufeel.app.data.remote.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class DownloadProgressState(
    val activeTrackIds: Set<String> = emptySet(),
    val batchCompleted: Int = 0,
    val batchTotal: Int = 0,
) {
    val isBatchRunning: Boolean get() = batchTotal > 0 && batchCompleted < batchTotal
}

sealed interface DownloadResult {
    data class SavedInstantlyFromTemp(val track: TrackEntity, val uri: String) : DownloadResult
    data class DownloadedAndSaved(val track: TrackEntity, val uri: String) : DownloadResult
    data class AlreadySaved(val track: TrackEntity) : DownloadResult
    data class Failed(val track: TrackEntity, val reason: String) : DownloadResult
}

class DownloadManager(
    context: Context,
    private val trackDao: TrackDao,
    private val tempCacheManager: TempCacheManager,
    private val streamResolver: StreamResolver,
) {
    private val appContext = context.applicationContext

    private val _progress = MutableStateFlow(DownloadProgressState())
    val progress: StateFlow<DownloadProgressState> = _progress.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    suspend fun downloadTrack(track: TrackEntity): DownloadResult = withContext(Dispatchers.IO) {
        val hydrated = trackDao.getById(track.id) ?: track
        if (hydrated.isDownloaded && !hydrated.downloadedUri.isNullOrBlank()) {
            _messages.tryEmit("\"${hydrated.title}\" is already saved.")
            return@withContext DownloadResult.AlreadySaved(hydrated)
        }
        if (hydrated.source == TrackSource.LOCAL_DEVICE) {
            _messages.tryEmit("\"${hydrated.title}\" is already on your phone.")
            return@withContext DownloadResult.AlreadySaved(hydrated)
        }

        _progress.update { it.copy(activeTrackIds = it.activeTrackIds + hydrated.id) }
        try {
            // Fast path: promote already temp-cached file directly with ZERO network download!
            val existingTemp = tempCacheManager.getExistingTempFile(hydrated)
            if (existingTemp != null) {
                val uri = writeFileToPublicMusic(hydrated, existingTemp)
                persistDownloaded(hydrated, uri, existingTemp)
                _messages.tryEmit("Saved \"${hydrated.title}\" instantly from temp cache!")
                return@withContext DownloadResult.SavedInstantlyFromTemp(hydrated, uri.toString())
            }

            // Standard path: reuse the exact same stream + temp cache pipeline, then promote
            val videoId = hydrated.streamId ?: throw IOException("Missing stream ID for ${hydrated.title}")
            val stream = streamResolver.resolve(videoId)
                ?: throw IOException("Could not resolve audio stream for ${hydrated.title}")
            val cachedFile = tempCacheManager.ensureTrackCached(hydrated, stream)
            val uri = writeFileToPublicMusic(hydrated, cachedFile)
            persistDownloaded(hydrated, uri, cachedFile)
            _messages.tryEmit("Downloaded \"${hydrated.title}\" to Music/DontListenUFeel")
            DownloadResult.DownloadedAndSaved(hydrated, uri.toString())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            val msg = error.localizedMessage ?: "Download failed"
            _messages.tryEmit("Failed to download \"${hydrated.title}\": $msg")
            DownloadResult.Failed(hydrated, msg)
        } finally {
            _progress.update { it.copy(activeTrackIds = it.activeTrackIds - hydrated.id) }
        }
    }

    suspend fun downloadTracks(tracks: List<TrackEntity>): Int = withContext(Dispatchers.IO) {
        val eligible = tracks.filter { !it.isDownloaded && it.source != TrackSource.LOCAL_DEVICE }
        if (eligible.isEmpty()) {
            _messages.tryEmit("All tracks in this list are already saved.")
            return@withContext 0
        }
        _progress.update { it.copy(batchCompleted = 0, batchTotal = eligible.size) }
        var succeeded = 0
        try {
            for (track in eligible) {
                val res = downloadTrack(track)
                if (res is DownloadResult.SavedInstantlyFromTemp || res is DownloadResult.DownloadedAndSaved || res is DownloadResult.AlreadySaved) {
                    succeeded++
                }
                _progress.update { it.copy(batchCompleted = it.batchCompleted + 1) }
            }
            _messages.tryEmit("Saved $succeeded/${eligible.size} tracks to Music/DontListenUFeel")
            succeeded
        } finally {
            _progress.update { it.copy(batchCompleted = 0, batchTotal = 0) }
        }
    }

    private suspend fun persistDownloaded(track: TrackEntity, uri: Uri, tempFile: File) {
        if (trackDao.getById(track.id) == null) {
            trackDao.upsert(
                track.copy(
                    isDownloaded = true,
                    downloadedUri = uri.toString(),
                    isTempCached = false,
                    tempCachePath = null,
                    tempCacheBytes = 0L,
                    addedAt = System.currentTimeMillis(),
                )
            )
        } else {
            trackDao.markDownloadedAndClearTemp(track.id, uri.toString())
        }
        // Delete redundant temp copy now that the permanent copy is safely written
        runCatching { tempFile.delete() }
    }

    private fun writeFileToPublicMusic(track: TrackEntity, sourceFile: File): Uri {
        val ext = sourceFile.extension.ifBlank { "m4a" }
        val mimeType = when (ext.lowercase()) {
            "m4a", "mp4" -> "audio/mp4"
            "opus", "webm" -> "audio/webm"
            "ogg" -> "audio/ogg"
            "mp3" -> "audio/mpeg"
            else -> "audio/mp4"
        }
        val fileName = DownloadFilenameSanitizer.buildFileName(track.artist, track.title, ext)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, track.title)
                put(MediaStore.Audio.Media.ARTIST, track.artist)
                track.album?.let { put(MediaStore.Audio.Media.ALBUM, it) }
                if (track.durationMs > 0L) put(MediaStore.Audio.Media.DURATION, track.durationMs)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.RELATIVE_PATH, PUBLIC_RELATIVE_PATH)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("MediaStore failed to allocate entry for $fileName")

            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out, 32 * 1024) }
                } ?: throw IOException("Unable to open MediaStore output stream")

                val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                resolver.update(itemUri, done, null, null)
                itemUri
            } catch (error: Throwable) {
                resolver.delete(itemUri, null, null)
                throw error
            }
        } else {
            @Suppress("DEPRECATION")
            val musicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                PUBLIC_FOLDER_NAME,
            ).apply { mkdirs() }
            val destFile = File(musicDir, fileName)
            sourceFile.copyTo(destFile, overwrite = true)
            MediaScannerConnection.scanFile(appContext, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
            Uri.fromFile(destFile)
        }
    }

    companion object {
        const val PUBLIC_FOLDER_NAME = "DontListenUFeel"
        val PUBLIC_RELATIVE_PATH = "${Environment.DIRECTORY_MUSIC}/$PUBLIC_FOLDER_NAME/"
    }
}
