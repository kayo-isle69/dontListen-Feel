package com.dontlistenufeel.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dontlistenufeel.app.data.local.PlaylistSummary
import com.dontlistenufeel.app.data.prefs.UserPreferences
import com.dontlistenufeel.app.di.AppContainer
import com.dontlistenufeel.app.ui.components.DownloadProgressBanner
import com.dontlistenufeel.app.ui.components.LyricsSheet
import com.dontlistenufeel.app.ui.components.MiniPlayerBar
import com.dontlistenufeel.app.ui.components.NowPlayingSheet
import com.dontlistenufeel.app.ui.components.OfflineStatusPill
import com.dontlistenufeel.app.ui.navigation.Destination
import com.dontlistenufeel.app.ui.screens.HomeScreen
import com.dontlistenufeel.app.ui.screens.LibraryScreen
import com.dontlistenufeel.app.ui.screens.PlaylistDetailSheet
import com.dontlistenufeel.app.ui.screens.SearchScreen
import com.dontlistenufeel.app.ui.screens.SettingsScreen
import com.dontlistenufeel.app.ui.screens.SpotifyImportSheet
import com.dontlistenufeel.app.ui.theme.DontListenTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as DontListenApp).container
        setContent {
            DontListenRoot(container = container)
        }
    }
}

