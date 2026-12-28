package com.smarthome.app.domain.model

enum class DeviceType(val routeKey: String, val defaultName: String) {
    LIGHT("light", "Room Light"),
    FAN("fan", "Ceiling Fan"),
    PIR("pir", "PIR Motion"),
    OLED("oled", "OLED Display"),
    DHT11("dht11", "DHT11 Climate"),
    BUZZER("buzzer", "Smart Buzzer");

    companion object {
        fun fromRouteKey(key: String?): DeviceType = when (key?.lowercase()) {
            "light", "relay" -> LIGHT
            "fan" -> FAN
            "pir" -> PIR
            "oled" -> OLED
            "dht11" -> DHT11
            "buzzer" -> BUZZER
            else -> LIGHT
        }
    }
}

/**
 * Explicit badge state used everywhere so we never show ON when disconnected or unknown.
 */
enum class DeviceDisplayState(val label: String) {
    ON("ON"),
    OFF("OFF"),
    PENDING("SYNC…"),
    DISCONNECTED("DISCONNECTED"),
    UNKNOWN("UNKNOWN");

    companion object {
        fun resolve(
            isConnected: Boolean,
            isPending: Boolean,
            isOn: Boolean?
        ): DeviceDisplayState = when {
            !isConnected -> DISCONNECTED
            isPending -> PENDING
            isOn == true -> ON
            isOn == false -> OFF
            else -> UNKNOWN
        }
    }
}

enum class DeviceIconOption(val key: String, val label: String) {
    POWER("power", "Power"),
    LIGHT("light", "Lamp"),
    FAN("fan", "Fan"),
    OUTLET("outlet", "Outlet"),
    BED("bed", "Room"),
    BOLT("bolt", "Bolt");

