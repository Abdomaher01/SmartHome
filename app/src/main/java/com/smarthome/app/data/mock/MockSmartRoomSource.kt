package com.smarthome.app.data.mock

import com.smarthome.app.domain.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Generates clearly flagged SIMULATED telemetry for testing all SmartRoom screens
 * before the ESP32 firmware is ready. NEVER used when Live ESP32 mode is active.
 *
 * Key guarantee: the latest point in `sensorHistory` ALWAYS equals the exact
 * current `dht11.temperatureC` and `dht11.humidityPct` so Home, Sensors, and
 * Device screens never disagree.
 */
class MockSmartRoomSource {

    private var baseTempC = 25.0
    private var baseHumidityPct = 49.0
    private var uptimeSeconds = 12_420L
    private var rssi = -56

    fun createInitialSnapshot(): SmartRoomSnapshot {
        val now = System.currentTimeMillis()
        baseTempC = 25.0
        baseHumidityPct = 49.0

        // Non-repeating realistic history ending exactly at current DHT11 reading (25°C / 49%)
        val tempOffsets = listOf(-2, -2, -1, -1, -1, 0, -1, 0, 0, 1, 1, 0, 1, 0, -1, 0, 0, 1, 0, 0)
        val humOffsets = listOf(4, 3, 4, 2, 2, 1, 2, 1, 0, -1, -2, -1, 0, 1, 1, 0, 1, 0, 0, 0)
        val history = tempOffsets.indices.map { i ->
            val stepsFromEnd = tempOffsets.lastIndex - i
            SensorHistoryPoint(
                timestampMillis = now - stepsFromEnd * 60_000L,
                temperatureC = (25 + tempOffsets[i]).toDouble(),
                humidityPct = (49 + humOffsets[i]).toDouble()
            )
        }

        val motionHistory = listOf(
            MotionEvent("mock-m1", now - 45_000L, true),
            MotionEvent("mock-m2", now - 6 * 60_000L, true),
            MotionEvent("mock-m3", now - 19 * 60_000L, true)
        )

        val rules = listOf(
            AutomationRule(
                id = "rule-motion-light-on",
                name = "Motion Turns Light On",
                enabled = true,
                triggerType = AutomationTriggerType.MOTION_DETECTED,
                actionType = AutomationActionType.LIGHT_ON,
                execution = ExecutionLocation.ESP32,
                priority = 70
            ),
            AutomationRule(
                id = "rule-no-motion-light-off",
                name = "No Motion Auto-Off",
                enabled = true,
                triggerType = AutomationTriggerType.NO_MOTION_DURATION,
                durationSeconds = 300,
                actionType = AutomationActionType.LIGHT_OFF,
                execution = ExecutionLocation.ESP32,
                priority = 60
            ),
            AutomationRule(
                id = "rule-high-temp-buzzer",
                name = "High Temp Buzzer Alert",
                enabled = true,
                triggerType = AutomationTriggerType.TEMPERATURE_ABOVE,
                thresholdValue = 32.0,
                hysteresisC = 2.0,
                actionType = AutomationActionType.BUZZER_ALERT,
                execution = ExecutionLocation.ESP32,
                priority = 90
            ),
            AutomationRule(
                id = "rule-safe-temp-stop",
                name = "Safe Temp Stops Alert",
                enabled = true,
                triggerType = AutomationTriggerType.TEMPERATURE_BELOW_SAFE,
                thresholdValue = 32.0,
                hysteresisC = 2.0,
                actionType = AutomationActionType.BUZZER_STOP,
                execution = ExecutionLocation.ESP32,
                priority = 85
            ),
            AutomationRule(
                id = "rule-motion-phone-notify",
                name = "Motion Phone Notification",
                enabled = true,
                triggerType = AutomationTriggerType.MOTION_DETECTED,
                actionType = AutomationActionType.PHONE_NOTIFICATION,
                execution = ExecutionLocation.ANDROID_APP,
                priority = 40
            )
        )

        val alerts = listOf(
            AlertEntry(
                id = "mock-a1",
                timestampMillis = now - 30_000L,
                severity = AlertSeverity.INFO,
                code = "MOCK_MODE",
                message = "Simulated Mock Mode active — values are simulated, not live ESP32 hardware.",
                source = DataSource.MOCK
            )
        )

        return SmartRoomSnapshot(
            dataSource = DataSource.MOCK,
            connectionState = ConnectionState.Connected(
                host = "mock.smartroom.local",
                mode = ConnectionMode.SAME_ROUTER,
                deviceName = "SmartRoom-ESP32 (Mock)",
                firmwareVersion = "1.1.0-sim",
                ssid = "SimulatedWiFi",
                rssi = rssi,
                uptimeSeconds = uptimeSeconds,
                freeHeapBytes = 214_800L,
                timeSynced = true,
                connectedAtMillis = now - 300_000L
            ),
            capabilities = HardwareCapabilities(
                oledBrightness = CapabilityStatus.SUPPORTED,
                oledCustomText = CapabilityStatus.SUPPORTED,
                buzzerVolume = CapabilityStatus.NOT_SUPPORTED,
                rtcTime = CapabilityStatus.NOT_SUPPORTED,
                relayAutoOffTimer = CapabilityStatus.SUPPORTED,
                localAutomation = CapabilityStatus.SUPPORTED,
                dht11Calibration = CapabilityStatus.SUPPORTED,
                fanMotorRatedRelay = CapabilityStatus.UNKNOWN,
                maxAutomationRules = 8,
                isSimulated = true
            ),
            light = RelayState(
                isOn = true,
                source = RelaySource.WALL_SWITCH,
                autoOffSeconds = 0,
                remainingAutoOffSeconds = 0,
                lastChangedMillis = now - 120_000L
            ),
            fan = FanState(
                isOn = false,
                source = RelaySource.APP,
                autoOffSeconds = 0,
                remainingAutoOffSeconds = 0,
                lastChangedMillis = now - 240_000L
            ),
            pir = PirState(
                motionDetected = false,
                enabled = true,
                status = SensorHealth.OK,
                cooldownSeconds = 15,
                automationEnabled = true,
                lastMotionMillis = now - 45_000L,
                lastUpdatedMillis = now
            ),
            oled = OledState(
                enabled = true,
                brightness = 78,
                timeoutSeconds = 60,
                layout = OledLayout.SUMMARY,
                showTemperature = true,
                showHumidity = true,
                showMotion = true,
                showWifi = true,
                showTime = false,
                customText = "SmartRoom Ready",
                lastUpdatedMillis = now
            ),
            dht11 = Dht11State(
                enabled = true,
                status = SensorHealth.OK,
                temperatureC = 25.0,
                humidityPct = 49.0,
                highTempThresholdC = 32.0,
                highHumidityThresholdPct = 75.0,
                tempHysteresisC = 2.0,
                tempOffsetC = 0.0,
                humidityOffsetPct = 0.0,
                alertsEnabled = true,
                lastUpdatedMillis = now
            ),
            buzzer = BuzzerState(
                enabled = true,
                active = false,
                tempAlertActive = false,
                pattern = BuzzerPattern.DOUBLE_BEEP,
                durationMs = 500,
                volume = null,
                triggers = setOf(BuzzerTrigger.HIGH_TEMP),
                lastUpdatedMillis = now
            ),
            sensorHistory = history,
            motionHistory = motionHistory,
            alerts = alerts,
            automationRules = rules,
            lastUpdatedMillis = now
        )
    }

