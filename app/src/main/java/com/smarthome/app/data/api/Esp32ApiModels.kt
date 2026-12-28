package com.smarthome.app.data.api

import kotlinx.serialization.Serializable

/**
 * Wire DTOs matching `docs/ESP32_API.md` v1.1.0.
 * All capability booleans are nullable so unreported fields map to UNKNOWN rather than assumed true/false.
 */
@Serializable
data class ApiErrorDetail(
    val code: String = "INTERNAL_ERROR",
    val message: String = "Unknown ESP32 error",
    val field: String? = null
)

@Serializable
data class ApiErrorResponse(
    val ok: Boolean = false,
    val error: ApiErrorDetail? = null,
    val timestamp: Long? = null
)

@Serializable
data class CapabilitiesDto(
    val oledBrightness: Boolean? = null,
    val oledCustomText: Boolean? = null,
    val buzzerVolume: Boolean? = null,
    val rtcTime: Boolean? = null,
    val relayAutoOffTimer: Boolean? = null,
    val localAutomation: Boolean? = null,
    val dht11Calibration: Boolean? = null,
    val fanMotorRatedRelay: Boolean? = null,
    val maxAutomationRules: Int? = null
)

@Serializable
data class StatusResponseDto(
    val ok: Boolean = true,
    val deviceName: String = "SmartRoom-ESP32",
    val firmwareVersion: String = "unknown",
    val apiVersion: String = "1.1.0",
    val mode: String = "sta",
    val ip: String? = null,
    val ssid: String? = null,
    val rssi: Int? = null,
    val uptimeSeconds: Long? = null,
    val freeHeapBytes: Long? = null,
    val timestamp: Long? = null,
    val timeSynced: Boolean = false,
    val capabilities: CapabilitiesDto = CapabilitiesDto()
)

@Serializable
data class SensorsResponseDto(
    val ok: Boolean = true,
    val temperature: Double? = null,
    val humidity: Double? = null,
    val motion: Boolean? = null,
    val dhtStatus: String = "unavailable",
    val pirStatus: String = "unavailable",
    val dhtTempOffsetC: Double = 0.0,
    val dhtHumidityOffsetPct: Double = 0.0,
    val lastMotionTimestamp: Long? = null,
    val timestamp: Long? = null
)

@Serializable
data class RelayDto(
    val state: Boolean? = null,
    val source: String? = null,
    val autoOffSeconds: Int = 0,
    val remainingAutoOffSeconds: Int = 0,
    val lastChangedTimestamp: Long? = null,
    val manualOverrideUntilTimestamp: Long? = null
)

@Serializable
data class PirDto(
    val motion: Boolean? = null,
    val enabled: Boolean = true,
    val status: String = "unavailable",
    val cooldownSeconds: Int = 15,
    val automationEnabled: Boolean = true,
    val lastMotionTimestamp: Long? = null
)

@Serializable
data class OledDto(
    val enabled: Boolean? = null,
    val brightness: Int = 80,
    val timeoutSeconds: Int = 60,
    val layout: String = "summary",
    val showTemperature: Boolean = true,
    val showHumidity: Boolean = true,
    val showMotion: Boolean = true,
    val showWifi: Boolean = true,
    val showTime: Boolean = false,
    val customText: String = ""
)

@Serializable
data class Dht11Dto(
    val enabled: Boolean = true,
    val status: String = "unavailable",
    val temperature: Double? = null,
    val humidity: Double? = null,
    val highTempThresholdC: Double = 32.0,
    val highHumidityThresholdPct: Double = 75.0,
    val tempHysteresisC: Double = 2.0,
    val tempOffsetC: Double = 0.0,
    val humidityOffsetPct: Double = 0.0,
    val alertsEnabled: Boolean = true,
    val lastUpdatedTimestamp: Long? = null
)

@Serializable
data class BuzzerDto(
    val enabled: Boolean? = null,
    val active: Boolean = false,
    val tempAlertActive: Boolean = false,
    val pattern: String = "double_beep",
    val durationMs: Int = 500,
    val volume: Int? = null,
    val triggers: List<String> = listOf("high_temp")
)

@Serializable
data class ManualOverridePolicyDto(
    val overrideDurationMinutes: Int = 15,
    val respectAppCommands: Boolean = true,
    val respectWallSwitch: Boolean = true,
    val minSwitchIntervalSeconds: Int = 10
)

@Serializable
data class AutomationRuleDto(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val triggerType: String,
    val thresholdValue: Double? = null,
    val hysteresisC: Double? = null,
    val durationSeconds: Int? = null,
    val actionType: String,
    val execution: String = "esp32",
    val priority: Int = 50
)

