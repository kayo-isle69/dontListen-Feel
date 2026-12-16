package com.dontlistenufeel.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dontlistenufeel.app.data.prefs.UserPreferences
import com.dontlistenufeel.app.di.AppContainer
import com.dontlistenufeel.app.ui.components.MiniPlayerBar
import com.dontlistenufeel.app.ui.components.NowPlayingSheet
import com.dontlistenufeel.app.ui.components.OfflineStatusPill
import com.dontlistenufeel.app.ui.navigation.Destination
import com.dontlistenufeel.app.ui.screens.HomeScreen
import com.dontlistenufeel.app.ui.screens.LibraryScreen
import com.dontlistenufeel.app.ui.screens.SearchScreen
import com.dontlistenufeel.app.ui.screens.SettingsScreen
import com.dontlistenufeel.app.ui.theme.DontListenTheme
import kotlinx.coroutines.launch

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
    val repository = container.musicRepository
    val playback = container.playbackController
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

    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var showNowPlayingSheet by remember { mutableStateOf(false) }

    val offlineReadyCount = remember(allTracks) { allTracks.count { it.isPlayableOffline } }

    DontListenTheme(
        themeMode = prefs.themeMode,
        amoledBlack = prefs.amoledBlack,
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                Column {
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
                        onTrackClick = { track -> playback.playTrack(track) },
                    )
                }
                composable(Destination.LIBRARY.route) {
                    LibraryScreen(
                        tracks = allTracks,
                        playlists = playlists,
                        onTrackClick = { track -> playback.playTrack(track, allTracks) },
                        onCreatePlaylist = { name ->
                            scope.launch { repository.createPlaylist(name) }
                        },
                    )
                }
                composable(Destination.SETTINGS.route) {
                    SettingsScreen(
                        prefs = prefs,
                        tempCacheUsedBytes = tempCacheUsedBytes,
                        onClearTempCache = {
                            scope.launch { container.tempCacheManager.clearAllTemp() }
                        },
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
                            scope.launch { container.preferencesRepository.setExcludeShortLocalClips(enabled) }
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
            )
        }
    }
}
