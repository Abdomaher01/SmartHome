package com.smarthome.app

import android.app.Application
import com.smarthome.app.di.AppContainer

class SmartRoomApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.repository.start()
    }
}