@Serializable
data class DevicesResponseDto(
    val ok: Boolean = true,
    val timestamp: Long? = null,
    val relay: RelayDto = RelayDto(),
    val fan: RelayDto = RelayDto(),
    val pir: PirDto = PirDto(),
    val oled: OledDto = OledDto(),
    val dht11: Dht11Dto = Dht11Dto(),
    val buzzer: BuzzerDto = BuzzerDto(),
    val overridePolicy: ManualOverridePolicyDto? = null,
    val automation: List<AutomationRuleDto> = emptyList()
)

// --- Command Requests & Responses ---

@Serializable
data class RelayCommandRequest(
    val device: String = "light",
    val state: Boolean,
    val autoOffSeconds: Int? = null,
    val commandId: String? = null
)

@Serializable
data class RelayCommandResponse(
    val ok: Boolean = false,
    val device: String = "light",
    val state: Boolean? = null,
    val source: String? = null,
    val autoOffSeconds: Int? = null,
    val remainingAutoOffSeconds: Int? = null,
    val lastChangedTimestamp: Long? = null,
    val manualOverrideUntilTimestamp: Long? = null,
    val commandId: String? = null,
    val error: ApiErrorDetail? = null
)

@Serializable
data class OledCommandRequest(
    val device: String = "oled",
    val enabled: Boolean? = null,
    val brightness: Int? = null,
    val timeoutSeconds: Int? = null,
    val layout: String? = null,
    val showTemperature: Boolean? = null,
    val showHumidity: Boolean? = null,
    val showMotion: Boolean? = null,
    val showWifi: Boolean? = null,
    val showTime: Boolean? = null,
    val customText: String? = null,
    val commandId: String? = null
)

@Serializable
data class OledCommandResponse(
    val ok: Boolean = false,
    val device: String = "oled",
    val enabled: Boolean? = null,
    val brightness: Int? = null,
    val timeoutSeconds: Int? = null,
    val layout: String? = null,
    val showTemperature: Boolean? = null,
    val showHumidity: Boolean? = null,
    val showMotion: Boolean? = null,
    val showWifi: Boolean? = null,
    val showTime: Boolean? = null,
    val customText: String? = null,
    val commandId: String? = null,
    val error: ApiErrorDetail? = null
)

@Serializable
data class BuzzerCommandRequest(
    val device: String = "buzzer",
    val enabled: Boolean? = null,
    val test: Boolean? = null,
    val pattern: String? = null,
    val durationMs: Int? = null,
    val volume: Int? = null,
    val triggers: List<String>? = null,
    val commandId: String? = null
)

@Serializable
data class BuzzerCommandResponse(
    val ok: Boolean = false,
    val device: String = "buzzer",
    val enabled: Boolean? = null,
    val active: Boolean? = null,
    val tempAlertActive: Boolean? = null,
    val pattern: String? = null,
    val durationMs: Int? = null,
    val volume: Int? = null,
    val triggers: List<String>? = null,
    val commandId: String? = null,
    val error: ApiErrorDetail? = null
)

@Serializable
data class SettingsCommandRequest(
    val pirCooldownSeconds: Int? = null,
    val pirAutomationEnabled: Boolean? = null,
    val highTempThresholdC: Double? = null,
    val highHumidityThresholdPct: Double? = null,
    val tempHysteresisC: Double? = null,
    val dhtTempOffsetC: Double? = null,
    val dhtHumidityOffsetPct: Double? = null,
    val dhtAlertsEnabled: Boolean? = null,
    val overridePolicy: ManualOverridePolicyDto? = null,
    val commandId: String? = null
)

@Serializable
data class SettingsCommandResponse(
    val ok: Boolean = false,
    val timestamp: Long? = null,
    val commandId: String? = null,
    val error: ApiErrorDetail? = null
)

@Serializable
data class AutomationCommandRequest(
    val rules: List<AutomationRuleDto>,
    val overridePolicy: ManualOverridePolicyDto? = null,
    val commandId: String? = null
)

@Serializable
data class AutomationCommandResponse(
    val ok: Boolean = false,
    val rules: List<AutomationRuleDto>? = null,
    val timestamp: Long? = null,
    val commandId: String? = null,
    val error: ApiErrorDetail? = null
)

// --- WebSocket Envelope ---

@Serializable
data class WsEventDto(
    val type: String,
    val device: String? = null,
    val state: Boolean? = null,
    val source: String? = null,
    val temperature: Double? = null,
    val humidity: Double? = null,
    val motion: Boolean? = null,
    val dhtStatus: String? = null,
    val pirStatus: String? = null,
    val severity: String? = null,
    val code: String? = null,
    val message: String? = null,
    val rssi: Int? = null,
    val uptimeSeconds: Long? = null,
    val freeHeapBytes: Long? = null,
    val ruleId: String? = null,
    val ruleName: String? = null,
    val actionType: String? = null,
    val manualOverrideUntilTimestamp: Long? = null,
    val timestamp: Long? = null
)
