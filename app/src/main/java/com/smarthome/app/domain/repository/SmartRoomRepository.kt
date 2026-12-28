package com.smarthome.app.domain.repository

import com.smarthome.app.domain.model.*
import kotlinx.coroutines.flow.StateFlow

interface SmartRoomRepository {
    val snapshot: StateFlow<SmartRoomSnapshot>
    val preferences: StateFlow<AppPreferences>
    val discoveredDevices: StateFlow<List<DiscoveredDevice>>
    val isDiscovering: StateFlow<Boolean>

    fun start()
    fun stop()

    suspend fun connect(host: String? = null, port: Int? = null, mode: ConnectionMode? = null): Result<Unit>
    suspend fun testConnection(host: String, port: Int = 80): Result<String>
    fun disconnect()
    suspend fun refreshAll(): Result<Unit>

    // Device Commands — NEVER show success before ESP32 (or Mock engine) confirms
    suspend fun setLightState(targetOn: Boolean, autoOffSeconds: Int? = null): Result<Unit>
    suspend fun setFanState(targetOn: Boolean, autoOffSeconds: Int? = null): Result<Unit>
    fun clearManualOverride(device: DeviceType)

    suspend fun updatePirSettings(cooldownSeconds: Int, automationEnabled: Boolean): Result<Unit>
    suspend fun updateOled(
        enabled: Boolean? = null,
        brightness: Int? = null,
        timeoutSeconds: Int? = null,
        layout: OledLayout? = null,
        showTemperature: Boolean? = null,
        showHumidity: Boolean? = null,
        showMotion: Boolean? = null,
        showWifi: Boolean? = null,
        showTime: Boolean? = null,
        customText: String? = null
    ): Result<Unit>

    suspend fun updateDht11Settings(
        highTempThresholdC: Double,
        highHumidityThresholdPct: Double,
        tempHysteresisC: Double,
        tempOffsetC: Double,
        humidityOffsetPct: Double,
        alertsEnabled: Boolean
    ): Result<Unit>

    suspend fun updateBuzzer(
        enabled: Boolean? = null,
        pattern: BuzzerPattern? = null,
        durationMs: Int? = null,
        volume: Int? = null,
        triggers: Set<BuzzerTrigger>? = null
    ): Result<Unit>

    suspend fun testBuzzer(): Result<Unit>

    // Automation
    suspend fun upsertAutomationRule(rule: AutomationRule): Result<Unit>
    suspend fun deleteAutomationRule(ruleId: String): Result<Unit>
    suspend fun toggleAutomationRule(ruleId: String, enabled: Boolean): Result<Unit>
    suspend fun updateManualOverridePolicy(policy: ManualOverridePolicy): Result<Unit>

    // Mock-only testing helpers (no-ops in Live mode)
    fun simulateLightWallSwitch()
    fun simulateFanWallSwitch()
    fun simulateMotionBurst()
    fun simulateTempSpike()
    fun simulateTempSafeReturn()
    fun simulateSensorFailure()
    fun simulateConnectionError()
    fun clearAlerts()
    fun clearMessages()

    // Discovery
    fun startMdnsDiscovery()
    fun stopMdnsDiscovery()

    // Preferences
    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences)
}