    companion object {
        fun fromKey(key: String): DeviceIconOption =
            entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

enum class RelaySource(val label: String) {
    APP("Android App"),
    WALL_SWITCH("Physical Wall Switch"),
    AUTOMATION("ESP32 Automation"),
    TIMER("Auto-Off Timer"),
    BOOT("Boot State"),
    UNKNOWN("Unknown");

    val isManual: Boolean
        get() = this == APP || this == WALL_SWITCH

    companion object {
        fun fromWire(value: String?): RelaySource = when (value?.lowercase()) {
            "app", "android_app" -> APP
            "wall_switch" -> WALL_SWITCH
            "automation" -> AUTOMATION
            "timer" -> TIMER
            "boot" -> BOOT
            else -> UNKNOWN
        }
    }
}

/**
 * Room Light output controlled by the ESP32 relay.
 */
data class RelayState(
    val isOn: Boolean? = null,
    val source: RelaySource = RelaySource.UNKNOWN,
    val autoOffSeconds: Int = 0,
    val remainingAutoOffSeconds: Int = 0,
    val lastChangedMillis: Long? = null,
    val manualOverrideUntilMillis: Long? = null,
    val isPending: Boolean = false,
    val lastError: String? = null
)

/**
 * Toshiba ceiling fan ON/OFF control ONLY.
 * Hardware note: the existing 5-speed rotary regulator remains responsible for fan speed.
 * Requires an appropriately rated motor-compatible relay or contactor (never assume a light relay is suitable).
 */
data class FanState(
    val isOn: Boolean? = null,
    val source: RelaySource = RelaySource.UNKNOWN,
    val autoOffSeconds: Int = 0,
    val remainingAutoOffSeconds: Int = 0,
    val lastChangedMillis: Long? = null,
    val manualOverrideUntilMillis: Long? = null,
    val isPending: Boolean = false,
    val lastError: String? = null
) {
    companion object {
        const val SPEED_REGULATOR_NOTE =
            "ON/OFF only — your Toshiba 5-speed rotary regulator controls fan speed."
        const val MOTOR_RELAY_WARNING =
            "Must use a motor-rated relay or contactor, not a standard light relay."
    }
}

enum class SensorHealth(val label: String) {
    OK("OK"),
    STALE("Stale"),
    ERROR("Fault"),
    UNAVAILABLE("Disconnected");

    companion object {
        fun fromWire(value: String?): SensorHealth = when (value?.lowercase()) {
            "ok" -> OK
            "stale" -> STALE
            "error", "fault" -> ERROR
            else -> UNAVAILABLE
        }
    }
}

data class PirState(
    val motionDetected: Boolean? = null,
    val enabled: Boolean = true,
    val status: SensorHealth = SensorHealth.UNAVAILABLE,
    val cooldownSeconds: Int = 15,
    val automationEnabled: Boolean = true,
    val lastMotionMillis: Long? = null,
    val lastUpdatedMillis: Long? = null,
    val isPending: Boolean = false
)

enum class OledLayout(val wire: String, val label: String, val description: String) {
    SUMMARY("summary", "Summary", "Compact temp, humidity, motion & Wi-Fi"),
    ENVIRONMENT("environment", "Climate", "Large temperature & humidity readout"),
    STATUS("status", "System", "Light, fan, Wi-Fi RSSI & uptime"),
    CUSTOM_TEXT("custom_text", "Custom", "Displays your custom message");

    companion object {
        fun fromWire(value: String?): OledLayout =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: SUMMARY
    }
}

data class OledState(
    val enabled: Boolean? = null,
    val brightness: Int = 80,
    val timeoutSeconds: Int = 60,
    val layout: OledLayout = OledLayout.SUMMARY,
    val showTemperature: Boolean = true,
    val showHumidity: Boolean = true,
    val showMotion: Boolean = true,
    val showWifi: Boolean = true,
    val showTime: Boolean = false,
    val customText: String = "",
    val lastUpdatedMillis: Long? = null,
    val isPending: Boolean = false
)

data class Dht11State(
    val enabled: Boolean = true,
    val status: SensorHealth = SensorHealth.UNAVAILABLE,
    /** Integer °C reading from DHT11 (spec: 0–50°C, ±2°C accuracy, 1°C resolution). */
    val temperatureC: Double? = null,
    /** Integer %RH reading from DHT11 (spec: 20–90%RH, ±5%RH accuracy, 1%RH resolution). */
    val humidityPct: Double? = null,
    val highTempThresholdC: Double = 32.0,
    val highHumidityThresholdPct: Double = 75.0,
    val tempHysteresisC: Double = 2.0,
    val tempOffsetC: Double = 0.0,
    val humidityOffsetPct: Double = 0.0,
    val alertsEnabled: Boolean = true,
    val lastUpdatedMillis: Long? = null,
    val isPending: Boolean = false
) {
    companion object {
        const val TEMP_ACCURACY_LABEL = "±2°C accuracy • 1°C res • 0–50°C"
        const val HUMIDITY_ACCURACY_LABEL = "±5%RH accuracy • 1%RH res • 20–90%RH"
        const val TEMP_SPEC_SHORT = "DHT11 • ±2°C • 1°C res"
        const val HUMIDITY_SPEC_SHORT = "DHT11 • ±5%RH • 1%RH res"
        const val STALE_AFTER_MILLIS = 30_000L
    }
}

enum class BuzzerPattern(val wire: String, val label: String) {
    SINGLE_BEEP("single_beep", "Single Beep"),
    DOUBLE_BEEP("double_beep", "Double Beep"),
    TRIPLE_PULSE("triple_pulse", "Triple Pulse"),
    ALARM_SWEEP("alarm_sweep", "Alarm Sweep");

    companion object {
        fun fromWire(value: String?): BuzzerPattern =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: DOUBLE_BEEP
    }
}

enum class BuzzerTrigger(val wire: String, val label: String) {
    MOTION("motion", "Motion detected"),
    HIGH_TEMP("high_temp", "High temperature"),
    HIGH_HUMIDITY("high_humidity", "High humidity"),
    CONNECTION_ERROR("connection_error", "Connection error");

    companion object {
        fun fromWire(value: String?): BuzzerTrigger? =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) }
    }
}

data class BuzzerState(
    val enabled: Boolean? = null,
    val active: Boolean = false,
    val pattern: BuzzerPattern = BuzzerPattern.DOUBLE_BEEP,
    val durationMs: Int = 500,
    /** Nullable: only exposed when `HardwareCapabilities.buzzerVolume == SUPPORTED`. */
    val volume: Int? = null,
    val triggers: Set<BuzzerTrigger> = setOf(BuzzerTrigger.HIGH_TEMP),
    val tempAlertActive: Boolean = false,
    val lastUpdatedMillis: Long? = null,
    val isPending: Boolean = false
)
