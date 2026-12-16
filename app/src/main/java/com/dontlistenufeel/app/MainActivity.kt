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
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.prefs.UserPreferences
import com.dontlistenufeel.app.di.AppContainer
import com.dontlistenufeel.app.ui.components.MiniPlayerBar
import com.dontlistenufeel.app.ui.components.NowPlayingSheet
import com.dontlistenufeel.app.ui.components.NowPlayingUiState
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
    val prefs by container.preferencesRepository.preferences
        .collectAsStateWithLifecycle(initialValue = UserPreferences())
    val allTracks by repository.observeAllTracks()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val recentTracks by repository.observeRecentlyPlayed()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by repository.observePlaylistSummaries()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // shortcut: UI-only playback preview until Phase 3 wires Media3 MediaSessionService + temp cache
    var nowPlaying by remember { mutableStateOf(NowPlayingUiState()) }
    var showNowPlayingSheet by remember { mutableStateOf(false) }

    val offlineReadyCount = remember(allTracks) { allTracks.count { it.isPlayableOffline } }

    fun selectTrack(track: TrackEntity, badgeOverride: String? = null) {
        nowPlaying = NowPlayingUiState(
            title = track.title,
            artist = track.artist,
            artworkUrl = track.artworkUrl,
            isPlaying = true,
            statusBadge = badgeOverride ?: if (track.isPlayableOffline) "Offline Ready" else "Streaming",
            durationLabel = track.formattedDuration(),
        )
        scope.launch { repository.recordPlay(track) }
    }

    DontListenTheme(
        themeMode = prefs.themeMode,
        amoledBlack = prefs.amoledBlack,
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                Column {
                    MiniPlayerBar(
                        state = nowPlaying,
                        onTogglePlay = { nowPlaying = nowPlaying.copy(isPlaying = !nowPlaying.isPlaying) },
                        onNext = {},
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
                        onStartOfflineShuffle = {
                            val candidate = allTracks.filter { it.isPlayableOffline }.randomOrNull()
                                ?: return@HomeScreen
                            selectTrack(candidate, badgeOverride = "Offline · Cached vibe")
                        },
                        onTrackClick = { track -> selectTrack(track) },
                    )
                }
                composable(Destination.SEARCH.route) {
                    SearchScreen(
                        repository = repository,
                        onTrackClick = { track -> selectTrack(track) },
                    )
                }
                composable(Destination.LIBRARY.route) {
                    LibraryScreen(
                        tracks = allTracks,
                        playlists = playlists,
                        onTrackClick = { track -> selectTrack(track) },
                        onCreatePlaylist = { name ->
                            scope.launch { repository.createPlaylist(name) }
                        },
                    )
                }
                composable(Destination.SETTINGS.route) {
                    SettingsScreen(
                        prefs = prefs,
                        onThemeModeChange = { mode ->
                            scope.launch { container.preferencesRepository.setThemeMode(mode) }
                        },
                        onAmoledBlackChange = { enabled ->
                            scope.launch { container.preferencesRepository.setAmoledBlack(enabled) }
                        },
                        onTempCacheCapMbChange = { capMb ->
                            scope.launch { container.preferencesRepository.setTempCacheCapMb(capMb) }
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
                state = nowPlaying,
                onDismiss = { showNowPlayingSheet = false },
                onTogglePlay = { nowPlaying = nowPlaying.copy(isPlaying = !nowPlaying.isPlaying) },
                onSeek = { progress -> nowPlaying = nowPlaying.copy(progress = progress) },
            )
        }
    }
}
