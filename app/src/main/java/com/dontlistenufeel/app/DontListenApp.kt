package com.dontlistenufeel.app

import android.app.Application
import com.dontlistenufeel.app.di.AppContainer

class DontListenApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
