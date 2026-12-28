package com.smarthome.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smarthome.app.data.repository.SmartRoomRepositoryImpl
import com.smarthome.app.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SmartRoomViewModel(
    private val repository: SmartRoomRepositoryImpl
) : ViewModel() {

    val snapshot: StateFlow<SmartRoomSnapshot> = repository.snapshot
    val preferences: StateFlow<AppPreferences> = repository.preferences
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = repository.discoveredDevices
    val isDiscovering: StateFlow<Boolean> = repository.isDiscovering
    val apStatusMessage: StateFlow<String?> = repository.apWifiConnector.statusMessage

    private val _testResultMessage = MutableStateFlow<String?>(null)
    val testResultMessage: StateFlow<String?> = _testResultMessage.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    fun connect(host: String? = null, port: Int? = null, mode: ConnectionMode? = null) {
        viewModelScope.launch { repository.connect(host, port, mode) }
    }

    fun disconnect() = repository.disconnect()

    fun refreshAll() {
        viewModelScope.launch { repository.refreshAll() }
    }

    fun testConnection(host: String, port: Int) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            _testResultMessage.value = null
            val res = repository.testConnection(host, port)
            _testResultMessage.value = res.fold(
                onSuccess = { "✓ $it" },
                onFailure = { "✗ ${it.message ?: "Connection failed"}" }
            )
            _isTestingConnection.value = false
        }
    }

    fun connectToEsp32Ap(ssid: String, password: String) {
        repository.apWifiConnector.requestApConnection(ssid, password) {
            viewModelScope.launch {
                repository.updatePreferences {
                    it.copy(
                        esp32ApSsid = ssid.trim(),
                        esp32ApPassword = password,
                        connectionMode = ConnectionMode.ESP32_AP
                    )
                }
                repository.connect(host = "192.168.4.1", port = 80, mode = ConnectionMode.ESP32_AP)
            }
        }
    }

    fun setLightState(on: Boolean, autoOffSeconds: Int? = null) {
        viewModelScope.launch { repository.setLightState(on, autoOffSeconds) }
    }

    fun setFanState(on: Boolean, autoOffSeconds: Int? = null) {
        viewModelScope.launch { repository.setFanState(on, autoOffSeconds) }
    }

    fun clearManualOverride(device: DeviceType) = repository.clearManualOverride(device)

    fun updatePirSettings(cooldownSeconds: Int, automationEnabled: Boolean) {
        viewModelScope.launch { repository.updatePirSettings(cooldownSeconds, automationEnabled) }
    }

    fun updateOled(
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
    ) {
        viewModelScope.launch {
            repository.updateOled(
                enabled, brightness, timeoutSeconds, layout,
                showTemperature, showHumidity, showMotion, showWifi, showTime, customText
            )
        }
    }

    fun updateDht11Settings(
        highTempThresholdC: Double,
        highHumidityThresholdPct: Double,
        tempHysteresisC: Double,
        tempOffsetC: Double,
        humidityOffsetPct: Double,
        alertsEnabled: Boolean
    ) {
        viewModelScope.launch {
            repository.updateDht11Settings(
                highTempThresholdC, highHumidityThresholdPct, tempHysteresisC,
                tempOffsetC, humidityOffsetPct, alertsEnabled
            )
        }
    }

    fun updateBuzzer(
        enabled: Boolean? = null,
        pattern: BuzzerPattern? = null,
        durationMs: Int? = null,
        volume: Int? = null,
        triggers: Set<BuzzerTrigger>? = null
    ) {
        viewModelScope.launch { repository.updateBuzzer(enabled, pattern, durationMs, volume, triggers) }
    }

    fun testBuzzer() {
        viewModelScope.launch { repository.testBuzzer() }
    }

    fun upsertAutomationRule(rule: AutomationRule) {
        viewModelScope.launch { repository.upsertAutomationRule(rule) }
    }

    fun deleteAutomationRule(ruleId: String) {
        viewModelScope.launch { repository.deleteAutomationRule(ruleId) }
    }

    fun toggleAutomationRule(ruleId: String, enabled: Boolean) {
        viewModelScope.launch { repository.toggleAutomationRule(ruleId, enabled) }
    }

    fun updateManualOverridePolicy(policy: ManualOverridePolicy) {
        viewModelScope.launch { repository.updateManualOverridePolicy(policy) }
    }

    fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch { repository.updatePreferences(transform) }
    }

    fun startMdnsDiscovery() = repository.startMdnsDiscovery()
    fun stopMdnsDiscovery() = repository.stopMdnsDiscovery()
    fun simulateLightWallSwitch() = repository.simulateLightWallSwitch()
    fun simulateFanWallSwitch() = repository.simulateFanWallSwitch()
    fun simulateMotionBurst() = repository.simulateMotionBurst()
    fun simulateTempSpike() = repository.simulateTempSpike()
    fun simulateTempSafeReturn() = repository.simulateTempSafeReturn()
    fun simulateSensorFailure() = repository.simulateSensorFailure()
    fun simulateConnectionError() = repository.simulateConnectionError()
    fun clearAlerts() = repository.clearAlerts()
    fun clearMessages() = repository.clearMessages()

    class Factory(private val repository: SmartRoomRepositoryImpl) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SmartRoomViewModel(repository) as T
    }
}