    /** Advances simulated sensors gently, respecting DHT11 integer resolution & fault states. */
    fun nextTick(current: SmartRoomSnapshot, tickSeconds: Int = 10): SmartRoomSnapshot {
        val now = System.currentTimeMillis()
        uptimeSeconds += tickSeconds
        rssi = (-52 - Random.nextInt(10))

        val conn = current.connectionState
        val nextConn = if (conn is ConnectionState.Connected) {
            conn.copy(rssi = rssi, uptimeSeconds = uptimeSeconds)
        } else conn

        val nextLight = decrementAutoOff(current.light, tickSeconds, now)
        val nextFan = decrementFanAutoOff(current.fan, tickSeconds, now)

        // If DHT11 is currently in a simulated fault state, DO NOT overwrite it with fake normal readings!
        if (current.dht11.status == SensorHealth.ERROR || current.dht11.status == SensorHealth.UNAVAILABLE) {
            return current.copy(
                connectionState = nextConn,
                light = nextLight,
                fan = nextFan,
                lastUpdatedMillis = now
            )
        }

        // Gentle random walk clamped within DHT11 spec (0–50°C, 20–90%RH)
        val deltaT = when (Random.nextInt(5)) {
            0 -> -0.4
            4 -> 0.4
            else -> 0.0
        }
        baseTempC = (baseTempC + deltaT).coerceIn(20.0, 38.0)
        val calibratedTemp = (baseTempC + current.dht11.tempOffsetC).roundToInt().coerceIn(0, 50).toDouble()

        val deltaH = when (Random.nextInt(5)) {
            0 -> -1.0
            4 -> 1.0
            else -> 0.0
        }
        baseHumidityPct = (baseHumidityPct + deltaH).coerceIn(30.0, 82.0)
        val calibratedHumidity = (baseHumidityPct + current.dht11.humidityOffsetPct)
            .roundToInt()
            .coerceIn(20, 90)
            .toDouble()

        val newPoint = SensorHistoryPoint(now, calibratedTemp, calibratedHumidity)
        val updatedHistory = (current.sensorHistory + newPoint).takeLast(90)

        return current.copy(
            connectionState = nextConn,
            light = nextLight,
            fan = nextFan,
            dht11 = current.dht11.copy(
                status = SensorHealth.OK,
                temperatureC = calibratedTemp,
                humidityPct = calibratedHumidity,
                lastUpdatedMillis = now
            ),
            pir = current.pir.copy(lastUpdatedMillis = now),
            sensorHistory = updatedHistory,
            lastUpdatedMillis = now
        )
    }

