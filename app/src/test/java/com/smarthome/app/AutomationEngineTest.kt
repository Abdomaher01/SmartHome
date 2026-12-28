package com.smarthome.app

import com.smarthome.app.domain.automation.AutomationEngine
import com.smarthome.app.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class AutomationEngineTest {

    private val policy = ManualOverridePolicy(
        overrideDurationMinutes = 15,
        respectAppCommands = true,
        respectWallSwitch = true,
        minSwitchIntervalSeconds = 10
    )

    @Test
    fun `manual override blocks motion automation from overriding user`() {
        val now = 1_000_000L
        val snapshot = SmartRoomSnapshot(
            light = RelayState(
                isOn = false,
                source = RelaySource.WALL_SWITCH,
                lastChangedMillis = now - 60_000L,
                manualOverrideUntilMillis = now + 10 * 60_000L
            ),
            pir = PirState(motionDetected = true, status = SensorHealth.OK, automationEnabled = true),
            automationRules = listOf(
                AutomationRule(
                    id = "r-on",
                    name = "Motion Light On",
                    enabled = true,
                    triggerType = AutomationTriggerType.MOTION_DETECTED,
                    actionType = AutomationActionType.LIGHT_ON,
                    execution = ExecutionLocation.ESP32,
                    priority = 70
                )
            )
        )

        val result = AutomationEngine.evaluate(snapshot, policy, now)
        assertNotNull(result.lightDecision)
        assertNotNull(result.lightDecision!!.blockedReason)
    }

    @Test
    fun `temperature hysteresis prevents flapping between alert and safe range`() {
        val now = 2_000_000L
        val rules = listOf(
            AutomationRule(
                id = "r-high",
                name = "High Temp",
                enabled = true,
                triggerType = AutomationTriggerType.TEMPERATURE_ABOVE,
                thresholdValue = 32.0,
                hysteresisC = 2.0,
                actionType = AutomationActionType.BUZZER_ALERT,
                execution = ExecutionLocation.ESP32,
                priority = 90
            ),
            AutomationRule(
                id = "r-safe",
                name = "Safe Temp",
                enabled = true,
                triggerType = AutomationTriggerType.TEMPERATURE_BELOW_SAFE,
                thresholdValue = 32.0,
                hysteresisC = 2.0,
                actionType = AutomationActionType.BUZZER_STOP,
                execution = ExecutionLocation.ESP32,
                priority = 85
            )
        )

        // 33°C > 32°C -> activates alert
        val hot = SmartRoomSnapshot(
            dht11 = Dht11State(status = SensorHealth.OK, temperatureC = 33.0),
            buzzer = BuzzerState(tempAlertActive = false),
            automationRules = rules
        )
        assertEquals(true, AutomationEngine.evaluate(hot, policy, now).buzzerTempAlertActive)

        // 31°C is inside hysteresis band (30..32) -> stays active, does NOT flap off
        val band = hot.copy(
            dht11 = hot.dht11.copy(temperatureC = 31.0),
            buzzer = BuzzerState(tempAlertActive = true)
        )
        assertNull(AutomationEngine.evaluate(band, policy, now).buzzerTempAlertActive)

        // 30°C <= (32 - 2) -> clears alert
        val safe = hot.copy(
            dht11 = hot.dht11.copy(temperatureC = 30.0),
            buzzer = BuzzerState(tempAlertActive = true)
        )
        assertEquals(false, AutomationEngine.evaluate(safe, policy, now).buzzerTempAlertActive)
    }

    @Test
    fun `tie priority conflicting rules are detected and preserve current state`() {
        val now = 3_000_000L
        val rules = listOf(
            AutomationRule(
                id = "r1",
                name = "Rule On",
                enabled = true,
                triggerType = AutomationTriggerType.MOTION_DETECTED,
                actionType = AutomationActionType.LIGHT_ON,
                execution = ExecutionLocation.ESP32,
                priority = 50
            ),
            AutomationRule(
                id = "r2",
                name = "Rule Off",
                enabled = true,
                triggerType = AutomationTriggerType.MOTION_DETECTED,
                actionType = AutomationActionType.LIGHT_OFF,
                execution = ExecutionLocation.ESP32,
                priority = 50
            )
        )
        val snap = SmartRoomSnapshot(
            light = RelayState(isOn = true, lastChangedMillis = now - 60_000L),
            pir = PirState(motionDetected = true, status = SensorHealth.OK, automationEnabled = true),
            automationRules = rules
        )
        val result = AutomationEngine.evaluate(snap, policy, now)
        assertTrue(result.conflicts.isNotEmpty())
        assertNotNull(result.lightDecision?.blockedReason)
    }

    @Test
    fun `android notification rule is never confused with ESP32 execution`() {
        val now = 4_000_000L
        val snap = SmartRoomSnapshot(
            pir = PirState(motionDetected = true, status = SensorHealth.OK, automationEnabled = true),
            automationRules = listOf(
                AutomationRule(
                    id = "notify",
                    name = "Motion Notify",
                    enabled = true,
                    triggerType = AutomationTriggerType.MOTION_DETECTED,
                    actionType = AutomationActionType.PHONE_NOTIFICATION,
                    execution = ExecutionLocation.ANDROID_APP,
                    priority = 40
                )
            )
        )
        val result = AutomationEngine.evaluate(snap, policy, now)
        assertTrue(result.shouldNotifyMotion)
        assertNull(result.lightDecision)
        assertEquals("Runs on Android", snap.automationRules.first().execution.badgeText)
    }
}
