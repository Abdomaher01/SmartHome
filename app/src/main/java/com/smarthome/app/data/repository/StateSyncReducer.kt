package com.smarthome.app.data.repository

import com.smarthome.app.data.api.*
import com.smarthome.app.domain.model.*

/**
 * Pure state-synchronization reducer.
 * Guarantees that:
 * 1. ESP32 is the source of truth for Room Light, Ceiling Fan, OLED, Buzzer, and sensors.
 * 2. Missing / failed sensor readings remain `null` / ERROR / UNAVAILABLE in Live mode.
 * 3. Unreported firmware capabilities remain `CapabilityStatus.UNKNOWN`.
 * 4. `sensorHistory` latest point always mirrors the authoritative `dht11` reading.
 */
object StateSyncReducer {

    fun normalizeTimestampMillis(wireTimestamp: Long?, fallbackMillis: Long = System.currentTimeMillis()): Long {
        if (wireTimestamp == null || wireTimestamp <= 0L) return fallbackMillis
        return if (wireTimestamp < 10_000_000_000L) wireTimestamp * 1000L else wireTimestamp
    }

    fun applyStatus(
        current: SmartRoomSnapshot,
        dto: StatusResponseDto,
        host: String,
        mode: ConnectionMode
    ): SmartRoomSnapshot {
        val c = dto.capabilities
        val caps = HardwareCapabilities(
            oledBrightness = CapabilityStatus.fromNullableBoolean(c.oledBrightness),
            oledCustomText = CapabilityStatus.fromNullableBoolean(c.oledCustomText),
            buzzerVolume = CapabilityStatus.fromNullableBoolean(c.buzzerVolume),
            rtcTime = CapabilityStatus.fromNullableBoolean(c.rtcTime),
            relayAutoOffTimer = CapabilityStatus.fromNullableBoolean(c.relayAutoOffTimer),
            localAutomation = CapabilityStatus.fromNullableBoolean(c.localAutomation),
            dht11Calibration = CapabilityStatus.fromNullableBoolean(c.dht11Calibration),
            fanMotorRatedRelay = CapabilityStatus.fromNullableBoolean(c.fanMotorRatedRelay),
            maxAutomationRules = c.maxAutomationRules,
            isSimulated = false
        )
        val conn = ConnectionState.Connected(
            host = dto.ip ?: host,
            mode = mode,
            deviceName = dto.deviceName,
            firmwareVersion = dto.firmwareVersion,
            ssid = dto.ssid,
            rssi = dto.rssi,
            uptimeSeconds = dto.uptimeSeconds,
            freeHeapBytes = dto.freeHeapBytes,
            timeSynced = dto.timeSynced,
            connectedAtMillis = System.currentTimeMillis()
        )
        return current.copy(
            dataSource = DataSource.REAL,
            connectionState = conn,
            capabilities = caps
        )
    }

    fun applySensors(current: SmartRoomSnapshot, dto: SensorsResponseDto): SmartRoomSnapshot {
        val ts = normalizeTimestampMillis(dto.timestamp)
        val dhtHealth = SensorHealth.fromWire(dto.dhtStatus)
        val pirHealth = SensorHealth.fromWire(dto.pirStatus)
        val temp = if (dhtHealth == SensorHealth.OK) dto.temperature else null
        val hum = if (dhtHealth == SensorHealth.OK) dto.humidity else null

        val nextHistory = if (temp != null || hum != null) {
            (current.sensorHistory + SensorHistoryPoint(ts, temp, hum)).takeLast(90)
        } else {
            current.sensorHistory
        }

        val nextMotionHistory = if (dto.motion == true && current.pir.motionDetected != true) {
            (listOf(MotionEvent("pir-$ts", ts, true)) + current.motionHistory).take(30)
        } else {
            current.motionHistory
        }

        return current.copy(
            dht11 = current.dht11.copy(
                status = dhtHealth,
                temperatureC = temp,
                humidityPct = hum,
                tempOffsetC = dto.dhtTempOffsetC,
                humidityOffsetPct = dto.dhtHumidityOffsetPct,
                lastUpdatedMillis = ts
            ),
            pir = current.pir.copy(
                status = pirHealth,
                motionDetected = if (pirHealth == SensorHealth.OK) dto.motion else null,
                lastMotionMillis = dto.lastMotionTimestamp?.let { normalizeTimestampMillis(it, ts) }
                    ?: current.pir.lastMotionMillis,
                lastUpdatedMillis = ts
            ),
            sensorHistory = nextHistory,
            motionHistory = nextMotionHistory,
            lastUpdatedMillis = ts
        )
    }

