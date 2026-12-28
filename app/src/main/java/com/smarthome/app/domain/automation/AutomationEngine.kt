package com.smarthome.app.domain.automation

import com.smarthome.app.domain.model.*

/**
 * Pure, deterministic automation evaluator used for:
 * - Conflict detection & resolution (highest priority wins; ties preserve current state).
 * - Temperature hysteresis (prevents buzzer flapping near threshold).
 * - Manual override protection (app / wall-switch commands hold off automation).
 * - Rapid ON/OFF switching protection (minimum switch interval per device).
 *
 * Local ESP32 hardware rules MUST execute on the ESP32 firmware in Live mode.
 * This engine enforces identical semantics in Mock Mode and powers rule conflict
 * diagnostics + Android notification evaluation in both modes.
 */
object AutomationEngine {

    data class DeviceDecision(
        val device: String,
        val targetOn: Boolean,
        val rule: AutomationRule,
        val blockedReason: String? = null
    )

    data class EvaluationResult(
        val lightDecision: DeviceDecision? = null,
        val fanDecision: DeviceDecision? = null,
        val buzzerTempAlertActive: Boolean? = null,
        val buzzerRule: AutomationRule? = null,
        val shouldNotifyMotion: Boolean = false,
        val conflicts: List<String> = emptyList()
    )

    /**
     * Detects enabled rules that can directly compete for the same device (e.g., light_on vs light_off).
     */
    fun detectPotentialConflicts(rules: List<AutomationRule>): List<String> {
        val enabled = rules.filter { it.enabled && it.actionType.targetDevice != null }
        val byDevice = enabled.groupBy { it.actionType.targetDevice!! }
        val warnings = mutableListOf<String>()

        byDevice.forEach { (device, deviceRules) ->
            val hasOn = deviceRules.any {
                it.actionType == AutomationActionType.LIGHT_ON ||
                    it.actionType == AutomationActionType.FAN_ON ||
                    it.actionType == AutomationActionType.BUZZER_ALERT
            }
            val hasOff = deviceRules.any {
                it.actionType == AutomationActionType.LIGHT_OFF ||
                    it.actionType == AutomationActionType.FAN_OFF ||
                    it.actionType == AutomationActionType.BUZZER_STOP
            }
            if (hasOn && hasOff) {
                val sorted = deviceRules.sortedByDescending { it.priority }
                val samePriority = sorted.zipWithNext().any { (a, b) ->
                    a.priority == b.priority && a.actionType != b.actionType
                }
                if (samePriority) {
                    warnings += "Tie priority conflict on $device: assign distinct priorities so rules do not fight."
                }
            }
        }
        return warnings
    }

    /**
     * Evaluates all enabled rules against the current snapshot at [nowMillis].
     */
    fun evaluate(
        snapshot: SmartRoomSnapshot,
        policy: ManualOverridePolicy,
        nowMillis: Long = System.currentTimeMillis()
    ): EvaluationResult {
        val conflicts = detectPotentialConflicts(snapshot.automationRules)
        val sortedRules = snapshot.automationRules
            .filter { it.enabled }
            .sortedByDescending { it.priority }

        val triggered = sortedRules.filter { rule -> isTriggered(rule, snapshot, nowMillis) }

        val lightDecision = resolveRelayDecision(
            device = "light",
            candidates = triggered.filter {
                it.actionType == AutomationActionType.LIGHT_ON || it.actionType == AutomationActionType.LIGHT_OFF
            },
            currentIsOn = snapshot.light.isOn,
            overrideUntilMillis = snapshot.light.manualOverrideUntilMillis,
            lastChangedMillis = snapshot.light.lastChangedMillis,
            policy = policy,
            nowMillis = nowMillis,
            isOnAction = { it == AutomationActionType.LIGHT_ON }
        )

        val fanDecision = resolveRelayDecision(
            device = "fan",
            candidates = triggered.filter {
                it.actionType == AutomationActionType.FAN_ON || it.actionType == AutomationActionType.FAN_OFF
            },
            currentIsOn = snapshot.fan.isOn,
            overrideUntilMillis = snapshot.fan.manualOverrideUntilMillis,
            lastChangedMillis = snapshot.fan.lastChangedMillis,
            policy = policy,
            nowMillis = nowMillis,
            isOnAction = { it == AutomationActionType.FAN_ON }
        )

        // Temperature alert hysteresis resolution
        val tempAlertStartRule = triggered.firstOrNull { it.actionType == AutomationActionType.BUZZER_ALERT }
        val tempAlertStopRule = triggered.firstOrNull { it.actionType == AutomationActionType.BUZZER_STOP }

        var nextTempAlert: Boolean? = null
        var buzzerRule: AutomationRule? = null
        if (tempAlertStartRule != null && tempAlertStopRule == null) {
            if (!snapshot.buzzer.tempAlertActive) {
                nextTempAlert = true
                buzzerRule = tempAlertStartRule
            }
        } else if (tempAlertStopRule != null && tempAlertStartRule == null) {
            if (snapshot.buzzer.tempAlertActive) {
                nextTempAlert = false
                buzzerRule = tempAlertStopRule
            }
        } else if (tempAlertStartRule != null && tempAlertStopRule != null) {
            if (tempAlertStartRule.priority > tempAlertStopRule.priority && !snapshot.buzzer.tempAlertActive) {
                nextTempAlert = true
                buzzerRule = tempAlertStartRule
            } else if (tempAlertStopRule.priority > tempAlertStartRule.priority && snapshot.buzzer.tempAlertActive) {
                nextTempAlert = false
                buzzerRule = tempAlertStopRule
            }
        }

        val notifyMotion = triggered.any {
            it.execution == ExecutionLocation.ANDROID_APP &&
                it.actionType == AutomationActionType.PHONE_NOTIFICATION
        }

        return EvaluationResult(
            lightDecision = lightDecision,
            fanDecision = fanDecision,
            buzzerTempAlertActive = nextTempAlert,
            buzzerRule = buzzerRule,
            shouldNotifyMotion = notifyMotion,
            conflicts = conflicts
        )
    }

