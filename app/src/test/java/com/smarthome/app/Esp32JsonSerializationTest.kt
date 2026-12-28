package com.smarthome.app

import com.smarthome.app.data.api.*
import org.junit.Assert.*
import org.junit.Test

class Esp32JsonSerializationTest {

    @Test
    fun `encode light and fan commands match API contract`() {
        val lightJson = Esp32Json.encode(RelayCommandRequest(device = "light", state = true, autoOffSeconds = 300, commandId = "cmd-1"))
        assertTrue(lightJson.contains("\"device\":\"light\""))
        assertTrue(lightJson.contains("\"state\":true"))
        assertTrue(lightJson.contains("\"autoOffSeconds\":300"))

        val fanJson = Esp32Json.encode(RelayCommandRequest(device = "fan", state = false, commandId = "cmd-2"))
        assertTrue(fanJson.contains("\"device\":\"fan\""))
        assertTrue(fanJson.contains("\"state\":false"))
    }

    @Test
    fun `decode status with omitted capabilities leaves them null instead of assumed true`() {
        val raw = """
            {
              "ok": true,
              "deviceName": "SmartRoom-ESP32",
              "firmwareVersion": "1.1.0",
              "capabilities": {
                "oledBrightness": true,
                "buzzerVolume": false
              }
            }
        """.trimIndent()
        val status = Esp32Json.decodeOrNull<StatusResponseDto>(raw)
        assertNotNull(status)
        assertEquals(true, status!!.capabilities.oledBrightness)
        assertEquals(false, status.capabilities.buzzerVolume)
        assertNull(status.capabilities.fanMotorRatedRelay)
        assertNull(status.capabilities.rtcTime)
    }

    @Test
    fun `decode device_state websocket event for ceiling fan wall switch`() {
        val raw = """
            {
              "type": "device_state",
              "device": "fan",
              "state": true,
              "source": "wall_switch",
              "timestamp": 1735275610
            }
        """.trimIndent()
        val event = Esp32Json.decodeOrNull<WsEventDto>(raw)
        assertNotNull(event)
        assertEquals("device_state", event!!.type)
        assertEquals("fan", event.device)
        assertEquals(true, event.state)
        assertEquals("wall_switch", event.source)
    }

    @Test
    fun `decode error response preserves code and message`() {
        val raw = """
            {
              "ok": false,
              "error": {
                "code": "UNSUPPORTED_FEATURE",
                "message": "Buzzer volume PWM is not supported",
                "field": "volume"
              }
            }
        """.trimIndent()
        val err = Esp32Json.decodeOrNull<ApiErrorResponse>(raw)
        assertNotNull(err)
        assertFalse(err!!.ok)
        assertEquals("UNSUPPORTED_FEATURE", err.error?.code)
        assertEquals("volume", err.error?.field)
    }
}
