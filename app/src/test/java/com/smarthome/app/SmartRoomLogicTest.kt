package com.smarthome.app

import com.smarthome.app.data.mock.MockSmartRoomSource
import com.smarthome.app.domain.model.*
import com.smarthome.app.domain.validation.InputValidators
import org.junit.Assert.*
import org.junit.Test

class SmartRoomLogicTest {

    @Test
    fun `mock initial snapshot keeps current DHT11 reading identical to latest chart point`() {
        val snap = MockSmartRoomSource().createInitialSnapshot()
        assertNotNull(snap.sensorHistory.lastOrNull())
        assertEquals(snap.dht11.temperatureC, snap.sensorHistory.last().temperatureC)
        assertEquals(snap.dht11.humidityPct, snap.sensorHistory.last().humidityPct)
        assertTrue(snap.capabilities.isSimulated)
    }

    @Test
    fun `temperature formatter rounds to DHT11 integer precision and converts units`() {
        assertEquals("25°C", TemperatureFormatter.formatInteger(25.4, TemperatureUnit.CELSIUS))
        assertEquals("77°F", TemperatureFormatter.formatInteger(25.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("--", TemperatureFormatter.formatInteger(null, TemperatureUnit.CELSIUS))
        assertEquals("48%", TemperatureFormatter.formatHumidity(48.3))
        assertEquals("--", TemperatureFormatter.formatHumidity(null))
    }

    @Test
    fun `host validator accepts IPv4 and mdns hostnames and strips schemes`() {
        assertEquals("192.168.1.50", InputValidators.normalizeHost("http://192.168.1.50:80/api"))
        assertNull(InputValidators.validateHost("192.168.1.50"))
        assertNull(InputValidators.validateHost("smartroom.local"))
        assertNotNull(InputValidators.validateHost(""))
        assertNotNull(InputValidators.validateHost("bad host name"))
    }

    @Test
    fun `port and threshold validators reject out-of-range values`() {
        assertNull(InputValidators.validatePort(80))
        assertNotNull(InputValidators.validatePort(0))
        assertNotNull(InputValidators.validatePort(70000))
        assertNull(InputValidators.validateTempThresholdC(32.0))
        assertNotNull(InputValidators.validateTempThresholdC(99.0))
        assertNull(InputValidators.validateHumidityThresholdPct(75.0))
        assertNotNull(InputValidators.validateHumidityThresholdPct(5.0))
        assertNull(InputValidators.validateCooldownSeconds(15))
        assertNotNull(InputValidators.validateCooldownSeconds(0))
    }

    @Test
    fun `automation rule summary formats trigger and action clearly`() {
        val rule = AutomationRule(
            id = "r1",
            name = "Auto Off",
            enabled = true,
            triggerType = AutomationTriggerType.NO_MOTION_DURATION,
            durationSeconds = 300,
            actionType = AutomationActionType.LIGHT_OFF,
            execution = ExecutionLocation.ESP32
        )
        assertEquals("If No motion for 5 min → Turn Light OFF", rule.summary(TemperatureUnit.CELSIUS))
    }
}
