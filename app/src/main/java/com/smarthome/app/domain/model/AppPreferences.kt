package com.smarthome.app.domain.model

import kotlin.math.roundToInt

enum class TemperatureUnit(val symbol: String, val label: String) {
    CELSIUS("°C", "Celsius (°C)"),
    FAHRENHEIT("°F", "Fahrenheit (°F)")
}

enum class AppThemeStyle(val label: String, val description: String) {
    CYBER_NAVY("Cyber Navy", "Deep navy with neon cyan & electric blue"),
    VOID_OLED("Void Black", "Pure black AMOLED background with cyan accents"),
    VIOLET_PULSE("Violet Pulse", "Deep indigo with subtle purple & electric blue")
}

object TemperatureFormatter {
    fun convert(tempC: Double, unit: TemperatureUnit): Double = when (unit) {
        TemperatureUnit.CELSIUS -> tempC
        TemperatureUnit.FAHRENHEIT -> (tempC * 9.0 / 5.0) + 32.0
    }

    /**
     * DHT11 has 1°C resolution. We round to whole degrees rather than fabricating fake decimals.
     */
    fun formatInteger(tempC: Double?, unit: TemperatureUnit): String {
        if (tempC == null) return "--"
        val converted = convert(tempC, unit).roundToInt()
        return "$converted${unit.symbol}"
    }

    fun formatHumidity(humidityPct: Double?): String {
        if (humidityPct == null) return "--"
        return "${humidityPct.roundToInt()}%"
    }
}

data class DashboardCardVisibility(
    val showConnectionDetails: Boolean = true,
    val showTemperature: Boolean = true,
    val showHumidity: Boolean = true,
    val showMotion: Boolean = true,
    val showLight: Boolean = true,
    val showFan: Boolean = true,
    val showOled: Boolean = true,
    val showBuzzer: Boolean = true,
    val showQuickControls: Boolean = true
)

data class AppPreferences(
    val mockModeEnabled: Boolean = true,
    val connectionMode: ConnectionMode = ConnectionMode.SAME_ROUTER,
    val esp32Host: String = "smartroom.local",
    val esp32Port: Int = 80,
    val esp32ApSsid: String = "SmartRoom-ESP32",
    val esp32ApPassword: String = "",
    val autoReconnect: Boolean = true,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val themeStyle: AppThemeStyle = AppThemeStyle.CYBER_NAVY,
    val notificationsEnabled: Boolean = true,
    val motionNotificationsEnabled: Boolean = true,
    val thresholdNotificationsEnabled: Boolean = true,
    val connectionErrorNotificationsEnabled: Boolean = true,
    val lightName: String = "Room Light",
    val lightIconKey: String = DeviceIconOption.LIGHT.key,
    val fanName: String = "Ceiling Fan",
    val fanIconKey: String = DeviceIconOption.FAN.key,
    val pirName: String = "PIR Motion",
    val dht11Name: String = "DHT11 Climate",
    val oledName: String = "OLED Display",
    val buzzerName: String = "Smart Buzzer",
    val manualOverridePolicy: ManualOverridePolicy = ManualOverridePolicy(),
    val cardVisibility: DashboardCardVisibility = DashboardCardVisibility()
)