    private fun isTriggered(rule: AutomationRule, snapshot: SmartRoomSnapshot, nowMillis: Long): Boolean {
        return when (rule.triggerType) {
            AutomationTriggerType.MOTION_DETECTED ->
                snapshot.pir.status == SensorHealth.OK &&
                    snapshot.pir.automationEnabled &&
                    snapshot.pir.motionDetected == true

            AutomationTriggerType.NO_MOTION_DURATION -> {
                if (snapshot.pir.status != SensorHealth.OK || !snapshot.pir.automationEnabled) return false
                if (snapshot.pir.motionDetected != false) return false
                val lastMotion = snapshot.pir.lastMotionMillis ?: return false
                val requiredMs = (rule.durationSeconds ?: 300).coerceAtLeast(1) * 1_000L
                (nowMillis - lastMotion) >= requiredMs
            }

            AutomationTriggerType.TEMPERATURE_ABOVE -> {
                if (snapshot.dht11.status != SensorHealth.OK) return false
                val temp = snapshot.dht11.temperatureC ?: return false
                val threshold = rule.thresholdValue ?: snapshot.dht11.highTempThresholdC
                temp > threshold
            }

            AutomationTriggerType.TEMPERATURE_BELOW_SAFE -> {
                if (snapshot.dht11.status != SensorHealth.OK) return false
                val temp = snapshot.dht11.temperatureC ?: return false
                val threshold = rule.thresholdValue ?: snapshot.dht11.highTempThresholdC
                val hysteresis = (rule.hysteresisC ?: snapshot.dht11.tempHysteresisC).coerceAtLeast(0.5)
                snapshot.buzzer.tempAlertActive && temp <= (threshold - hysteresis)
            }

            AutomationTriggerType.HUMIDITY_ABOVE -> {
                if (snapshot.dht11.status != SensorHealth.OK) return false
                val hum = snapshot.dht11.humidityPct ?: return false
                val threshold = rule.thresholdValue ?: snapshot.dht11.highHumidityThresholdPct
                hum > threshold
            }
        }
    }

    private fun resolveRelayDecision(
        device: String,
        candidates: List<AutomationRule>,
        currentIsOn: Boolean?,
        overrideUntilMillis: Long?,
        lastChangedMillis: Long?,
        policy: ManualOverridePolicy,
        nowMillis: Long,
        isOnAction: (AutomationActionType) -> Boolean
    ): DeviceDecision? {
        if (candidates.isEmpty()) return null

        val topPriority = candidates.maxOf { it.priority }
        val topRules = candidates.filter { it.priority == topPriority }
        val distinctTargets = topRules.map { isOnAction(it.actionType) }.toSet()

        // Tie between competing ON and OFF rules: preserve current state instead of fighting.
        if (distinctTargets.size > 1) {
            return DeviceDecision(
                device = device,
                targetOn = currentIsOn ?: false,
                rule = topRules.first(),
                blockedReason = "Tie conflict at priority $topPriority; keeping current state."
            )
        }

        val winner = topRules.first()
        val desiredOn = isOnAction(winner.actionType)
        if (currentIsOn == desiredOn) return null

        if (overrideUntilMillis != null && nowMillis < overrideUntilMillis) {
            val remainingMin = ((overrideUntilMillis - nowMillis) / 60_000L) + 1
            return DeviceDecision(
                device = device,
                targetOn = desiredOn,
                rule = winner,
                blockedReason = "Manual override active (~${remainingMin}m left)."
            )
        }

        if (lastChangedMillis != null && (nowMillis - lastChangedMillis) < policy.minSwitchIntervalMillis) {
            return DeviceDecision(
                device = device,
                targetOn = desiredOn,
                rule = winner,
                blockedReason = "Anti-flap cooldown (${policy.minSwitchIntervalSeconds}s) active."
            )
        }

        return DeviceDecision(device = device, targetOn = desiredOn, rule = winner)
    }
}