@Composable
private fun DontListenRoot(container: AppContainer) {
    val context = LocalContext.current
    val repository = container.musicRepository
    val playback = container.playbackController
    val downloadManager = container.downloadManager
    val localScanner = container.localMusicScanner

    val prefs by container.preferencesRepository.preferences
        .collectAsStateWithLifecycle(initialValue = UserPreferences())
    val allTracks by repository.observeAllTracks()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val recentTracks by repository.observeRecentlyPlayed()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by repository.observePlaylistSummaries()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val playbackState by playback.uiState.collectAsStateWithLifecycle()
    val effectsState by playback.audioEffectsController.state.collectAsStateWithLifecycle()
    val isOnline by container.connectivityMonitor.isOnline.collectAsStateWithLifecycle()
    val tempCacheUsedBytes by container.tempCacheManager.observeTotalTempBytes()
        .collectAsStateWithLifecycle(initialValue = 0L)
    val downloadProgress by downloadManager.progress.collectAsStateWithLifecycle()
    val localScanSummary by localScanner.scanSummary.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var showNowPlayingSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showSpotifyImportSheet by remember { mutableStateOf(false) }
    var openedPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val jsonText = container.backupManager.exportToJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(jsonText) }
                        ?: error("Could not write backup file")
                }
            }.onSuccess {
                snackbarHostState.showSnackbar("Backup exported successfully.")
            }.onFailure { err ->
                snackbarHostState.showSnackbar("Export failed: ${err.localizedMessage ?: "unknown error"}")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val jsonText = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not read backup file")
                }
                container.backupManager.restoreFromJson(jsonText)
            }.onSuccess { summary ->
                snackbarHostState.showSnackbar(
                    "Restored ${summary.playlistsRestored} playlists & ${summary.tracksRestored} tracks."
                )
            }.onFailure { err ->
                snackbarHostState.showSnackbar("Restore failed: ${err.localizedMessage ?: "invalid JSON"}")
            }
        }
    }

    LaunchedEffect(downloadManager) {
        downloadManager.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                val summary = localScanner.scanDeviceAudio()
                snackbarHostState.showSnackbar("Found ${summary.scannedCount} local songs on your phone.")
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Audio permission is needed to scan your local phone music.")
            }
        }
    }

    fun requestScanLocalMusic() {
        val hasPerm = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            scope.launch {
                val summary = localScanner.scanDeviceAudio()
                snackbarHostState.showSnackbar("Found ${summary.scannedCount} local songs on your phone.")
            }
        } else {
            permissionLauncher.launch(audioPermission)
        }
    }

    val offlineReadyCount = remember(allTracks) { allTracks.count { it.isPlayableOffline } }
    val downloadedTrackIds = remember(allTracks) {
        allTracks.filter { it.isDownloaded }.mapTo(HashSet()) { it.id }
    }

    DontListenTheme(
        themeMode = prefs.themeMode,
        amoledBlack = prefs.amoledBlack,
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Column {
                    DownloadProgressBanner(
                        progress = downloadProgress,
                        onCancel = { downloadManager.cancelAll() },
                    )
                    OfflineStatusPill(
                        isOffline = !isOnline,
                        isOfflineFlowActive = playbackState.isOfflineFlowActive,
                        onTapOfflineShuffle = { playback.startOfflineFlow() },
                    )
                    MiniPlayerBar(
                        state = playbackState,
                        onTogglePlay = { playback.togglePlayPause() },
                        onNext = { playback.skipToNext() },
                        onExpand = { showNowPlayingSheet = true },
                    )
                    NavigationBar {
                        Destination.entries.forEach { destination ->
                            NavigationBarItem(
                                selected = currentRoute == destination.route,
                                onClick = {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(destination.icon, contentDescription = destination.label) },
                                label = { Text(destination.label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Destination.HOME.route,
                modifier = Modifier.padding(innerPadding),
            ) {
                composable(Destination.HOME.route) {
                    HomeScreen(
                        repository = repository,
                        recentTracks = recentTracks,
                        offlineReadyCount = offlineReadyCount,
                        onStartOfflineShuffle = { playback.startOfflineFlow() },
                        onTrackClick = { track -> playback.playTrack(track) },
                    )
                }
                composable(Destination.SEARCH.route) {
                    SearchScreen(
                        repository = repository,
                        downloadProgress = downloadProgress,
                        downloadedTrackIds = downloadedTrackIds,
                        onTrackClick = { track -> playback.playTrack(track) },
                        onDownloadTrack = { track -> downloadManager.enqueueTrack(track) },
                    )
                }
                composable(Destination.LIBRARY.route) {
                    LibraryScreen(
                        tracks = allTracks,
                        playlists = playlists,
                        downloadProgress = downloadProgress,
                        localScanSummary = localScanSummary,
                        onTrackClick = { track -> playback.playTrack(track, allTracks) },
                        onDownloadTrack = { track -> downloadManager.enqueueTrack(track) },
                        onScanLocalMusic = { requestScanLocalMusic() },
                        onCreatePlaylist = { name ->
                            scope.launch { repository.createPlaylist(name) }
                        },
                        onOpenSpotifyImport = { showSpotifyImportSheet = true },
                        onOpenPlaylist = { playlist -> openedPlaylist = playlist },
                        onDownloadPlaylist = { playlist ->
                            scope.launch {
                                val tracks = repository.getPlaylistTracksSnapshot(playlist.id)
                                downloadManager.enqueuePlaylist(tracks, playlist.name, playlist.id)
                            }
                        },
                    )
                }
                composable(Destination.SETTINGS.route) {
                    SettingsScreen(
                        prefs = prefs,
                        tempCacheUsedBytes = tempCacheUsedBytes,
                        discoveredLocalFolders = localScanSummary.discoveredFolders,
                        onClearTempCache = {
                            scope.launch {
                                container.tempCacheManager.clearAllTemp()
                                snackbarHostState.showSnackbar("Temp cache cleared.")
                            }
                        },
                        onScanLocalMusic = { requestScanLocalMusic() },
                        onToggleExcludedFolder = { folder ->
                            scope.launch {
                                container.preferencesRepository.toggleExcludedLocalFolder(folder)
                                localScanner.scanDeviceAudio()
                            }
                        },
                        onExportBackup = { exportBackupLauncher.launch("dont-listen-u-feel-backup.json") },
                        onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain")) },
                        onThemeModeChange = { mode ->
                            scope.launch { container.preferencesRepository.setThemeMode(mode) }
                        },
                        onAmoledBlackChange = { enabled ->
                            scope.launch { container.preferencesRepository.setAmoledBlack(enabled) }
                        },
                        onTempCacheCapMbChange = { capMb ->
                            scope.launch {
                                container.preferencesRepository.setTempCacheCapMb(capMb)
                                container.tempCacheManager.enforceCap(playbackState.currentTrack?.id)
                            }
                        },
                        onClearTempOnExitChange = { enabled ->
                            scope.launch { container.preferencesRepository.setClearTempOnExit(enabled) }
                        },
                        onIncludeLocalOfflineChange = { enabled ->
                            scope.launch { container.preferencesRepository.setIncludeLocalInOfflineShuffle(enabled) }
                        },
                        onExcludeShortClipsChange = { enabled ->
                            scope.launch {
                                container.preferencesRepository.setExcludeShortLocalClips(enabled)
                                localScanner.scanDeviceAudio()
                            }
                        },
                    )
                }
            }
        }

        if (showNowPlayingSheet) {
            NowPlayingSheet(
                state = playbackState,
                effectsState = effectsState,
                onDismiss = { showNowPlayingSheet = false },
                onTogglePlay = { playback.togglePlayPause() },
                onPrevious = { playback.skipToPrevious() },
                onNext = { playback.skipToNext() },
                onSeek = { fraction -> playback.seekToFraction(fraction) },
                onToggleShuffle = { playback.toggleShuffle() },
                onCycleRepeat = { playback.cycleRepeatMode() },
                onPlaybackSpeedChange = { speed -> playback.setPlaybackSpeed(speed) },
                onSleepTimerMinutes = { mins -> playback.setSleepTimerMinutes(mins) },
                onSleepEndOfTrack = { enabled -> playback.setSleepAtEndOfTrack(enabled) },
                onSelectQueueIndex = { idx -> playback.skipToQueueIndex(idx) },
                onMoveQueueItem = { from, to -> playback.moveQueueItem(from, to) },
                onRemoveQueueItem = { idx -> playback.removeQueueItem(idx) },
                onEqToggle = { enabled -> playback.audioEffectsController.setEnabled(enabled) },
                onEqBandChange = { band, level -> playback.audioEffectsController.setBandLevel(band, level) },
                onEqPresetSelect = { idx -> playback.audioEffectsController.applyPreset(idx) },
                onBassBoostChange = { strength -> playback.audioEffectsController.setBassBoost(strength) },
                downloadProgress = downloadProgress,
                isCurrentTrackDownloaded = playbackState.currentTrack?.id?.let { it in downloadedTrackIds } == true,
                onDownloadClick = {
                    val current = playbackState.currentTrack ?: return@NowPlayingSheet
                    downloadManager.enqueueTrack(current)
                },
                onLyricsClick = { showLyricsSheet = true },
            )
        }

        if (showLyricsSheet) {
            playbackState.currentTrack?.let { current ->
                LyricsSheet(
                    track = current,
                    positionMs = playbackState.positionMs,
                    lyricsRepository = container.lyricsRepository,
                    onSeekToMs = { ms -> playback.seekToMs(ms) },
                    onDismiss = { showLyricsSheet = false },
                )
            }
        }

        if (showSpotifyImportSheet) {
            SpotifyImportSheet(
                importer = container.spotifyPlaylistImporter,
                onDismiss = { showSpotifyImportSheet = false },
                onPlaylistSaved = { name, tracks, downloadAll ->
                    showSpotifyImportSheet = false
                    if (downloadAll && tracks.isNotEmpty()) {
                        downloadManager.enqueuePlaylist(tracks, name)
                    }
                    scope.launch {
                        snackbarHostState.showSnackbar("Imported \"$name\" (${tracks.size} tracks).")
                    }
                },
            )
        }

        openedPlaylist?.let { playlist ->
            val playlistTracks by repository.observePlaylistTracks(playlist.id)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            PlaylistDetailSheet(
                playlistName = playlist.name,
                tracks = playlistTracks,
                downloadProgress = downloadProgress,
                onDismiss = { openedPlaylist = null },
                onPlayAll = {
                    playlistTracks.firstOrNull()?.let { first ->
                        playback.playTrack(first, playlistTracks)
                    }
                    openedPlaylist = null
                },
                onDownloadAll = {
                    downloadManager.enqueuePlaylist(playlistTracks, playlist.name, playlist.id)
                },
                onCancelDownloads = {
                    downloadManager.cancelAll()
                },
                onDownloadTrack = { track ->
                    downloadManager.enqueueTrack(track)
                },
                onTrackClick = { track ->
                    playback.playTrack(track, playlistTracks)
                    openedPlaylist = null
                },
            )
        }
    }
}
