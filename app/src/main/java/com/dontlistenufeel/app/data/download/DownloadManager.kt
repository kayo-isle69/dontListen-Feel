package com.dontlistenufeel.app.data.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dontlistenufeel.app.R
import com.dontlistenufeel.app.data.cache.TempCacheManager
import com.dontlistenufeel.app.data.local.TrackDao
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import com.dontlistenufeel.app.data.remote.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

data class DownloadProgressState(
    val activeTrackIds: Set<String> = emptySet(),
    val trackProgress: Map<String, Float> = emptyMap(),
    val currentTrackId: String? = null,
    val currentTrackTitle: String? = null,
    val currentTrackArtist: String? = null,
    val currentBytesDownloaded: Long = 0L,
    val currentTotalBytes: Long = 0L,
    val statusMessage: String? = null,
    val batchPlaylistId: String? = null,
    val batchLabel: String? = null,
    val batchCompleted: Int = 0,
    val batchTotal: Int = 0,
    val batchFailed: Int = 0,
) {
    val isBatchRunning: Boolean get() = batchTotal > 0 && batchCompleted < batchTotal
    val isDownloading: Boolean get() = activeTrackIds.isNotEmpty() || isBatchRunning

    val currentTrackFraction: Float
        get() = currentTrackId?.let { trackProgress[it] }?.coerceIn(0f, 1f) ?: 0f

    val overallProgress: Float
        get() = when {
            batchTotal > 0 -> ((batchCompleted + currentTrackFraction) / batchTotal.toFloat()).coerceIn(0f, 1f)
            currentTrackId != null -> currentTrackFraction
            else -> 0f
        }

    fun progressForTrack(trackId: String): Float? = trackProgress[trackId]

    fun formattedBytesLabel(): String? {
        if (currentTotalBytes > 0L) {
            val pct = ((currentBytesDownloaded * 100L) / currentTotalBytes).coerceIn(0L, 100L)
            return "$pct% · ${formatMb(currentBytesDownloaded)} / ${formatMb(currentTotalBytes)}"
        }
        if (currentBytesDownloaded > 0L) {
            return formatMb(currentBytesDownloaded)
        }
        return null
    }

    companion object {
        internal fun formatMb(bytes: Long): String {
            val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
            return String.format(Locale.US, "%.1f MB", mb)
        }
    }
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()
    private val activeJobs = mutableSetOf<Job>()
    private val jobsLock = Any()

    private val _progress = MutableStateFlow(DownloadProgressState())
    val progress: StateFlow<DownloadProgressState> = _progress.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    @Volatile
    private var lastNotificationUpdateMs: Long = 0L

    /** Fire-and-forget app-scoped single-track download (survives sheet dismissal & tab switches). */
    fun enqueueTrack(track: TrackEntity): Job {
        val job = scope.launch {
            queueMutex.withLock {
                downloadTrack(track)
            }
        }
        trackJob(job)
        return job
    }

    /** Fire-and-forget app-scoped playlist download (survives sheet dismissal & tab switches). */
    fun enqueuePlaylist(
        tracks: List<TrackEntity>,
        playlistName: String? = null,
        playlistId: String? = null,
    ): Job {
        val job = scope.launch {
            queueMutex.withLock {
                downloadTracks(tracks, playlistName, playlistId)
            }
        }
        trackJob(job)
        return job
    }

    fun cancelAll() {
        val snapshot = synchronized(jobsLock) {
            val copy = activeJobs.toList()
            activeJobs.clear()
            copy
        }
        snapshot.forEach { it.cancel() }
        _progress.value = DownloadProgressState()
        dismissProgressNotification()
        _messages.tryEmit("Downloads cancelled.")
    }

    private fun trackJob(job: Job) {
        synchronized(jobsLock) { activeJobs.add(job) }
        job.invokeOnCompletion {
            synchronized(jobsLock) { activeJobs.remove(job) }
        }
    }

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

        _progress.update {
            it.copy(
                activeTrackIds = it.activeTrackIds + hydrated.id,
                trackProgress = it.trackProgress + (hydrated.id to 0.02f),
                currentTrackId = hydrated.id,
                currentTrackTitle = hydrated.title,
                currentTrackArtist = hydrated.artist,
                currentBytesDownloaded = 0L,
                currentTotalBytes = 0L,
                statusMessage = "Preparing download...",
            )
        }
        updateProgressNotification(force = true)

        try {
            // Fast path: promote already verified temp-cached file directly with ZERO network download!
            val existingTemp = tempCacheManager.getExistingTempFile(hydrated)
            if (existingTemp != null) {
                _progress.update {
                    it.copy(
                        trackProgress = it.trackProgress + (hydrated.id to 0.9f),
                        currentBytesDownloaded = existingTemp.length(),
                        currentTotalBytes = existingTemp.length(),
                        statusMessage = "Saving from temp cache...",
                    )
                }
                val uri = writeFileToPublicMusic(hydrated, existingTemp)
                persistDownloaded(hydrated, uri, existingTemp)
                _messages.tryEmit("Saved \"${hydrated.title}\" instantly from temp cache!")
                return@withContext DownloadResult.SavedInstantlyFromTemp(hydrated, uri.toString())
            }

            // Standard path: chunked Range download with 1 automatic refresh retry on stream errors
            val videoId = hydrated.streamId ?: throw IOException("Missing stream ID for ${hydrated.title}")
            val cachedFile = downloadWithStreamRetry(hydrated, videoId)

            _progress.update {
                it.copy(
                    trackProgress = it.trackProgress + (hydrated.id to 0.96f),
                    statusMessage = "Saving to Music/DontListenUFeel...",
                )
            }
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
            _progress.update { state ->
                val remainingIds = state.activeTrackIds - hydrated.id
                val remainingProgress = state.trackProgress - hydrated.id
                val keepCurrent = state.isBatchRunning
                state.copy(
                    activeTrackIds = remainingIds,
                    trackProgress = remainingProgress,
                    currentTrackId = if (keepCurrent) null else null,
                    currentTrackTitle = if (keepCurrent) state.currentTrackTitle else null,
                    currentTrackArtist = if (keepCurrent) state.currentTrackArtist else null,
                    currentBytesDownloaded = 0L,
                    currentTotalBytes = 0L,
                    statusMessage = if (keepCurrent) state.statusMessage else null,
                )
            }
            if (!_progress.value.isDownloading) {
                dismissProgressNotification()
            }
        }
    }

    private suspend fun downloadWithStreamRetry(track: TrackEntity, videoId: String): File {
        var lastError: Throwable? = null
        for (attempt in 0..1) {
            val forceRefresh = attempt > 0
            if (forceRefresh) {
                streamResolver.invalidate(videoId)
            }
            _progress.update {
                it.copy(
                    statusMessage = if (forceRefresh) "Retrying fresh audio stream..." else "Resolving audio stream...",
                    trackProgress = it.trackProgress + (track.id to 0.04f),
                )
            }
            updateProgressNotification(force = true)

            var lastUiEmitMs = 0L
            try {
                val stream = streamResolver.resolve(videoId, forceRefresh = forceRefresh)
                    ?: throw IOException("Could not resolve audio stream for ${track.title}")

                return tempCacheManager.ensureTrackCached(
                    track = track,
                    stream = stream,
                ) { downloadedBytes, totalBytes ->
                    val now = System.currentTimeMillis()
                    val fraction = if (totalBytes > 0L) {
                        (0.05f + 0.90f * (downloadedBytes.toFloat() / totalBytes.toFloat())).coerceIn(0.05f, 0.95f)
                    } else {
                        0.25f
                    }
                    if (now - lastUiEmitMs >= 80L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                        lastUiEmitMs = now
                        _progress.update {
                            it.copy(
                                trackProgress = it.trackProgress + (track.id to fraction),
                                currentBytesDownloaded = downloadedBytes,
                                currentTotalBytes = totalBytes.coerceAtLeast(0L),
                                statusMessage = "Downloading...",
                            )
                        }
                        updateProgressNotification(force = false)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                lastError = error
            }
        }
        throw lastError ?: IOException("Failed to download audio for ${track.title}")
    }

    suspend fun downloadTracks(
        tracks: List<TrackEntity>,
        playlistName: String? = null,
        playlistId: String? = null,
    ): Int = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) {
            _messages.tryEmit("This playlist has no tracks to download.")
            return@withContext 0
        }

        // Hydrate against Room so already-downloaded tracks are accurately skipped
        val eligible = tracks.mapNotNull { t ->
            val fresh = trackDao.getById(t.id) ?: t
            if (fresh.isDownloaded && !fresh.downloadedUri.isNullOrBlank()) null
            else if (fresh.source == TrackSource.LOCAL_DEVICE) null
            else fresh
        }

        if (eligible.isEmpty()) {
            val label = playlistName?.takeIf { it.isNotBlank() }?.let { "\"$it\"" } ?: "this playlist"
            _messages.tryEmit("All tracks in $label are already saved.")
            return@withContext 0
        }

        val label = playlistName?.takeIf { it.isNotBlank() } ?: "Playlist"
        _progress.update {
            it.copy(
                activeTrackIds = it.activeTrackIds + eligible.map { t -> t.id },
                batchPlaylistId = playlistId,
                batchLabel = label,
                batchCompleted = 0,
                batchTotal = eligible.size,
                batchFailed = 0,
                statusMessage = "Starting $label (${eligible.size} tracks)...",
            )
        }
        updateProgressNotification(force = true)

        var succeeded = 0
        var failed = 0
        try {
            for (track in eligible) {
                val res = downloadTrack(track)
                if (res is DownloadResult.SavedInstantlyFromTemp ||
                    res is DownloadResult.DownloadedAndSaved ||
                    res is DownloadResult.AlreadySaved
                ) {
                    succeeded++
                } else {
                    failed++
                }
                _progress.update {
                    it.copy(
                        batchCompleted = it.batchCompleted + 1,
                        batchFailed = failed,
                    )
                }
                updateProgressNotification(force = true)
            }
            val summary = if (failed > 0) {
                "Saved $succeeded/${eligible.size} tracks from $label ($failed failed)"
            } else {
                "Saved all $succeeded tracks from $label to Music/DontListenUFeel"
            }
            _messages.tryEmit(summary)
            succeeded
        } finally {
            _progress.update {
                it.copy(
                    activeTrackIds = emptySet(),
                    trackProgress = emptyMap(),
                    currentTrackId = null,
                    currentTrackTitle = null,
                    currentTrackArtist = null,
                    currentBytesDownloaded = 0L,
                    currentTotalBytes = 0L,
                    statusMessage = null,
                    batchPlaylistId = null,
                    batchLabel = null,
                    batchCompleted = 0,
                    batchTotal = 0,
                    batchFailed = 0,
                )
            }
            dismissProgressNotification()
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
        val expectedSize = sourceFile.length()
        if (expectedSize <= 0L) {
            throw IOException("Source audio file is empty")
        }

        val ext = sourceFile.extension.ifBlank { "m4a" }.lowercase()
        val mimeType = when (ext) {
            "m4a", "mp4" -> "audio/mp4"
            "webm" -> "audio/webm"
            "opus", "ogg" -> "audio/ogg"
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
                var copied = 0L
                resolver.openOutputStream(itemUri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        copied = input.copyTo(out, 32 * 1024)
                    }
                    out.flush()
                } ?: throw IOException("Unable to open MediaStore output stream")

                if (copied != expectedSize) {
                    throw IOException("Incomplete write to MediaStore ($copied of $expectedSize bytes)")
                }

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
            if (destFile.length() != expectedSize) {
                runCatching { destFile.delete() }
                throw IOException("Incomplete write to ${destFile.name}")
            }
            MediaScannerConnection.scanFile(appContext, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
            Uri.fromFile(destFile)
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureNotificationChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Music Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Live progress while downloading songs or playlists"
                setShowBadge(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateProgressNotification(force: Boolean) {
        if (!canPostNotifications()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationUpdateMs < 400L) return
        lastNotificationUpdateMs = now

        val state = _progress.value
        if (!state.isDownloading) return

        runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            ensureNotificationChannel(nm)
            val pct = (state.overallProgress * 100f).toInt().coerceIn(0, 100)
            val title = if (state.batchTotal > 0) {
                "Downloading ${state.batchLabel ?: "Playlist"} (${state.batchCompleted}/${state.batchTotal})"
            } else {
                "Downloading ${state.currentTrackTitle ?: "song"}"
            }
            val text = buildString {
                state.currentTrackTitle?.takeIf { state.batchTotal > 0 }?.let {
                    append(it)
                    append(" · ")
                }
                append(state.formattedBytesLabel() ?: state.statusMessage ?: "$pct%")
            }

            val notification = NotificationCompat.Builder(appContext, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(text)
                .setSubText("$pct%")
                .setProgress(100, pct, state.currentTotalBytes <= 0L && state.batchTotal == 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .build()
            nm.notify(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun dismissProgressNotification() {
        runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            nm.cancel(PROGRESS_NOTIFICATION_ID)
        }
    }

    companion object {
        const val PUBLIC_FOLDER_NAME = "DontListenUFeel"
        val PUBLIC_RELATIVE_PATH = "${Environment.DIRECTORY_MUSIC}/$PUBLIC_FOLDER_NAME/"
        private const val NOTIFICATION_CHANNEL_ID = "dontlisten_downloads"
        private const val PROGRESS_NOTIFICATION_ID = 4201
    }
}
