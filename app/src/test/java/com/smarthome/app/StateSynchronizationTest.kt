package com.smarthome.app

import com.smarthome.app.data.api.*
import com.smarthome.app.data.repository.StateSyncReducer
import com.smarthome.app.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class StateSynchronizationTest {

    @Test
    fun `light and fan wall switch events update independently`() {
        val initial = SmartRoomSnapshot(
            dataSource = DataSource.REAL,
            light = RelayState(isOn = false, source = RelaySource.APP, isPending = true),
            fan = FanState(isOn = false, source = RelaySource.APP, isPending = false)
        )
        val afterLight = StateSyncReducer.applyWsEvent(
            initial,
            WsEventDto(type = "device_state", device = "light", state = true, source = "wall_switch", timestamp = 1735275610L)
        )
        assertEquals(true, afterLight.light.isOn)
        assertEquals(RelaySource.WALL_SWITCH, afterLight.light.source)
        assertFalse(afterLight.light.isPending)
        assertEquals(false, afterLight.fan.isOn) // Fan unchanged!

        val afterFan = StateSyncReducer.applyWsEvent(
            afterLight,
            WsEventDto(type = "device_state", device = "fan", state = true, source = "wall_switch", timestamp = 1735275615L)
        )
        assertEquals(true, afterFan.fan.isOn)
        assertEquals(RelaySource.WALL_SWITCH, afterFan.fan.source)
        assertEquals(true, afterFan.light.isOn) // Light still ON!
    }

    @Test
    fun `disconnected or unknown device never resolves as ON`() {
        assertEquals(DeviceDisplayState.DISCONNECTED, DeviceDisplayState.resolve(isConnected = false, isPending = false, isOn = true))
        assertEquals(DeviceDisplayState.UNKNOWN, DeviceDisplayState.resolve(isConnected = true, isPending = false, isOn = null))
        assertEquals(DeviceDisplayState.ON, DeviceDisplayState.resolve(isConnected = true, isPending = false, isOn = true))
        assertEquals(DeviceDisplayState.OFF, DeviceDisplayState.resolve(isConnected = true, isPending = false, isOn = false))
    }

    @Test
    fun `faulty DHT11 sensor stays null and never fabricates data`() {
        val initial = SmartRoomSnapshot(
            dataSource = DataSource.REAL,
            dht11 = Dht11State(status = SensorHealth.OK, temperatureC = 25.0, humidityPct = 50.0)
        )
        val dto = SensorsResponseDto(
            ok = true,
            temperature = 25.0,
            humidity = 50.0,
            motion = false,
            dhtStatus = "error",
            pirStatus = "ok",
            timestamp = 1735275620L
        )
        val updated = StateSyncReducer.applySensors(initial, dto)
        assertEquals(SensorHealth.ERROR, updated.dht11.status)
        assertNull(updated.dht11.temperatureC)
        assertNull(updated.dht11.humidityPct)
    }

    @Test
    fun `status response maps unreported capabilities to UNKNOWN`() {
        val initial = SmartRoomSnapshot(dataSource = DataSource.MOCK)
        val status = StatusResponseDto(
            deviceName = "LivingRoom-ESP32",
            firmwareVersion = "1.1.0",
            rssi = -54,
            capabilities = CapabilitiesDto(oledBrightness = true, buzzerVolume = false)
        )
        val updated = StateSyncReducer.applyStatus(initial, status, "192.168.1.55", ConnectionMode.SAME_ROUTER)
        assertEquals(DataSource.REAL, updated.dataSource)
        assertFalse(updated.capabilities.isSimulated)
        assertEquals(CapabilityStatus.SUPPORTED, updated.capabilities.oledBrightness)
        assertEquals(CapabilityStatus.NOT_SUPPORTED, updated.capabilities.buzzerVolume)
        assertEquals(CapabilityStatus.UNKNOWN, updated.capabilities.fanMotorRatedRelay)
        assertEquals(CapabilityStatus.UNKNOWN, updated.capabilities.rtcTime)
    }
}