    fun applyDevices(current: SmartRoomSnapshot, dto: DevicesResponseDto): SmartRoomSnapshot {
        val ts = normalizeTimestampMillis(dto.timestamp)
        val dhtHealth = SensorHealth.fromWire(dto.dht11.status)
        val pirHealth = SensorHealth.fromWire(dto.pir.status)
        val temp = if (dhtHealth == SensorHealth.OK) dto.dht11.temperature else null
        val hum = if (dhtHealth == SensorHealth.OK) dto.dht11.humidity else null

        val nextHistory = if (temp != null || hum != null) {
            val last = current.sensorHistory.lastOrNull()
            if (last == null || last.temperatureC != temp || last.humidityPct != hum) {
                (current.sensorHistory + SensorHistoryPoint(ts, temp, hum)).takeLast(90)
            } else current.sensorHistory
        } else current.sensorHistory

        return current.copy(
            light = RelayState(
                isOn = dto.relay.state,
                source = RelaySource.fromWire(dto.relay.source),
                autoOffSeconds = dto.relay.autoOffSeconds,
                remainingAutoOffSeconds = dto.relay.remainingAutoOffSeconds,
                lastChangedMillis = dto.relay.lastChangedTimestamp?.let { normalizeTimestampMillis(it, ts) },
                manualOverrideUntilMillis = dto.relay.manualOverrideUntilTimestamp?.let { normalizeTimestampMillis(it) },
                isPending = false
            ),
            fan = FanState(
                isOn = dto.fan.state,
                source = RelaySource.fromWire(dto.fan.source),
                autoOffSeconds = dto.fan.autoOffSeconds,
                remainingAutoOffSeconds = dto.fan.remainingAutoOffSeconds,
                lastChangedMillis = dto.fan.lastChangedTimestamp?.let { normalizeTimestampMillis(it, ts) },
                manualOverrideUntilMillis = dto.fan.manualOverrideUntilTimestamp?.let { normalizeTimestampMillis(it) },
                isPending = false
            ),
            pir = PirState(
                motionDetected = if (pirHealth == SensorHealth.OK) dto.pir.motion else null,
                enabled = dto.pir.enabled,
                status = pirHealth,
                cooldownSeconds = dto.pir.cooldownSeconds,
                automationEnabled = dto.pir.automationEnabled,
                lastMotionMillis = dto.pir.lastMotionTimestamp?.let { normalizeTimestampMillis(it, ts) },
                lastUpdatedMillis = ts,
                isPending = false
            ),
            oled = OledState(
                enabled = dto.oled.enabled,
                brightness = dto.oled.brightness,
                timeoutSeconds = dto.oled.timeoutSeconds,
                layout = OledLayout.fromWire(dto.oled.layout),
                showTemperature = dto.oled.showTemperature,
                showHumidity = dto.oled.showHumidity,
                showMotion = dto.oled.showMotion,
                showWifi = dto.oled.showWifi,
                showTime = dto.oled.showTime,
                customText = dto.oled.customText,
                lastUpdatedMillis = ts,
                isPending = false
            ),
            dht11 = Dht11State(
                enabled = dto.dht11.enabled,
                status = dhtHealth,
                temperatureC = temp,
                humidityPct = hum,
                highTempThresholdC = dto.dht11.highTempThresholdC,
                highHumidityThresholdPct = dto.dht11.highHumidityThresholdPct,
                tempHysteresisC = dto.dht11.tempHysteresisC,
                tempOffsetC = dto.dht11.tempOffsetC,
                humidityOffsetPct = dto.dht11.humidityOffsetPct,
                alertsEnabled = dto.dht11.alertsEnabled,
                lastUpdatedMillis = dto.dht11.lastUpdatedTimestamp?.let { normalizeTimestampMillis(it, ts) } ?: ts,
                isPending = false
            ),
            buzzer = BuzzerState(
                enabled = dto.buzzer.enabled,
                active = dto.buzzer.active,
                tempAlertActive = dto.buzzer.tempAlertActive,
                pattern = BuzzerPattern.fromWire(dto.buzzer.pattern),
                durationMs = dto.buzzer.durationMs,
                volume = dto.buzzer.volume,
                triggers = dto.buzzer.triggers.mapNotNull(BuzzerTrigger::fromWire).toSet(),
                lastUpdatedMillis = ts,
                isPending = false
            ),
            automationRules = dto.automation.map(::toDomainRule),
            sensorHistory = nextHistory,
            lastUpdatedMillis = ts
        )
    }

