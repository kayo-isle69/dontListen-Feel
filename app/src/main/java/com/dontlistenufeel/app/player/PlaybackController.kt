package com.dontlistenufeel.app.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.dontlistenufeel.app.data.cache.TempCacheManager
import com.dontlistenufeel.app.data.local.TrackDao
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import com.dontlistenufeel.app.data.prefs.UserPreferencesRepository
import com.dontlistenufeel.app.data.remote.InnerTubeClient
import com.dontlistenufeel.app.data.repository.MusicRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale

data class PlaybackUiState(
    val currentTrack: TrackEntity? = null,
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val transportCycleMode: TransportCycleMode = TransportCycleMode.NORMAL,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null,
    val sleepAtEndOfTrack: Boolean = false,
    val isOfflineFlowActive: Boolean = false,
    val statusBadge: String = "Ready",
    val errorMessage: String? = null,
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val elapsedLabel: String
        get() = formatMs(positionMs)

    val durationLabel: String
        get() = formatMs(durationMs.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L)

    companion object {
        fun formatMs(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val hours = totalSec / 3600L
            val minutes = (totalSec % 3600L) / 60L
            val seconds = totalSec % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            }
        }
    }
}

@OptIn(UnstableApi::class)
class PlaybackController(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val trackDao: TrackDao,
    private val repository: MusicRepository,
    private val tempCacheManager: TempCacheManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    val audioEffectsController: AudioEffectsController,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queueManager = PlaybackQueueManager()

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    var onTasteSignal: ((eventType: String, track: TrackEntity, durationMs: Long) -> Unit)? = null

    private var playJob: Job? = null
    private var eagerCacheJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var consecutiveErrors = 0

    val exoPlayer: ExoPlayer by lazy {
        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent(InnerTubeClient.ANDROID_VR_USER_AGENT)
        val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            // Keep CPU & Wi-Fi awake while playing in background/screen-off/offline
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { player ->
                player.addListener(playerListener)
                audioEffectsController.attachToSession(player.audioSessionId)
                startProgressTicker()
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) consecutiveErrors = 0
            _uiState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _uiState.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = exoPlayer.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                val finishedTrack = queueManager.state.currentTrack
                val listenedMs = exoPlayer.duration.takeIf { it > 0L } ?: _uiState.value.positionMs
                if (finishedTrack != null) {
                    val event = if (queueManager.state.repeatMode == RepeatMode.ONE) "repeat" else "play"
                    onTasteSignal?.invoke(event, finishedTrack, listenedMs)
                }
                if (_uiState.value.sleepAtEndOfTrack) {
                    _uiState.update { it.copy(sleepAtEndOfTrack = false, isPlaying = false) }
                    exoPlayer.pause()
                } else {
                    skipToNext(userInitiated = false)
                }
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            audioEffectsController.attachToSession(audioSessionId)
        }

        override fun onPlayerError(error: PlaybackException) {
            val track = queueManager.state.currentTrack
            consecutiveErrors++
            if (!connectivityMonitor.isOnline.value) {
                if (consecutiveErrors <= 3) {
                    startOfflineFlow(excludeTrackId = track?.id)
                } else {
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = "Could not play offline track.",
                        )
                    }
                }
            } else if (consecutiveErrors <= 2 && queueManager.state.items.size > 1) {
                skipToNext(userInitiated = false)
            } else {
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = error.localizedMessage ?: "Playback failed",
                    )
                }
            }
        }
    }

    fun playTrack(track: TrackEntity, queueContext: List<TrackEntity> = listOf(track)) {
        val list = if (queueContext.any { it.id == track.id }) queueContext else listOf(track) + queueContext
        val index = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        queueManager.setQueue(list, index)
        _uiState.update { it.copy(isOfflineFlowActive = false, errorMessage = null) }
        syncQueueToState()
        loadAndPlayCurrent()
    }

    fun startOfflineFlow(excludeTrackId: String? = null) {
        scope.launch {
            val prefs = preferencesRepository.preferences.first()
            val all = trackDao.getAllSnapshot()
            val offlineTracks = OfflineFlowSelector.buildOfflineQueue(
                allTracks = all,
                includeLocalDevice = prefs.includeLocalInOfflineShuffle,
                excludeTrackId = excludeTrackId,
            )
            if (offlineTracks.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isOfflineFlowActive = false,
                        statusBadge = "Offline · No cached tracks",
                        errorMessage = "Play a song online first or scan local phone music for offline shuffle.",
                    )
                }
                return@launch
            }
            queueManager.setQueue(offlineTracks, 0)
            if (!queueManager.state.shuffleEnabled) {
                queueManager.toggleShuffle()
            }
            _uiState.update { it.copy(isOfflineFlowActive = true, errorMessage = null) }
            syncQueueToState()
            loadAndPlayCurrent()
        }
    }

    fun resume() {
        ensurePlaybackServiceBound()
        if (exoPlayer.mediaItemCount > 0) {
            exoPlayer.play()
        } else if (queueManager.state.currentTrack != null) {
            loadAndPlayCurrent()
        } else {
            startOfflineFlow()
        }
    }

    fun pause() {
        if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
            exoPlayer.pause()
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            pause()
        } else {
            resume()
        }
    }

    fun seekToFraction(fraction: Float) {
        val duration = exoPlayer.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
        if (duration > 0L) {
            val targetMs = (duration * fraction.coerceIn(0f, 1f)).toLong()
            seekToMs(targetMs)
        }
    }

    fun seekToMs(positionMs: Long) {
        val safe = positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(safe)
        _uiState.update { it.copy(positionMs = safe) }
    }

    fun skipToNext(userInitiated: Boolean = true) {
        if (userInitiated) {
            val current = queueManager.state.currentTrack
            val playedMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (current != null && playedMs in 1_000L..SKIP_THRESHOLD_MS) {
                onTasteSignal?.invoke("skip", current, playedMs)
            }
        }

        val nextIndex = queueManager.computeNextIndex(userInitiated)
        if (nextIndex != null) {
            queueManager.selectIndex(nextIndex)
            syncQueueToState()
            loadAndPlayCurrent()
            return
        }

        // Queue ended: fetch Smart Radio online or seamlessly roll into Offline Flow
        val lastTrack = queueManager.state.currentTrack
        if (connectivityMonitor.isOnline.value && lastTrack?.streamId != null) {
            scope.launch {
                repository.fetchRadioUpNext(lastTrack.streamId).onSuccess { radio ->
                    if (radio.isNotEmpty()) {
                        queueManager.appendUnique(radio)
                        val newNext = queueManager.computeNextIndex(userInitiated = true)
                        if (newNext != null) {
                            queueManager.selectIndex(newNext)
                            syncQueueToState()
                            loadAndPlayCurrent()
                        }
                    }
                }
            }
        } else {
            startOfflineFlow(excludeTrackId = lastTrack?.id)
        }
    }

    fun skipToPrevious() {
        if (exoPlayer.currentPosition > 3_000L) {
            exoPlayer.seekTo(0L)
            return
        }
        val prevIndex = queueManager.computePreviousIndex() ?: return
        queueManager.selectIndex(prevIndex)
        syncQueueToState()
        loadAndPlayCurrent()
    }

    fun playNext(track: TrackEntity) {
        queueManager.playNext(track)
        syncQueueToState()
    }

    fun addToQueue(track: TrackEntity) {
        queueManager.addToQueue(track)
        syncQueueToState()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        queueManager.moveItem(fromIndex, toIndex)
        syncQueueToState()
    }

    fun removeQueueItem(index: Int) {
        val wasCurrent = index == queueManager.state.currentIndex
        queueManager.removeItem(index)
        syncQueueToState()
        if (wasCurrent && queueManager.state.currentTrack != null) {
            loadAndPlayCurrent()
        } else if (queueManager.state.items.isEmpty()) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
    }

    fun skipToQueueIndex(index: Int) {
        queueManager.selectIndex(index)
        syncQueueToState()
        loadAndPlayCurrent()
    }

    fun toggleShuffle() {
        queueManager.toggleShuffle()
        syncQueueToState()
    }

    fun cycleRepeatMode() {
        queueManager.cycleRepeatMode()
        syncQueueToState()
    }

    fun cycleTransportMode() {
        queueManager.cycleTransportMode()
        syncQueueToState()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        exoPlayer.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _uiState.update { it.copy(sleepTimerRemainingSec = null, sleepAtEndOfTrack = false) }
            return
        }
        _uiState.update { it.copy(sleepAtEndOfTrack = false, sleepTimerRemainingSec = minutes * 60) }
        sleepTimerJob = scope.launch {
            var remaining = minutes * 60
            while (remaining > 0 && isActive) {
                delay(1_000L)
                remaining--
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (isActive) {
                exoPlayer.pause()
                _uiState.update { it.copy(sleepTimerRemainingSec = null) }
            }
        }
    }

    fun setSleepAtEndOfTrack(enabled: Boolean) {
        sleepTimerJob?.cancel()
        _uiState.update { it.copy(sleepTimerRemainingSec = null, sleepAtEndOfTrack = enabled) }
    }

    fun ensurePlaybackServiceBound() {
        if (controllerFuture == null) {
            runCatching {
                val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
                controllerFuture = MediaController.Builder(appContext, token).buildAsync()
            }
        }
    }

    private fun loadAndPlayCurrent() {
        val target = queueManager.state.currentTrack ?: return
        playJob?.cancel()
        eagerCacheJob?.cancel()

        playJob = scope.launch {
            try {
                // Hydrate freshest local flags (tempCachePath / downloadedUri) from Room
                val hydrated = trackDao.getById(target.id) ?: target
                _uiState.update {
                    it.copy(
                        currentTrack = hydrated,
                        isBuffering = true,
                        positionMs = 0L,
                        durationMs = hydrated.durationMs,
                        errorMessage = null,
                    )
                }

                // 1. Permanent download
                val downloadedUri = hydrated.downloadedUri?.takeIf { hydrated.isDownloaded && it.isNotBlank() }
                if (downloadedUri != null) {
                    val badge = if (_uiState.value.isOfflineFlowActive) "Offline · Playing cached vibe" else "Downloaded"
                    startExoPlayer(hydrated, Uri.parse(downloadedUri), badge)
                    repository.recordPlay(hydrated)
                    onTasteSignal?.invoke("play", hydrated, 0L)
                    return@launch
                }

                // 2. Local phone music
                if (hydrated.source == TrackSource.LOCAL_DEVICE && !hydrated.localUri.isNullOrBlank()) {
                    val badge = if (_uiState.value.isOfflineFlowActive) "Offline · Playing cached vibe" else "On Device"
                    startExoPlayer(hydrated, Uri.parse(hydrated.localUri), badge)
                    repository.recordPlay(hydrated)
                    onTasteSignal?.invoke("play", hydrated, 0L)
                    return@launch
                }

                // 3. Completed Temp Cache file (0ms offline playback!)
                val cachedFile = tempCacheManager.getExistingTempFile(hydrated)
                if (cachedFile != null) {
                    val badge = if (_uiState.value.isOfflineFlowActive || !connectivityMonitor.isOnline.value) {
                        "Offline · Playing cached vibe"
                    } else {
                        "Temp Cached · Instant Save"
                    }
                    startExoPlayer(hydrated, Uri.fromFile(cachedFile), badge)
                    repository.recordPlay(hydrated)
                    onTasteSignal?.invoke("play", hydrated, 0L)
                    return@launch
                }

                // 4. Online stream — if offline, transition seamlessly into Offline Flow
                val videoId = hydrated.streamId
                if (!connectivityMonitor.isOnline.value || videoId.isNullOrBlank()) {
                    startOfflineFlow(excludeTrackId = hydrated.id)
                    return@launch
                }

                val stream = repository.resolveStream(videoId)
                if (stream == null) {
                    if (!connectivityMonitor.isOnline.value) {
                        startOfflineFlow(excludeTrackId = hydrated.id)
                    } else {
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                errorMessage = "Unable to resolve audio stream for \"${hydrated.title}\".",
                            )
                        }
                    }
                    return@launch
                }

                val persisted = repository.recordPlay(hydrated)
                startExoPlayer(persisted, Uri.parse(stream.url), "Streaming · Caching in background")
                onTasteSignal?.invoke("play", persisted, 0L)

                // Signature feature: after 3 seconds of playback, download full track into LRU temp cache
                eagerCacheJob = scope.launch {
                    delay(TEMP_CACHE_TRIGGER_DELAY_MS)
                    if (queueManager.state.currentTrack?.id == persisted.id) {
                        tempCacheManager.cacheTrackInBackground(
                            track = persisted,
                            stream = stream,
                            activeTrackIdProvider = { queueManager.state.currentTrack?.id },
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (!connectivityMonitor.isOnline.value) {
                    startOfflineFlow(excludeTrackId = target.id)
                } else {
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            errorMessage = error.localizedMessage ?: "Playback error",
                        )
                    }
                }
            }
        }
    }

    private fun startExoPlayer(track: TrackEntity, uri: Uri, badge: String) {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .apply {
                track.artworkUrl?.takeIf { it.isNotBlank() }?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()

        // Populate and arm ExoPlayer BEFORE starting foreground service so MediaSessionService
        // immediately posts its foreground notification without risking ForegroundServiceDidNotStartInTimeException.
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        ensurePlaybackServiceStarted()
        _uiState.update {
            it.copy(
                currentTrack = track,
                statusBadge = badge,
                errorMessage = null,
            )
        }
    }

    private fun ensurePlaybackServiceStarted() {
        ensurePlaybackServiceBound()
        val intent = Intent(appContext, PlaybackService::class.java)
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }.onFailure {
            runCatching { appContext.startService(intent) }
        }
    }

    private fun syncQueueToState() {
        val q = queueManager.state
        _uiState.update {
            it.copy(
                currentTrack = q.currentTrack,
                queue = q.items,
                currentIndex = q.currentIndex,
                shuffleEnabled = q.shuffleEnabled,
                repeatMode = q.repeatMode,
                transportCycleMode = q.transportCycleMode,
            )
        }
    }

    private fun startProgressTicker() {
        scope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = exoPlayer.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
                    _uiState.update { it.copy(positionMs = pos, durationMs = dur) }
                }
                delay(500L)
            }
        }
    }

    companion object {
        private const val TEMP_CACHE_TRIGGER_DELAY_MS = 3_000L
        private const val SKIP_THRESHOLD_MS = 25_000L
    }
}
