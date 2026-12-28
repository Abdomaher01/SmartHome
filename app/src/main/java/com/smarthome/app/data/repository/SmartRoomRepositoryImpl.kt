package com.smarthome.app.data.repository

import com.smarthome.app.data.api.*
import com.smarthome.app.data.local.PreferencesDataStore
import com.smarthome.app.data.mock.MockSmartRoomSource
import com.smarthome.app.data.network.Esp32ApWifiConnector
import com.smarthome.app.data.network.Esp32WebSocketClient
import com.smarthome.app.data.network.MdnsDiscovery
import com.smarthome.app.data.network.WsStatus
import com.smarthome.app.data.notifications.SmartRoomNotifier
import com.smarthome.app.domain.automation.AutomationEngine
import com.smarthome.app.domain.model.*
import com.smarthome.app.domain.repository.SmartRoomRepository
import com.smarthome.app.domain.validation.InputValidators
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class SmartRoomRepositoryImpl(
    private val restClient: Esp32RestClient,
    private val preferencesDataStore: PreferencesDataStore,
    private val mockSource: MockSmartRoomSource,
    private val mdnsDiscovery: MdnsDiscovery,
    val apWifiConnector: Esp32ApWifiConnector,
    private val notifier: SmartRoomNotifier,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : SmartRoomRepository {

    private val wsClient = Esp32WebSocketClient(restClient.okHttpClient, scope)

    private val _preferences = MutableStateFlow(AppPreferences())
    override val preferences: StateFlow<AppPreferences> = _preferences.asStateFlow()

    private val _snapshot = MutableStateFlow(mockSource.createInitialSnapshot())
    override val snapshot: StateFlow<SmartRoomSnapshot> = _snapshot.asStateFlow()

    override val discoveredDevices: StateFlow<List<DiscoveredDevice>> = mdnsDiscovery.devices
    override val isDiscovering: StateFlow<Boolean> = mdnsDiscovery.isDiscovering

    private val inFlightTargets = ConcurrentHashMap.newKeySet<String>()
    private var mockJob: Job? = null
    private var started = false

    override fun start() {
        if (started) return
        started = true

        scope.launch {
            var initialized = false
            preferencesDataStore.preferencesFlow.collect { prefs ->
                val prev = _preferences.value
                _preferences.value = prefs
                if (!initialized) {
                    initialized = true
                    if (prefs.mockModeEnabled) {
                        enterMockMode()
                    } else {
                        enterRealModeDisconnected()
                        if (prefs.autoReconnect) {
                            connect(prefs.esp32Host, prefs.esp32Port, prefs.connectionMode)
                        }
                    }
                } else if (prev.mockModeEnabled != prefs.mockModeEnabled) {
                    if (prefs.mockModeEnabled) {
                        wsClient.disconnect()
                        enterMockMode()
                    } else {
                        stopMockTicker()
                        enterRealModeDisconnected()
                    }
                }
            }
        }

        scope.launch {
            wsClient.events.collect { event ->
                if (_preferences.value.mockModeEnabled) return@collect
                _snapshot.update { current ->
                    val updated = StateSyncReducer.applyWsEvent(current, event)
                    evaluateNotifications(current, updated)
                    updated
                }
            }
        }

        scope.launch {
            wsClient.status.collect { status ->
                if (_preferences.value.mockModeEnabled) return@collect
                val prefs = _preferences.value
                when (status) {
                    WsStatus.Closed -> Unit
                    WsStatus.Connecting -> Unit
                    WsStatus.Open -> refreshAll()
                    is WsStatus.Reconnecting -> {
                        _snapshot.update {
                            it.copy(
                                connectionState = ConnectionState.Reconnecting(
                                    host = prefs.esp32Host,
                                    attempt = status.attempt,
                                    lastError = status.error
                                )
                            )
                        }
                    }
                    is WsStatus.Failed -> {
                        _snapshot.update {
                            it.copy(
                                connectionState = ConnectionState.Error(
                                    host = prefs.esp32Host,
                                    message = status.error,
                                    code = "WS_FAILED"
                                ),
                                light = it.light.copy(isPending = false),
                                fan = it.fan.copy(isPending = false)
                            )
                        }
                        if (prefs.notificationsEnabled && prefs.connectionErrorNotificationsEnabled) {
                            notifier.notify("conn_err", "SmartRoom Disconnected", status.error)
                        }
                    }
                }
            }
        }
    }

    override fun stop() {
        stopMockTicker()
        wsClient.disconnect()
        mdnsDiscovery.stop()
        apWifiConnector.release()
    }

    private fun enterMockMode() {
        stopMockTicker()
        _snapshot.value = mockSource.createInitialSnapshot()
        mockJob = scope.launch {
            while (isActive) {
                delay(10_000L)
                _snapshot.update { current ->
                    if (current.connectionState.isConnected) {
                        val ticked = mockSource.nextTick(current, tickSeconds = 10)
                        val evaluated = applyLocalAutomationInMock(ticked)
                        evaluateNotifications(current, evaluated)
                        evaluated
                    } else current
                }
            }
        }
    }

    private fun stopMockTicker() {
        mockJob?.cancel()
        mockJob = null
    }

    /**
     * In Live ESP32 mode, everything starts disconnected / UNKNOWN so we NEVER show
     * fake sensor data, fake ON states, or simulated capabilities.
     */
    private fun enterRealModeDisconnected() {
        _snapshot.value = SmartRoomSnapshot(
            dataSource = DataSource.REAL,
            connectionState = ConnectionState.Disconnected,
            capabilities = HardwareCapabilities(isSimulated = false),
            light = RelayState(isOn = null, source = RelaySource.UNKNOWN),
            fan = FanState(isOn = null, source = RelaySource.UNKNOWN),
            pir = PirState(motionDetected = null, status = SensorHealth.UNAVAILABLE),
            oled = OledState(enabled = null),
            dht11 = Dht11State(temperatureC = null, humidityPct = null, status = SensorHealth.UNAVAILABLE),
            buzzer = BuzzerState(enabled = null),
            // Keep Android-only notification rules visible even before ESP32 connects
            automationRules = listOf(
                AutomationRule(
                    id = "android-motion-notify",
                    name = "Motion Phone Notification",
                    enabled = _preferences.value.motionNotificationsEnabled,
                    triggerType = AutomationTriggerType.MOTION_DETECTED,
                    actionType = AutomationActionType.PHONE_NOTIFICATION,
                    execution = ExecutionLocation.ANDROID_APP,
                    priority = 40
                )
            )
        )
    }

    override suspend fun connect(host: String?, port: Int?, mode: ConnectionMode?): Result<Unit> {
        val prefs = _preferences.value
        val targetMode = mode ?: prefs.connectionMode
        val rawHost = host ?: if (targetMode == ConnectionMode.ESP32_AP) "192.168.4.1" else prefs.esp32Host
        val targetHost = InputValidators.normalizeHost(rawHost)
        val targetPort = port ?: prefs.esp32Port

        InputValidators.validateHost(targetHost)?.let { return Result.failure(IllegalArgumentException(it)) }
        InputValidators.validatePort(targetPort)?.let { return Result.failure(IllegalArgumentException(it)) }

        if (prefs.mockModeEnabled) {
            enterMockMode()
            return Result.success(Unit)
        }

        _snapshot.update {
            it.copy(
                dataSource = DataSource.REAL,
                connectionState = ConnectionState.Connecting(targetHost, targetMode),
                lastActionError = null
            )
        }

        val statusResult = restClient.getStatus(targetHost, targetPort)
        if (statusResult.isFailure) {
            val ex = statusResult.exceptionOrNull()
            val msg = ex?.message ?: "Could not reach ESP32 at $targetHost:$targetPort"
            _snapshot.update {
                it.copy(
                    connectionState = ConnectionState.Error(targetHost, msg, (ex as? Esp32ApiException)?.code),
                    lastActionError = msg
                )
            }
            return Result.failure(ex ?: Exception(msg))
        }

        val statusDto = statusResult.getOrThrow()
        _snapshot.update { StateSyncReducer.applyStatus(it, statusDto, targetHost, targetMode) }
        updatePreferences {
            it.copy(
                esp32Host = targetHost,
                esp32Port = targetPort,
                connectionMode = targetMode
            )
        }

        refreshAll()
        wsClient.connect(targetHost, targetPort, prefs.autoReconnect)
        return Result.success(Unit)
    }

    override suspend fun testConnection(host: String, port: Int): Result<String> {
        val normalized = InputValidators.normalizeHost(host)
        InputValidators.validateHost(normalized)?.let { return Result.failure(IllegalArgumentException(it)) }
        InputValidators.validatePort(port)?.let { return Result.failure(IllegalArgumentException(it)) }

        if (_preferences.value.mockModeEnabled) {
            delay(350L)
            return Result.success("Simulated ESP32 reachable (Mock Mode active)")
        }

        return restClient.getStatus(normalized, port).map { dto ->
            "${dto.deviceName} • FW ${dto.firmwareVersion} • RSSI ${dto.rssi ?: "--"} dBm"
        }
    }

    override fun disconnect() {
        wsClient.disconnect()
        if (_preferences.value.mockModeEnabled) {
            _snapshot.update { it.copy(connectionState = ConnectionState.Disconnected) }
        } else {
            enterRealModeDisconnected()
        }
    }

    override suspend fun refreshAll(): Result<Unit> {
        val prefs = _preferences.value
        if (prefs.mockModeEnabled) {
            // Re-sync UI without inventing an extra random jump on manual refresh
            _snapshot.update { current ->
                current.copy(isRefreshing = false, lastUpdatedMillis = System.currentTimeMillis())
            }
            return Result.success(Unit)
        }

        _snapshot.update { it.copy(isRefreshing = true) }
        val devicesRes = restClient.getDevices(prefs.esp32Host, prefs.esp32Port)
        val sensorsRes = restClient.getSensors(prefs.esp32Host, prefs.esp32Port)
        _snapshot.update { current ->
            var next = current.copy(isRefreshing = false)
            devicesRes.getOrNull()?.let { next = StateSyncReducer.applyDevices(next, it) }
            sensorsRes.getOrNull()?.let { next = StateSyncReducer.applySensors(next, it) }
            if (devicesRes.isFailure && sensorsRes.isFailure) {
                next = next.copy(lastActionError = devicesRes.exceptionOrNull()?.message ?: "Refresh failed")
            }
            next
        }
        return if (devicesRes.isSuccess || sensorsRes.isSuccess) Result.success(Unit)
        else Result.failure(devicesRes.exceptionOrNull() ?: sensorsRes.exceptionOrNull() ?: Exception("Refresh failed"))
    }

    override suspend fun setLightState(targetOn: Boolean, autoOffSeconds: Int?): Result<Unit> =
        withCommandLock("light") {
            val prefs = _preferences.value
            val now = System.currentTimeMillis()
            val policy = prefs.manualOverridePolicy
            val overrideUntil = if (policy.respectAppCommands && policy.overrideDurationMinutes > 0) {
                now + policy.overrideDurationMillis
            } else null

            if (prefs.mockModeEnabled) {
                _snapshot.update { it.copy(light = it.light.copy(isPending = true, lastError = null), lastActionError = null) }
                delay(240L)
                val timer = autoOffSeconds ?: _snapshot.value.light.autoOffSeconds
                _snapshot.update {
                    it.copy(
                        light = it.light.copy(
                            isOn = targetOn,
                            source = RelaySource.APP,
                            autoOffSeconds = timer,
                            remainingAutoOffSeconds = if (targetOn) timer else 0,
                            lastChangedMillis = now,
                            manualOverrideUntilMillis = overrideUntil,
                            isPending = false,
                            lastError = null
                        ),
                        lastUpdatedMillis = now,
                        lastActionMessage = "${prefs.lightName} confirmed ${if (targetOn) "ON" else "OFF"}"
                    )
                }
                return@withCommandLock Result.success(Unit)
            }

            _snapshot.update { it.copy(light = it.light.copy(isPending = true, lastError = null), lastActionError = null) }
            val res = restClient.postRelay(
                prefs.esp32Host,
                prefs.esp32Port,
                RelayCommandRequest(device = "light", state = targetOn, autoOffSeconds = autoOffSeconds, commandId = newCommandId())
            )
            res.fold(
                onSuccess = { body ->
                    if (!body.ok || body.state == null) {
                        val msg = body.error?.message ?: "ESP32 did not confirm light command"
                        _snapshot.update { it.copy(light = it.light.copy(isPending = false, lastError = msg), lastActionError = msg) }
                        Result.failure(Esp32ApiException(msg, body.error?.code))
                    } else {
                        _snapshot.update {
                            it.copy(
                                light = it.light.copy(
                                    isOn = body.state,
                                    source = RelaySource.fromWire(body.source),
                                    autoOffSeconds = body.autoOffSeconds ?: it.light.autoOffSeconds,
                                    remainingAutoOffSeconds = body.remainingAutoOffSeconds ?: it.light.remainingAutoOffSeconds,
                                    lastChangedMillis = StateSyncReducer.normalizeTimestampMillis(body.lastChangedTimestamp, now),
                                    manualOverrideUntilMillis = body.manualOverrideUntilTimestamp
                                        ?.let { ts -> StateSyncReducer.normalizeTimestampMillis(ts) } ?: overrideUntil,
                                    isPending = false,
                                    lastError = null
                                ),
                                lastUpdatedMillis = now
                            )
                        }
                        Result.success(Unit)
                    }
                },
                onFailure = { ex ->
                    val msg = ex.message ?: "Light command failed"
                    _snapshot.update { it.copy(light = it.light.copy(isPending = false, lastError = msg), lastActionError = msg) }
                    Result.failure(ex)
                }
            )
        }

    override suspend fun setFanState(targetOn: Boolean, autoOffSeconds: Int?): Result<Unit> =
        withCommandLock("fan") {
            val prefs = _preferences.value
            val now = System.currentTimeMillis()
            val policy = prefs.manualOverridePolicy
            val overrideUntil = if (policy.respectAppCommands && policy.overrideDurationMinutes > 0) {
                now + policy.overrideDurationMillis
            } else null

            if (prefs.mockModeEnabled) {
                _snapshot.update { it.copy(fan = it.fan.copy(isPending = true, lastError = null), lastActionError = null) }
                delay(240L)
                val timer = autoOffSeconds ?: _snapshot.value.fan.autoOffSeconds
                _snapshot.update {
                    it.copy(
                        fan = it.fan.copy(
                            isOn = targetOn,
                            source = RelaySource.APP,
                            autoOffSeconds = timer,
                            remainingAutoOffSeconds = if (targetOn) timer else 0,
                            lastChangedMillis = now,
                            manualOverrideUntilMillis = overrideUntil,
                            isPending = false,
                            lastError = null
                        ),
                        lastUpdatedMillis = now,
                        lastActionMessage = "${prefs.fanName} confirmed ${if (targetOn) "ON" else "OFF"}"
                    )
                }
                return@withCommandLock Result.success(Unit)
            }

            _snapshot.update { it.copy(fan = it.fan.copy(isPending = true, lastError = null), lastActionError = null) }
            val res = restClient.postFan(
                prefs.esp32Host,
                prefs.esp32Port,
                RelayCommandRequest(device = "fan", state = targetOn, autoOffSeconds = autoOffSeconds, commandId = newCommandId())
            )
            res.fold(
                onSuccess = { body ->
                    if (!body.ok || body.state == null) {
                        val msg = body.error?.message ?: "ESP32 did not confirm fan command"
                        _snapshot.update { it.copy(fan = it.fan.copy(isPending = false, lastError = msg), lastActionError = msg) }
                        Result.failure(Esp32ApiException(msg, body.error?.code))
                    } else {
                        _snapshot.update {
                            it.copy(
                                fan = it.fan.copy(
                                    isOn = body.state,
                                    source = RelaySource.fromWire(body.source),
                                    autoOffSeconds = body.autoOffSeconds ?: it.fan.autoOffSeconds,
                                    remainingAutoOffSeconds = body.remainingAutoOffSeconds ?: it.fan.remainingAutoOffSeconds,
                                    lastChangedMillis = StateSyncReducer.normalizeTimestampMillis(body.lastChangedTimestamp, now),
                                    manualOverrideUntilMillis = body.manualOverrideUntilTimestamp
                                        ?.let { ts -> StateSyncReducer.normalizeTimestampMillis(ts) } ?: overrideUntil,
                                    isPending = false,
                                    lastError = null
                                ),
                                lastUpdatedMillis = now
                            )
                        }
                        Result.success(Unit)
                    }
                },
                onFailure = { ex ->
                    val msg = ex.message ?: "Fan command failed"
                    _snapshot.update { it.copy(fan = it.fan.copy(isPending = false, lastError = msg), lastActionError = msg) }
                    Result.failure(ex)
                }
            )
        }

    override fun clearManualOverride(device: DeviceType) {
        _snapshot.update { s ->
            when (device) {
                DeviceType.LIGHT -> s.copy(
                    light = s.light.copy(manualOverrideUntilMillis = null),
                    lastActionMessage = "Manual override cleared for ${_preferences.value.lightName}"
                )
                DeviceType.FAN -> s.copy(
                    fan = s.fan.copy(manualOverrideUntilMillis = null),
                    lastActionMessage = "Manual override cleared for ${_preferences.value.fanName}"
                )
                else -> s
            }
        }
    }

    override suspend fun updatePirSettings(cooldownSeconds: Int, automationEnabled: Boolean): Result<Unit> =
        withCommandLock("pir") {
            InputValidators.validateCooldownSeconds(cooldownSeconds)?.let {
                return@withCommandLock Result.failure(IllegalArgumentException(it))
            }
            val prefs = _preferences.value
            if (prefs.mockModeEnabled) {
                delay(180L)
                _snapshot.update {
                    it.copy(
                        pir = it.pir.copy(cooldownSeconds = cooldownSeconds, automationEnabled = automationEnabled),
                        lastActionMessage = "PIR settings saved (simulated)"
                    )
                }
                return@withCommandLock Result.success(Unit)
            }
            val res = restClient.postSettings(
                prefs.esp32Host,
                prefs.esp32Port,
                SettingsCommandRequest(
                    pirCooldownSeconds = cooldownSeconds,
                    pirAutomationEnabled = automationEnabled,
                    commandId = newCommandId()
                )
            )
            res.mapCatching { body ->
                if (!body.ok) throw Esp32ApiException(body.error?.message ?: "ESP32 rejected PIR settings")
                _snapshot.update {
                    it.copy(
                        pir = it.pir.copy(cooldownSeconds = cooldownSeconds, automationEnabled = automationEnabled),
                        lastActionMessage = "PIR settings confirmed by ESP32"
                    )
                }
            }.onFailure { ex -> _snapshot.update { it.copy(lastActionError = ex.message) } }
        }

    override suspend fun updateOled(
        enabled: Boolean?,
        brightness: Int?,
        timeoutSeconds: Int?,
        layout: OledLayout?,
        showTemperature: Boolean?,
        showHumidity: Boolean?,
        showMotion: Boolean?,
        showWifi: Boolean?,
        showTime: Boolean?,
        customText: String?
    ): Result<Unit> = withCommandLock("oled") {
        val prefs = _preferences.value
        val now = System.currentTimeMillis()
        if (prefs.mockModeEnabled) {
            delay(180L)
            _snapshot.update { s ->
                s.copy(
                    oled = s.oled.copy(
                        enabled = enabled ?: s.oled.enabled,
                        brightness = brightness?.coerceIn(0, 100) ?: s.oled.brightness,
                        timeoutSeconds = timeoutSeconds ?: s.oled.timeoutSeconds,
                        layout = layout ?: s.oled.layout,
                        showTemperature = showTemperature ?: s.oled.showTemperature,
                        showHumidity = showHumidity ?: s.oled.showHumidity,
                        showMotion = showMotion ?: s.oled.showMotion,
                        showWifi = showWifi ?: s.oled.showWifi,
                        showTime = showTime ?: s.oled.showTime,
                        customText = customText ?: s.oled.customText,
                        lastUpdatedMillis = now
                    ),
                    lastActionMessage = "OLED settings saved (simulated)"
                )
            }
            return@withCommandLock Result.success(Unit)
        }
        val res = restClient.postOled(
            prefs.esp32Host,
            prefs.esp32Port,
            OledCommandRequest(
                enabled = enabled,
                brightness = if (_snapshot.value.capabilities.oledBrightness.isSupported) brightness else null,
                timeoutSeconds = timeoutSeconds,
                layout = layout?.wire,
                showTemperature = showTemperature,
                showHumidity = showHumidity,
                showMotion = showMotion,
                showWifi = showWifi,
                showTime = if (_snapshot.value.capabilities.rtcTime.isSupported) showTime else null,
                customText = if (_snapshot.value.capabilities.oledCustomText.isSupported) customText else null,
                commandId = newCommandId()
            )
        )
        res.mapCatching { body ->
            if (!body.ok) throw Esp32ApiException(body.error?.message ?: "ESP32 rejected OLED command")
            _snapshot.update { s ->
                s.copy(
                    oled = s.oled.copy(
                        enabled = body.enabled ?: enabled ?: s.oled.enabled,
                        brightness = body.brightness ?: brightness ?: s.oled.brightness,
                        timeoutSeconds = body.timeoutSeconds ?: timeoutSeconds ?: s.oled.timeoutSeconds,
                        layout = body.layout?.let(OledLayout::fromWire) ?: layout ?: s.oled.layout,
                        showTemperature = body.showTemperature ?: showTemperature ?: s.oled.showTemperature,
                        showHumidity = body.showHumidity ?: showHumidity ?: s.oled.showHumidity,
                        showMotion = body.showMotion ?: showMotion ?: s.oled.showMotion,
                        showWifi = body.showWifi ?: showWifi ?: s.oled.showWifi,
                        showTime = body.showTime ?: showTime ?: s.oled.showTime,
                        customText = body.customText ?: customText ?: s.oled.customText,
                        lastUpdatedMillis = now
                    )
                )
            }
        }.onFailure { ex -> _snapshot.update { it.copy(lastActionError = ex.message) } }
    }

    override suspend fun updateDht11Settings(
        highTempThresholdC: Double,
        highHumidityThresholdPct: Double,
        tempHysteresisC: Double,
        tempOffsetC: Double,
        humidityOffsetPct: Double,
        alertsEnabled: Boolean
    ): Result<Unit> = withCommandLock("dht11") {
        InputValidators.validateTempThresholdC(highTempThresholdC)?.let {
            return@withCommandLock Result.failure(IllegalArgumentException(it))
        }
        InputValidators.validateHumidityThresholdPct(highHumidityThresholdPct)?.let {
            return@withCommandLock Result.failure(IllegalArgumentException(it))
        }
        val prefs = _preferences.value
        val clampedHys = tempHysteresisC.coerceIn(0.5, 10.0)
        if (prefs.mockModeEnabled) {
            delay(180L)
            _snapshot.update { s ->
                s.copy(
                    dht11 = s.dht11.copy(
                        highTempThresholdC = highTempThresholdC,
                        highHumidityThresholdPct = highHumidityThresholdPct,
                        tempHysteresisC = clampedHys,
                        tempOffsetC = tempOffsetC,
                        humidityOffsetPct = humidityOffsetPct,
                        alertsEnabled = alertsEnabled
                    ),
                    lastActionMessage = "DHT11 thresholds & hysteresis saved (simulated)"
                )
            }
            return@withCommandLock Result.success(Unit)
        }
        val res = restClient.postSettings(
            prefs.esp32Host,
            prefs.esp32Port,
            SettingsCommandRequest(
                highTempThresholdC = highTempThresholdC,
                highHumidityThresholdPct = highHumidityThresholdPct,
                tempHysteresisC = clampedHys,
                dhtTempOffsetC = tempOffsetC,
                dhtHumidityOffsetPct = humidityOffsetPct,
                dhtAlertsEnabled = alertsEnabled,
                commandId = newCommandId()
            )
        )
        res.mapCatching { body ->
            if (!body.ok) throw Esp32ApiException(body.error?.message ?: "ESP32 rejected DHT11 settings")
            _snapshot.update { s ->
                s.copy(
                    dht11 = s.dht11.copy(
                        highTempThresholdC = highTempThresholdC,
                        highHumidityThresholdPct = highHumidityThresholdPct,
                        tempHysteresisC = clampedHys,
                        tempOffsetC = tempOffsetC,
                        humidityOffsetPct = humidityOffsetPct,
                        alertsEnabled = alertsEnabled
                    ),
                    lastActionMessage = "DHT11 settings confirmed by ESP32"
                )
            }
        }.onFailure { ex -> _snapshot.update { it.copy(lastActionError = ex.message) } }
    }

    override suspend fun updateBuzzer(
        enabled: Boolean?,
        pattern: BuzzerPattern?,
        durationMs: Int?,
        volume: Int?,
        triggers: Set<BuzzerTrigger>?
    ): Result<Unit> = withCommandLock("buzzer") {
        val prefs = _preferences.value
        val now = System.currentTimeMillis()
        if (prefs.mockModeEnabled) {
            delay(160L)
            _snapshot.update { s ->
                s.copy(
                    buzzer = s.buzzer.copy(
                        enabled = enabled ?: s.buzzer.enabled,
                        pattern = pattern ?: s.buzzer.pattern,
                        durationMs = durationMs ?: s.buzzer.durationMs,
                        volume = if (s.capabilities.buzzerVolume.isSupported) volume ?: s.buzzer.volume else null,
                        triggers = triggers ?: s.buzzer.triggers,
                        tempAlertActive = if (enabled == false) false else s.buzzer.tempAlertActive,
                        lastUpdatedMillis = now
                    ),
                    lastActionMessage = "Buzzer configuration saved (simulated)"
                )
            }
            return@withCommandLock Result.success(Unit)
        }
        val res = restClient.postBuzzer(
            prefs.esp32Host,
            prefs.esp32Port,
            BuzzerCommandRequest(
                enabled = enabled,
                pattern = pattern?.wire,
                durationMs = durationMs,
                volume = if (_snapshot.value.capabilities.buzzerVolume.isSupported) volume else null,
                triggers = triggers?.map { it.wire },
                commandId = newCommandId()
            )
        )
        res.mapCatching { body ->
            if (!body.ok) throw Esp32ApiException(body.error?.message ?: "ESP32 rejected buzzer command")
            _snapshot.update { s ->
                s.copy(
                    buzzer = s.buzzer.copy(
                        enabled = body.enabled ?: enabled ?: s.buzzer.enabled,
                        tempAlertActive = body.tempAlertActive ?: s.buzzer.tempAlertActive,
                        pattern = body.pattern?.let(BuzzerPattern::fromWire) ?: pattern ?: s.buzzer.pattern,
                        durationMs = body.durationMs ?: durationMs ?: s.buzzer.durationMs,
                        volume = body.volume ?: volume ?: s.buzzer.volume,
                        triggers = body.triggers?.mapNotNull(BuzzerTrigger::fromWire)?.toSet() ?: triggers ?: s.buzzer.triggers,
                        lastUpdatedMillis = now
                    )
                )
            }
        }.onFailure { ex -> _snapshot.update { it.copy(lastActionError = ex.message) } }
    }

    override suspend fun testBuzzer(): Result<Unit> = withCommandLock("buzzer_test") {
        val prefs = _preferences.value
        if (prefs.mockModeEnabled) {
            _snapshot.update { it.copy(buzzer = it.buzzer.copy(active = true), lastActionMessage = "Test beep triggered (simulated)") }
            delay(600L)
            _snapshot.update { it.copy(buzzer = it.buzzer.copy(active = false)) }
            return@withCommandLock Result.success(Unit)
        }
        val res = restClient.postBuzzer(
            prefs.esp32Host,
            prefs.esp32Port,
            BuzzerCommandRequest(test = true, commandId = newCommandId())
        )
        res.mapCatching { body ->
            if (!body.ok) throw Esp32ApiException(body.error?.message ?: "Test buzzer failed")
            _snapshot.update { it.copy(lastActionMessage = "Buzzer test confirmed by ESP32") }
        }.onFailure { ex -> _snapshot.update { it.copy(lastActionError = ex.message) } }
    }

    override suspend fun upsertAutomationRule(rule: AutomationRule): Result<Unit> {
        val currentRules = _snapshot.value.automationRules
        val updated = if (currentRules.any { it.id == rule.id }) {
            currentRules.map { if (it.id == rule.id) rule else it }
        } else {
            currentRules + rule
        }
        return syncAutomationRules(updated)
    }

    override suspend fun deleteAutomationRule(ruleId: String): Result<Unit> {
        val updated = _snapshot.value.automationRules.filterNot { it.id == ruleId }
        return syncAutomationRules(updated)
    }

    override suspend fun toggleAutomationRule(ruleId: String, enabled: Boolean): Result<Unit> {
        val updated = _snapshot.value.automationRules.map {
            if (it.id == ruleId) it.copy(enabled = enabled) else it
        }
        return syncAutomationRules(updated)
    }

    override suspend fun updateManualOverridePolicy(policy: ManualOverridePolicy): Result<Unit> {
        updatePreferences { it.copy(manualOverridePolicy = policy) }
        val prefs = _preferences.value
        if (prefs.mockModeEnabled) {
            _snapshot.update { it.copy(lastActionMessage = "Manual override policy saved (${policy.overrideDurationMinutes}m)") }
            return Result.success(Unit)
        }
        val res = restClient.postSettings(
            prefs.esp32Host,
            prefs.esp32Port,
            SettingsCommandRequest(
                overridePolicy = StateSyncReducer.toWirePolicy(policy),
                commandId = newCommandId()
            )
        )
        return res.mapCatching { body ->
            if (!body.ok) throw Esp32ApiException(body.error?.message ?: "ESP32 rejected override policy")
            _snapshot.update { it.copy(lastActionMessage = "Override policy synced with ESP32") }
        }.onFailure { ex -> _snapshot.update { it.copy(lastActionError = ex.message) } }
    }

    private suspend fun syncAutomationRules(rules: List<AutomationRule>): Result<Unit> =
        withCommandLock("automation") {
            val prefs = _preferences.value
            if (prefs.mockModeEnabled) {
                delay(160L)
                _snapshot.update { it.copy(automationRules = rules, lastActionMessage = "Automation rules updated (simulated)") }
                return@withCommandLock Result.success(Unit)
            }
            val esp32Rules = rules.filter { it.execution == ExecutionLocation.ESP32 }
            val res = restClient.postAutomation(
                prefs.esp32Host,
                prefs.esp32Port,
                AutomationCommandRequest(
                    rules = esp32Rules.map(StateSyncReducer::toWireRule),
                    overridePolicy = StateSyncReducer.toWirePolicy(prefs.manualOverridePolicy),
                    commandId = newCommandId()
                )
            )
            res.mapCatching { body ->
                if (!body.ok) throw Esp32ApiException(body.error?.message ?: "ESP32 rejected automation rules")
                val phoneRules = rules.filter { it.execution != ExecutionLocation.ESP32 }
                val confirmedEsp = body.rules?.map(StateSyncReducer::toDomainRule) ?: esp32Rules
                _snapshot.update { it.copy(automationRules = confirmedEsp + phoneRules, lastActionMessage = "ESP32 automation rules synced") }
            }.onFailure { ex -> _snapshot.update { it.copy(lastActionError = ex.message) } }
        }

    // --- Mock-only test helpers (guaranteed no-ops in Live mode) ---

    override fun simulateLightWallSwitch() {
        if (!_preferences.value.mockModeEnabled) return
        val now = System.currentTimeMillis()
        val policy = _preferences.value.manualOverridePolicy
        val overrideUntil = if (policy.respectWallSwitch && policy.overrideDurationMinutes > 0) {
            now + policy.overrideDurationMillis
        } else null
        _snapshot.update { s ->
            val nextOn = !(s.light.isOn ?: false)
            s.copy(
                light = s.light.copy(
                    isOn = nextOn,
                    source = RelaySource.WALL_SWITCH,
                    remainingAutoOffSeconds = 0,
                    lastChangedMillis = now,
                    manualOverrideUntilMillis = overrideUntil
                ),
                lastActionMessage = "Wall switch flipped ${_preferences.value.lightName} ${if (nextOn) "ON" else "OFF"} (override active)",
                lastUpdatedMillis = now
            )
        }
    }

    override fun simulateFanWallSwitch() {
        if (!_preferences.value.mockModeEnabled) return
        val now = System.currentTimeMillis()
        val policy = _preferences.value.manualOverridePolicy
        val overrideUntil = if (policy.respectWallSwitch && policy.overrideDurationMinutes > 0) {
            now + policy.overrideDurationMillis
        } else null
        _snapshot.update { s ->
            val nextOn = !(s.fan.isOn ?: false)
            s.copy(
                fan = s.fan.copy(
                    isOn = nextOn,
                    source = RelaySource.WALL_SWITCH,
                    remainingAutoOffSeconds = 0,
                    lastChangedMillis = now,
                    manualOverrideUntilMillis = overrideUntil
                ),
                lastActionMessage = "Wall switch flipped ${_preferences.value.fanName} ${if (nextOn) "ON" else "OFF"} (override active)",
                lastUpdatedMillis = now
            )
        }
    }

    override fun simulateMotionBurst() {
        if (!_preferences.value.mockModeEnabled) return
        val now = System.currentTimeMillis()
        _snapshot.update { s ->
            val alert = AlertEntry(
                id = "mock-motion-$now",
                timestampMillis = now,
                severity = AlertSeverity.INFO,
                code = "MOTION",
                message = "Simulated PIR motion detected in room",
                source = DataSource.MOCK
            )
            val withMotion = s.copy(
                pir = s.pir.copy(motionDetected = true, status = SensorHealth.OK, lastMotionMillis = now, lastUpdatedMillis = now),
                motionHistory = (listOf(MotionEvent("m-$now", now, true)) + s.motionHistory).take(30),
                alerts = (listOf(alert) + s.alerts).take(50),
                lastUpdatedMillis = now
            )
            val evaluated = applyLocalAutomationInMock(withMotion, now)
            evaluateNotifications(s, evaluated)
            evaluated
        }
        scope.launch {
            delay(4_500L)
            _snapshot.update { s -> s.copy(pir = s.pir.copy(motionDetected = false)) }
        }
    }

    override fun simulateTempSpike() {
        if (!_preferences.value.mockModeEnabled) return
        _snapshot.update { s ->
            val spiked = mockSource.applyForcedTemperature(s, s.dht11.highTempThresholdC + 2.0)
            val evaluated = applyLocalAutomationInMock(spiked)
            evaluateNotifications(s, evaluated)
            evaluated.copy(lastActionMessage = "Simulated temperature spike (${evaluated.dht11.temperatureC?.toInt()}°C)")
        }
    }

    override fun simulateTempSafeReturn() {
        if (!_preferences.value.mockModeEnabled) return
        _snapshot.update { s ->
            val safeTemp = s.dht11.highTempThresholdC - s.dht11.tempHysteresisC - 1.0
            val cooled = mockSource.applyForcedTemperature(s, safeTemp)
            val evaluated = applyLocalAutomationInMock(cooled)
            evaluated.copy(lastActionMessage = "Simulated safe return (${evaluated.dht11.temperatureC?.toInt()}°C)")
        }
    }

    override fun simulateSensorFailure() {
        if (!_preferences.value.mockModeEnabled) return
        val now = System.currentTimeMillis()
        _snapshot.update { s ->
            val alert = AlertEntry(
                id = "mock-dht-err-$now",
                timestampMillis = now,
                severity = AlertSeverity.CRITICAL,
                code = "DHT11_FAULT",
                message = "Simulated DHT11 checksum error — no fabricated values displayed.",
                source = DataSource.MOCK
            )
            s.copy(
                dht11 = s.dht11.copy(status = SensorHealth.ERROR, temperatureC = null, humidityPct = null, lastUpdatedMillis = now),
                alerts = (listOf(alert) + s.alerts).take(50),
                lastActionError = "DHT11 read fault (simulated)"
            )
        }
    }

    override fun simulateConnectionError() {
        if (!_preferences.value.mockModeEnabled) return
        val now = System.currentTimeMillis()
        _snapshot.update { s ->
            val alert = AlertEntry(
                id = "mock-err-$now",
                timestampMillis = now,
                severity = AlertSeverity.CRITICAL,
                code = "CONNECTION_TIMEOUT",
                message = "Simulated timeout communicating with ESP32",
                source = DataSource.MOCK
            )
            s.copy(
                connectionState = ConnectionState.Error(
                    host = "mock.smartroom.local",
                    message = "Simulated connection timeout (tap Connect to recover)",
                    code = "TIMEOUT"
                ),
                alerts = (listOf(alert) + s.alerts).take(50),
                lastActionError = "Simulated ESP32 timeout"
            )
        }
    }

    private fun applyLocalAutomationInMock(
        current: SmartRoomSnapshot,
        nowMillis: Long = System.currentTimeMillis()
    ): SmartRoomSnapshot {
        val policy = _preferences.value.manualOverridePolicy
        val result = AutomationEngine.evaluate(current, policy, nowMillis)
        var next = current
        val newAlerts = mutableListOf<AlertEntry>()

        result.lightDecision?.let { d ->
            if (d.blockedReason == null) {
                next = next.copy(
                    light = next.light.copy(
                        isOn = d.targetOn,
                        source = RelaySource.AUTOMATION,
                        lastChangedMillis = nowMillis
                    )
                )
                newAlerts += AlertEntry(
                    id = "auto-light-$nowMillis",
                    timestampMillis = nowMillis,
                    severity = AlertSeverity.INFO,
                    code = "ESP32_AUTO",
                    message = "${d.rule.name}: ${_preferences.value.lightName} → ${if (d.targetOn) "ON" else "OFF"}",
                    source = DataSource.MOCK
                )
            }
        }

        result.fanDecision?.let { d ->
            if (d.blockedReason == null) {
                next = next.copy(
                    fan = next.fan.copy(
                        isOn = d.targetOn,
                        source = RelaySource.AUTOMATION,
                        lastChangedMillis = nowMillis
                    )
                )
                newAlerts += AlertEntry(
                    id = "auto-fan-$nowMillis",
                    timestampMillis = nowMillis,
                    severity = AlertSeverity.INFO,
                    code = "ESP32_AUTO",
                    message = "${d.rule.name}: ${_preferences.value.fanName} → ${if (d.targetOn) "ON" else "OFF"}",
                    source = DataSource.MOCK
                )
            }
        }

        result.buzzerTempAlertActive?.let { active ->
            val enabled = next.buzzer.enabled == true
            next = next.copy(
                buzzer = next.buzzer.copy(
                    tempAlertActive = active,
                    active = active && enabled,
                    lastUpdatedMillis = nowMillis
                )
            )
            newAlerts += AlertEntry(
                id = "auto-temp-$nowMillis",
                timestampMillis = nowMillis,
                severity = if (active) AlertSeverity.WARNING else AlertSeverity.INFO,
                code = if (active) "HIGH_TEMP" else "TEMP_SAFE",
                message = if (active) "High temperature alert activated buzzer (hysteresis armed)"
                else "Temperature returned to safe range — buzzer alert cleared",
                source = DataSource.MOCK
            )
        }

        return if (newAlerts.isNotEmpty()) {
            next.copy(alerts = (newAlerts + next.alerts).take(50))
        } else next
    }

    override fun clearAlerts() {
        _snapshot.update { it.copy(alerts = emptyList()) }
    }

    override fun clearMessages() {
        _snapshot.update { it.copy(lastActionError = null, lastActionMessage = null) }
    }

    override fun startMdnsDiscovery() = mdnsDiscovery.start()
    override fun stopMdnsDiscovery() = mdnsDiscovery.stop()

    override suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        val next = transform(_preferences.value)
        _preferences.value = next
        preferencesDataStore.save(next)
    }

    private fun evaluateNotifications(previous: SmartRoomSnapshot, current: SmartRoomSnapshot) {
        val prefs = _preferences.value
        if (!prefs.notificationsEnabled) return

        val motionRuleEnabled = current.automationRules.any {
            it.execution == ExecutionLocation.ANDROID_APP &&
                it.actionType == AutomationActionType.PHONE_NOTIFICATION &&
                it.enabled
        }
        if (prefs.motionNotificationsEnabled &&
            motionRuleEnabled &&
            current.pir.motionDetected == true &&
            previous.pir.motionDetected != true
        ) {
            notifier.notify(
                key = "motion",
                title = "${prefs.pirName} Alert",
                message = "Motion detected in your room",
                cooldownMs = current.pir.cooldownSeconds * 1000L
            )
        }

        if (prefs.thresholdNotificationsEnabled && current.dht11.alertsEnabled && current.dht11.status == SensorHealth.OK) {
            val temp = current.dht11.temperatureC
            if (temp != null && temp > current.dht11.highTempThresholdC) {
                notifier.notify(
                    key = "high_temp",
                    title = "High Temperature Warning",
                    message = "Room temperature reached ${TemperatureFormatter.formatInteger(temp, prefs.temperatureUnit)}",
                    cooldownMs = 60_000L
                )
            }
            val hum = current.dht11.humidityPct
            if (hum != null && hum > current.dht11.highHumidityThresholdPct) {
                notifier.notify(
                    key = "high_hum",
                    title = "High Humidity Warning",
                    message = "Room humidity reached ${TemperatureFormatter.formatHumidity(hum)}",
                    cooldownMs = 60_000L
                )
            }
        }
    }

    private suspend fun withCommandLock(target: String, block: suspend () -> Result<Unit>): Result<Unit> {
        if (!inFlightTargets.add(target)) {
            return Result.failure(IllegalStateException("Command already in progress for $target"))
        }
        return try {
            block()
        } finally {
            inFlightTargets.remove(target)
        }
    }

    private fun newCommandId(): String = "cmd-${UUID.randomUUID().toString().take(8)}"
}
