package com.dontlistenufeel.app.di

import android.content.Context
import com.dontlistenufeel.app.data.backup.BackupManager
import com.dontlistenufeel.app.data.cache.TempCacheManager
import com.dontlistenufeel.app.data.cloud.AccountProfileManager
import com.dontlistenufeel.app.data.cloud.CloudApiClient
import com.dontlistenufeel.app.data.cloud.TasteEventPayload
import com.dontlistenufeel.app.data.download.DownloadManager
import com.dontlistenufeel.app.data.importer.SpotifyPlaylistImporter
import com.dontlistenufeel.app.data.importer.SpotifyPlaylistParser
import com.dontlistenufeel.app.data.local.AppDatabase
import com.dontlistenufeel.app.data.local.LocalMusicScanner
import com.dontlistenufeel.app.data.prefs.UserPreferencesRepository
import com.dontlistenufeel.app.data.remote.InnerTubeClient
import com.dontlistenufeel.app.data.remote.LrclibClient
import com.dontlistenufeel.app.data.remote.NewPipeFallbackResolver
import com.dontlistenufeel.app.data.remote.StreamResolver
import com.dontlistenufeel.app.data.repository.LyricsRepository
import com.dontlistenufeel.app.data.repository.MusicRepository
import com.dontlistenufeel.app.player.AudioEffectsController
import com.dontlistenufeel.app.player.ConnectivityMonitor
import com.dontlistenufeel.app.player.PlaybackController
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val trackDao by lazy { database.trackDao() }
    val playlistDao by lazy { database.playlistDao() }
    val historyDao by lazy { database.historyDao() }
    val lyricsDao by lazy { database.lyricsDao() }
    val searchHistoryDao by lazy { database.searchHistoryDao() }
    val followedArtistDao by lazy { database.followedArtistDao() }
    val likedTrackDao by lazy { database.likedTrackDao() }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val innerTubeClient: InnerTubeClient by lazy {
        InnerTubeClient(okHttpClient)
    }

    val newPipeFallbackResolver: NewPipeFallbackResolver by lazy {
        NewPipeFallbackResolver(okHttpClient)
    }

    val streamResolver: StreamResolver by lazy {
        StreamResolver(
            primary = innerTubeClient,
            fallback = newPipeFallbackResolver,
        )
    }

    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            trackDao = trackDao,
            playlistDao = playlistDao,
            historyDao = historyDao,
            searchHistoryDao = searchHistoryDao,
            followedArtistDao = followedArtistDao,
            likedTrackDao = likedTrackDao,
            innerTubeClient = innerTubeClient,
            streamResolver = streamResolver,
        )
    }

    val cloudApiClient: CloudApiClient by lazy {
        CloudApiClient(okHttpClient = okHttpClient)
    }

    val accountProfileManager: AccountProfileManager by lazy {
        AccountProfileManager(
            context = appContext,
            cloudApiClient = cloudApiClient,
            preferencesRepository = preferencesRepository,
            musicRepository = musicRepository,
        )
    }

    val tempCacheManager: TempCacheManager by lazy {
        TempCacheManager(
            context = appContext,
            okHttpClient = okHttpClient,
            trackDao = trackDao,
            preferencesRepository = preferencesRepository,
        )
    }

    val downloadManager: DownloadManager by lazy {
        DownloadManager(
            context = appContext,
            trackDao = trackDao,
            tempCacheManager = tempCacheManager,
            streamResolver = streamResolver,
        )
    }

    val localMusicScanner: LocalMusicScanner by lazy {
        LocalMusicScanner(
            context = appContext,
            trackDao = trackDao,
            preferencesRepository = preferencesRepository,
        )
    }

    val spotifyPlaylistParser: SpotifyPlaylistParser by lazy {
        SpotifyPlaylistParser(okHttpClient)
    }

    val spotifyPlaylistImporter: SpotifyPlaylistImporter by lazy {
        SpotifyPlaylistImporter(
            parser = spotifyPlaylistParser,
            repository = musicRepository,
        )
    }

    val lrclibClient: LrclibClient by lazy {
        LrclibClient(okHttpClient)
    }

    val lyricsRepository: LyricsRepository by lazy {
        LyricsRepository(
            lyricsDao = lyricsDao,
            lrclibClient = lrclibClient,
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            trackDao = trackDao,
            playlistDao = playlistDao,
            historyDao = historyDao,
            preferencesRepository = preferencesRepository,
        )
    }

    val connectivityMonitor: ConnectivityMonitor by lazy {
        ConnectivityMonitor(appContext)
    }

    val audioEffectsController: AudioEffectsController by lazy {
        AudioEffectsController()
    }

    val playbackController: PlaybackController by lazy {
        PlaybackController(
            context = appContext,
            okHttpClient = okHttpClient,
            trackDao = trackDao,
            repository = musicRepository,
            tempCacheManager = tempCacheManager,
            preferencesRepository = preferencesRepository,
            connectivityMonitor = connectivityMonitor,
            audioEffectsController = audioEffectsController,
        ).also { controller ->
            controller.onTasteSignal = { eventType, track, durationMs ->
                accountProfileManager.recordTasteSignal(
                    TasteEventPayload(
                        eventType = eventType,
                        artist = track.artist,
                        title = track.title,
                        artworkUrl = track.artworkUrl,
                        durationMs = durationMs,
                    )
                )
            }
        }
    }
}
