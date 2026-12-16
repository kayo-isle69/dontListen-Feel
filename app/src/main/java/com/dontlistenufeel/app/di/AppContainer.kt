package com.dontlistenufeel.app.di

import android.content.Context
import com.dontlistenufeel.app.data.local.AppDatabase
import com.dontlistenufeel.app.data.prefs.UserPreferencesRepository
import com.dontlistenufeel.app.data.remote.InnerTubeClient
import com.dontlistenufeel.app.data.remote.NewPipeFallbackResolver
import com.dontlistenufeel.app.data.remote.StreamResolver
import com.dontlistenufeel.app.data.repository.MusicRepository
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val trackDao by lazy { database.trackDao() }
    val playlistDao by lazy { database.playlistDao() }
    val historyDao by lazy { database.historyDao() }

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
            innerTubeClient = innerTubeClient,
            streamResolver = streamResolver,
        )
    }
}