    fun applyForcedTemperature(current: SmartRoomSnapshot, tempC: Double): SmartRoomSnapshot {
        val now = System.currentTimeMillis()
        baseTempC = tempC.coerceIn(0.0, 50.0)
        val calibrated = (baseTempC + current.dht11.tempOffsetC).roundToInt().coerceIn(0, 50).toDouble()
        val hum = current.dht11.humidityPct ?: baseHumidityPct
        val point = SensorHistoryPoint(now, calibrated, hum)
        return current.copy(
            dht11 = current.dht11.copy(
                status = SensorHealth.OK,
                temperatureC = calibrated,
                humidityPct = hum,
                lastUpdatedMillis = now
            ),
            sensorHistory = (current.sensorHistory + point).takeLast(90),
            lastUpdatedMillis = now
        )
    }

    private fun decrementAutoOff(light: RelayState, tickSeconds: Int, now: Long): RelayState {
        if (light.isOn != true || light.remainingAutoOffSeconds <= 0) return light
        val remaining = (light.remainingAutoOffSeconds - tickSeconds).coerceAtLeast(0)
        return if (remaining == 0) {
            light.copy(
                isOn = false,
                source = RelaySource.TIMER,
                remainingAutoOffSeconds = 0,
                lastChangedMillis = now
            )
        } else {
            light.copy(remainingAutoOffSeconds = remaining)
        }
    }

    private fun decrementFanAutoOff(fan: FanState, tickSeconds: Int, now: Long): FanState {
        if (fan.isOn != true || fan.remainingAutoOffSeconds <= 0) return fan
        val remaining = (fan.remainingAutoOffSeconds - tickSeconds).coerceAtLeast(0)
        return if (remaining == 0) {
            fan.copy(
                isOn = false,
                source = RelaySource.TIMER,
                remainingAutoOffSeconds = 0,
                lastChangedMillis = now
            )
        } else {
            fan.copy(remainingAutoOffSeconds = remaining)
        }
    }
}
