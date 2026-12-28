package com.smarthome.app.di

import android.content.Context
import com.smarthome.app.data.api.Esp32RestClient
import com.smarthome.app.data.local.PreferencesDataStore
import com.smarthome.app.data.mock.MockSmartRoomSource
import com.smarthome.app.data.network.Esp32ApWifiConnector
import com.smarthome.app.data.network.MdnsDiscovery
import com.smarthome.app.data.notifications.SmartRoomNotifier
import com.smarthome.app.data.repository.SmartRoomRepositoryImpl

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val notifier = SmartRoomNotifier(appContext).also { it.ensureChannel() }
    val preferencesDataStore = PreferencesDataStore(appContext)
    val restClient = Esp32RestClient()
    val mdnsDiscovery = MdnsDiscovery(appContext)
    val apWifiConnector = Esp32ApWifiConnector(appContext)
    val mockSource = MockSmartRoomSource()
    val repository = SmartRoomRepositoryImpl(
        restClient = restClient,
        preferencesDataStore = preferencesDataStore,
        mockSource = mockSource,
        mdnsDiscovery = mdnsDiscovery,
        apWifiConnector = apWifiConnector,
        notifier = notifier
    )
}
