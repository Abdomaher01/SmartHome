package com.smarthome.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.smarthome.app.domain.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.smartRoomDataStore: DataStore<Preferences> by preferencesDataStore(name = "smartroom_prefs")

class PreferencesDataStore(private val context: Context) {

    private object Keys {
        val MOCK_MODE = booleanPreferencesKey("mock_mode_enabled")
        val CONNECTION_MODE = stringPreferencesKey("connection_mode")
        val ESP32_HOST = stringPreferencesKey("esp32_host")
        val ESP32_PORT = intPreferencesKey("esp32_port")
        val ESP32_AP_SSID = stringPreferencesKey("esp32_ap_ssid")
        val ESP32_AP_PASSWORD = stringPreferencesKey("esp32_ap_password")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val TEMP_UNIT = stringPreferencesKey("temperature_unit")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val MOTION_NOTIFICATIONS = booleanPreferencesKey("motion_notifications")
        val THRESHOLD_NOTIFICATIONS = booleanPreferencesKey("threshold_notifications")
        val CONNECTION_ERROR_NOTIFICATIONS = booleanPreferencesKey("connection_error_notifications")
        val LIGHT_NAME = stringPreferencesKey("relay_name")
        val LIGHT_ICON = stringPreferencesKey("relay_icon")
        val FAN_NAME = stringPreferencesKey("fan_name")
        val FAN_ICON = stringPreferencesKey("fan_icon")
        val PIR_NAME = stringPreferencesKey("pir_name")
        val DHT11_NAME = stringPreferencesKey("dht11_name")
        val OLED_NAME = stringPreferencesKey("oled_name")
        val BUZZER_NAME = stringPreferencesKey("buzzer_name")
        val OVERRIDE_MINUTES = intPreferencesKey("override_minutes")
        val OVERRIDE_RESPECT_APP = booleanPreferencesKey("override_respect_app")
        val OVERRIDE_RESPECT_WALL = booleanPreferencesKey("override_respect_wall")
        val MIN_SWITCH_INTERVAL = intPreferencesKey("min_switch_interval_sec")
        val SHOW_CONNECTION = booleanPreferencesKey("card_connection")
        val SHOW_TEMP = booleanPreferencesKey("card_temp")
        val SHOW_HUMIDITY = booleanPreferencesKey("card_humidity")
        val SHOW_MOTION = booleanPreferencesKey("card_motion")
        val SHOW_LIGHT = booleanPreferencesKey("card_relay")
        val SHOW_FAN = booleanPreferencesKey("card_fan")
        val SHOW_OLED = booleanPreferencesKey("card_oled")
        val SHOW_BUZZER = booleanPreferencesKey("card_buzzer")
        val SHOW_QUICK = booleanPreferencesKey("card_quick")
    }

    val preferencesFlow: Flow<AppPreferences> = context.smartRoomDataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { p ->
            AppPreferences(
                mockModeEnabled = p[Keys.MOCK_MODE] ?: true,
                connectionMode = p[Keys.CONNECTION_MODE]?.let { name ->
                    ConnectionMode.entries.firstOrNull { it.name == name }
                } ?: ConnectionMode.SAME_ROUTER,
                esp32Host = p[Keys.ESP32_HOST] ?: "smartroom.local",
                esp32Port = p[Keys.ESP32_PORT] ?: 80,
                esp32ApSsid = p[Keys.ESP32_AP_SSID] ?: "SmartRoom-ESP32",
                esp32ApPassword = p[Keys.ESP32_AP_PASSWORD] ?: "",
                autoReconnect = p[Keys.AUTO_RECONNECT] ?: true,
                temperatureUnit = p[Keys.TEMP_UNIT]?.let { name ->
                    TemperatureUnit.entries.firstOrNull { it.name == name }
                } ?: TemperatureUnit.CELSIUS,
                themeStyle = p[Keys.THEME_STYLE]?.let { name ->
                    AppThemeStyle.entries.firstOrNull { it.name == name }
                } ?: AppThemeStyle.CYBER_NAVY,
                notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
                motionNotificationsEnabled = p[Keys.MOTION_NOTIFICATIONS] ?: true,
                thresholdNotificationsEnabled = p[Keys.THRESHOLD_NOTIFICATIONS] ?: true,
                connectionErrorNotificationsEnabled = p[Keys.CONNECTION_ERROR_NOTIFICATIONS] ?: true,
                lightName = p[Keys.LIGHT_NAME] ?: "Room Light",
                lightIconKey = p[Keys.LIGHT_ICON] ?: DeviceIconOption.LIGHT.key,
                fanName = p[Keys.FAN_NAME] ?: "Ceiling Fan",
                fanIconKey = p[Keys.FAN_ICON] ?: DeviceIconOption.FAN.key,
                pirName = p[Keys.PIR_NAME] ?: "PIR Motion",
                dht11Name = p[Keys.DHT11_NAME] ?: "DHT11 Climate",
                oledName = p[Keys.OLED_NAME] ?: "OLED Display",
                buzzerName = p[Keys.BUZZER_NAME] ?: "Smart Buzzer",
                manualOverridePolicy = ManualOverridePolicy(
                    overrideDurationMinutes = p[Keys.OVERRIDE_MINUTES] ?: 15,
                    respectAppCommands = p[Keys.OVERRIDE_RESPECT_APP] ?: true,
                    respectWallSwitch = p[Keys.OVERRIDE_RESPECT_WALL] ?: true,
                    minSwitchIntervalSeconds = p[Keys.MIN_SWITCH_INTERVAL] ?: 10
                ),
                cardVisibility = DashboardCardVisibility(
                    showConnectionDetails = p[Keys.SHOW_CONNECTION] ?: true,
                    showTemperature = p[Keys.SHOW_TEMP] ?: true,
                    showHumidity = p[Keys.SHOW_HUMIDITY] ?: true,
                    showMotion = p[Keys.SHOW_MOTION] ?: true,
                    showLight = p[Keys.SHOW_LIGHT] ?: true,
                    showFan = p[Keys.SHOW_FAN] ?: true,
                    showOled = p[Keys.SHOW_OLED] ?: true,
                    showBuzzer = p[Keys.SHOW_BUZZER] ?: true,
                    showQuickControls = p[Keys.SHOW_QUICK] ?: true
                )
            )
        }