    fun applyWsEvent(current: SmartRoomSnapshot, event: WsEventDto): SmartRoomSnapshot {
        val ts = normalizeTimestampMillis(event.timestamp)
        return when (event.type.lowercase()) {
            "device_state" -> when (event.device?.lowercase()) {
                "relay", "light" -> current.copy(
                    light = current.light.copy(
                        isOn = event.state ?: current.light.isOn,
                        source = RelaySource.fromWire(event.source),
                        lastChangedMillis = ts,
                        manualOverrideUntilMillis = event.manualOverrideUntilTimestamp
                            ?.let { normalizeTimestampMillis(it) }
                            ?: current.light.manualOverrideUntilMillis,
                        isPending = false,
                        lastError = null
                    ),
                    lastUpdatedMillis = ts
                )
                "fan" -> current.copy(
                    fan = current.fan.copy(
                        isOn = event.state ?: current.fan.isOn,
                        source = RelaySource.fromWire(event.source),
                        lastChangedMillis = ts,
                        manualOverrideUntilMillis = event.manualOverrideUntilTimestamp
                            ?.let { normalizeTimestampMillis(it) }
                            ?: current.fan.manualOverrideUntilMillis,
                        isPending = false,
                        lastError = null
                    ),
                    lastUpdatedMillis = ts
                )
                "oled" -> current.copy(
                    oled = current.oled.copy(
                        enabled = event.state ?: current.oled.enabled,
                        lastUpdatedMillis = ts,
                        isPending = false
                    ),
                    lastUpdatedMillis = ts
                )
                "buzzer" -> current.copy(
                    buzzer = current.buzzer.copy(
                        active = event.state ?: current.buzzer.active,
                        lastUpdatedMillis = ts,
                        isPending = false
                    ),
                    lastUpdatedMillis = ts
                )
                else -> current
            }

            "sensor_update" -> {
                val dhtHealth = event.dhtStatus?.let(SensorHealth::fromWire) ?: current.dht11.status
                val pirHealth = event.pirStatus?.let(SensorHealth::fromWire) ?: current.pir.status
                val temp = if (dhtHealth == SensorHealth.OK) event.temperature else null
                val hum = if (dhtHealth == SensorHealth.OK) event.humidity else null
                val nextHistory = if (temp != null || hum != null) {
                    (current.sensorHistory + SensorHistoryPoint(ts, temp, hum)).takeLast(90)
                } else current.sensorHistory
                val nextMotion = if (event.motion == true && current.pir.motionDetected != true) {
                    (listOf(MotionEvent("pir-$ts", ts, true)) + current.motionHistory).take(30)
                } else current.motionHistory

                current.copy(
                    dht11 = current.dht11.copy(
                        status = dhtHealth,
                        temperatureC = if (dhtHealth == SensorHealth.OK) temp ?: current.dht11.temperatureC else null,
                        humidityPct = if (dhtHealth == SensorHealth.OK) hum ?: current.dht11.humidityPct else null,
                        lastUpdatedMillis = ts
                    ),
                    pir = current.pir.copy(
                        status = pirHealth,
                        motionDetected = if (pirHealth == SensorHealth.OK) event.motion ?: current.pir.motionDetected else null,
                        lastMotionMillis = if (event.motion == true) ts else current.pir.lastMotionMillis,
                        lastUpdatedMillis = ts
                    ),
                    sensorHistory = nextHistory,
                    motionHistory = nextMotion,
                    lastUpdatedMillis = ts
                )
            }

            "status" -> {
                val conn = current.connectionState
                val updatedConn = if (conn is ConnectionState.Connected) {
                    conn.copy(
                        rssi = event.rssi ?: conn.rssi,
                        uptimeSeconds = event.uptimeSeconds ?: conn.uptimeSeconds,
                        freeHeapBytes = event.freeHeapBytes ?: conn.freeHeapBytes
                    )
                } else conn
                current.copy(connectionState = updatedConn, lastUpdatedMillis = ts)
            }

            "alert" -> {
                val severity = when (event.severity?.lowercase()) {
                    "critical" -> AlertSeverity.CRITICAL
                    "warning" -> AlertSeverity.WARNING
                    else -> AlertSeverity.INFO
                }
                val entry = AlertEntry(
                    id = "alert-$ts-${event.code.orEmpty()}",
                    timestampMillis = ts,
                    severity = severity,
                    code = event.code ?: "ESP32_ALERT",
                    message = event.message ?: "ESP32 raised an alert",
                    source = current.dataSource
                )
                current.copy(alerts = (listOf(entry) + current.alerts).take(50), lastUpdatedMillis = ts)
            }

            "automation_triggered" -> {
                val entry = AlertEntry(
                    id = "auto-$ts-${event.ruleId.orEmpty()}",
                    timestampMillis = ts,
                    severity = AlertSeverity.INFO,
                    code = "AUTOMATION",
                    message = "${event.ruleName ?: "Automation"} triggered (${event.actionType ?: "action"})",
                    source = current.dataSource
                )
                current.copy(alerts = (listOf(entry) + current.alerts).take(50), lastUpdatedMillis = ts)
            }

            else -> current
        }
    }

