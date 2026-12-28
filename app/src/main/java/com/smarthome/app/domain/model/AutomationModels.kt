package com.smarthome.app.domain.model

enum class AutomationTriggerType(
    val wire: String,
    val label: String,
    val needsThreshold: Boolean = false,
    val needsDuration: Boolean = false,
    val needsHysteresis: Boolean = false
) {
    MOTION_DETECTED("motion_detected", "Motion detected"),
    NO_MOTION_DURATION("no_motion_duration", "No motion for duration", needsDuration = true),
    TEMPERATURE_ABOVE("temperature_above", "Temperature exceeds threshold", needsThreshold = true, needsHysteresis = true),
    TEMPERATURE_BELOW_SAFE("temperature_below_safe", "Temp returns to safe range", needsThreshold = true, needsHysteresis = true),
    HUMIDITY_ABOVE("humidity_above", "Humidity exceeds threshold", needsThreshold = true);

    companion object {
        fun fromWire(value: String?): AutomationTriggerType =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: MOTION_DETECTED
    }
}

enum class AutomationActionType(val wire: String, val label: String, val targetDevice: String?) {
    LIGHT_ON("light_on", "Turn Light ON", "light"),
    LIGHT_OFF("light_off", "Turn Light OFF", "light"),
    FAN_ON("fan_on", "Turn Fan ON", "fan"),
    FAN_OFF("fan_off", "Turn Fan OFF", "fan"),
    BUZZER_ALERT("buzzer_alert", "Activate Buzzer", "buzzer"),
    BUZZER_STOP("buzzer_stop", "Stop Temp Alert", "buzzer"),
    OLED_WAKE("oled_wake", "Wake OLED Display", "oled"),
    PHONE_NOTIFICATION("phone_notification", "Send Phone Notification", null);

    companion object {
        fun fromWire(value: String?): AutomationActionType = when (value?.lowercase()) {
            "relay_on", "light_on" -> LIGHT_ON
            "relay_off", "light_off" -> LIGHT_OFF
            "fan_on" -> FAN_ON
            "fan_off" -> FAN_OFF
            "buzzer_alert" -> BUZZER_ALERT
            "buzzer_stop" -> BUZZER_STOP
            "oled_wake" -> OLED_WAKE
            "phone_notification" -> PHONE_NOTIFICATION
            else -> LIGHT_ON
        }
    }
}

/**
 * Clearly distinguishes where an automation rule actually runs.
 * Android-only notification rules MUST NEVER be labeled as ESP32-local.
 */
enum class ExecutionLocation(val wire: String, val label: String, val badgeText: String) {
    ESP32("esp32", "Runs on ESP32 (local)", "Runs on ESP32"),
    ANDROID_APP("android_app", "Runs on Android (app/notifications)", "Runs on Android"),
    CLOUD("cloud", "Requires internet/cloud", "Requires Cloud");

    companion object {
        fun fromWire(value: String?): ExecutionLocation = when (value?.lowercase()) {
            "android_app", "android" -> ANDROID_APP
            "cloud" -> CLOUD
            else -> ESP32
        }
    }
}

/**
 * Configurable policy preventing automation rules from unexpectedly overriding
 * manual commands from the Android app or physical wall switch.
 */
data class ManualOverridePolicy(
    /** Minutes to hold off automation for a device after a manual change (0 disables override). */
    val overrideDurationMinutes: Int = 15,
    val respectAppCommands: Boolean = true,
    val respectWallSwitch: Boolean = true,
    /** Minimum cooldown between consecutive automated switches on the same relay (anti-flap). */
    val minSwitchIntervalSeconds: Int = 10
) {
    val overrideDurationMillis: Long get() = overrideDurationMinutes * 60_000L
    val minSwitchIntervalMillis: Long get() = minSwitchIntervalSeconds * 1_000L
}

data class AutomationRule(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val triggerType: AutomationTriggerType,
    /** Threshold in °C or %RH depending on triggerType. */
    val thresholdValue: Double? = null,
    /** Hysteresis band in °C so temperature buzzer alerts do not flap around the threshold. */
    val hysteresisC: Double? = null,
    /** Duration in seconds for NO_MOTION_DURATION. */
    val durationSeconds: Int? = null,
    val actionType: AutomationActionType,
    val execution: ExecutionLocation,
    /** Higher numbers win when two enabled rules conflict on the same device. */
    val priority: Int = 50,
    val lastTriggeredMillis: Long? = null,
    val lastActionSource: RelaySource? = null
) {
    fun summary(tempUnit: TemperatureUnit): String {
        val triggerText = when (triggerType) {
            AutomationTriggerType.MOTION_DETECTED -> "Motion detected"
            AutomationTriggerType.NO_MOTION_DURATION -> {
                val secs = durationSeconds ?: 0
                if (secs >= 60 && secs % 60 == 0) "No motion for ${secs / 60} min"
                else "No motion for ${secs}s"
            }
            AutomationTriggerType.TEMPERATURE_ABOVE -> {
                val t = thresholdValue ?: 32.0
                val hys = hysteresisC ?: 2.0
                "Temp > ${TemperatureFormatter.formatInteger(t, tempUnit)} (hys ${hys.toInt()}°C)"
            }
            AutomationTriggerType.TEMPERATURE_BELOW_SAFE -> {
                val t = (thresholdValue ?: 32.0) - (hysteresisC ?: 2.0)
                "Temp ≤ ${TemperatureFormatter.formatInteger(t, tempUnit)} (safe)"
            }
            AutomationTriggerType.HUMIDITY_ABOVE -> {
                val h = thresholdValue ?: 75.0
                "Humidity > ${h.toInt()}%"
            }
        }
        return "If $triggerText → ${actionType.label}"
    }
}