    suspend fun save(prefs: AppPreferences) {
        context.smartRoomDataStore.edit { p ->
            p[Keys.MOCK_MODE] = prefs.mockModeEnabled
            p[Keys.CONNECTION_MODE] = prefs.connectionMode.name
            p[Keys.ESP32_HOST] = prefs.esp32Host
            p[Keys.ESP32_PORT] = prefs.esp32Port
            p[Keys.ESP32_AP_SSID] = prefs.esp32ApSsid
            p[Keys.ESP32_AP_PASSWORD] = prefs.esp32ApPassword
            p[Keys.AUTO_RECONNECT] = prefs.autoReconnect
            p[Keys.TEMP_UNIT] = prefs.temperatureUnit.name
            p[Keys.THEME_STYLE] = prefs.themeStyle.name
            p[Keys.NOTIFICATIONS_ENABLED] = prefs.notificationsEnabled
            p[Keys.MOTION_NOTIFICATIONS] = prefs.motionNotificationsEnabled
            p[Keys.THRESHOLD_NOTIFICATIONS] = prefs.thresholdNotificationsEnabled
            p[Keys.CONNECTION_ERROR_NOTIFICATIONS] = prefs.connectionErrorNotificationsEnabled
            p[Keys.LIGHT_NAME] = prefs.lightName
            p[Keys.LIGHT_ICON] = prefs.lightIconKey
            p[Keys.FAN_NAME] = prefs.fanName
            p[Keys.FAN_ICON] = prefs.fanIconKey
            p[Keys.PIR_NAME] = prefs.pirName
            p[Keys.DHT11_NAME] = prefs.dht11Name
            p[Keys.OLED_NAME] = prefs.oledName
            p[Keys.BUZZER_NAME] = prefs.buzzerName
            p[Keys.OVERRIDE_MINUTES] = prefs.manualOverridePolicy.overrideDurationMinutes
            p[Keys.OVERRIDE_RESPECT_APP] = prefs.manualOverridePolicy.respectAppCommands
            p[Keys.OVERRIDE_RESPECT_WALL] = prefs.manualOverridePolicy.respectWallSwitch
            p[Keys.MIN_SWITCH_INTERVAL] = prefs.manualOverridePolicy.minSwitchIntervalSeconds
            p[Keys.SHOW_CONNECTION] = prefs.cardVisibility.showConnectionDetails
            p[Keys.SHOW_TEMP] = prefs.cardVisibility.showTemperature
            p[Keys.SHOW_HUMIDITY] = prefs.cardVisibility.showHumidity
            p[Keys.SHOW_MOTION] = prefs.cardVisibility.showMotion
            p[Keys.SHOW_LIGHT] = prefs.cardVisibility.showLight
            p[Keys.SHOW_FAN] = prefs.cardVisibility.showFan
            p[Keys.SHOW_OLED] = prefs.cardVisibility.showOled
            p[Keys.SHOW_BUZZER] = prefs.cardVisibility.showBuzzer
            p[Keys.SHOW_QUICK] = prefs.cardVisibility.showQuickControls
        }
    }
}