    fun toDomainRule(dto: AutomationRuleDto): AutomationRule = AutomationRule(
        id = dto.id,
        name = dto.name,
        enabled = dto.enabled,
        triggerType = AutomationTriggerType.fromWire(dto.triggerType),
        thresholdValue = dto.thresholdValue,
        hysteresisC = dto.hysteresisC,
        durationSeconds = dto.durationSeconds,
        actionType = AutomationActionType.fromWire(dto.actionType),
        execution = ExecutionLocation.fromWire(dto.execution),
        priority = dto.priority
    )

    fun toWireRule(rule: AutomationRule): AutomationRuleDto = AutomationRuleDto(
        id = rule.id,
        name = rule.name,
        enabled = rule.enabled,
        triggerType = rule.triggerType.wire,
        thresholdValue = rule.thresholdValue,
        hysteresisC = rule.hysteresisC,
        durationSeconds = rule.durationSeconds,
        actionType = rule.actionType.wire,
        execution = rule.execution.wire,
        priority = rule.priority
    )

    fun toWirePolicy(policy: ManualOverridePolicy): ManualOverridePolicyDto = ManualOverridePolicyDto(
        overrideDurationMinutes = policy.overrideDurationMinutes,
        respectAppCommands = policy.respectAppCommands,
        respectWallSwitch = policy.respectWallSwitch,
        minSwitchIntervalSeconds = policy.minSwitchIntervalSeconds
    )
}
