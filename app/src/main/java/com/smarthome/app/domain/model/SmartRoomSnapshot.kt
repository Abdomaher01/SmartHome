package com.smarthome.app.domain.model

data class SmartRoomSnapshot(
    val dataSource: DataSource = DataSource.MOCK,
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val capabilities: HardwareCapabilities = HardwareCapabilities(),
    /** Room Light relay state (authoritative from ESP32). */
    val light: RelayState = RelayState(),
    /** Toshiba Ceiling Fan ON/OFF state (independent from light; 5-speed rotary regulator handles speed). */
    val fan: FanState = FanState(),
    val pir: PirState = PirState(),
    val oled: OledState = OledState(),
    val dht11: Dht11State = Dht11State(),
    val buzzer: BuzzerState = BuzzerState(),
    val sensorHistory: List<SensorHistoryPoint> = emptyList(),
    val motionHistory: List<MotionEvent> = emptyList(),
    val alerts: List<AlertEntry> = emptyList(),
    val automationRules: List<AutomationRule> = emptyList(),
    val lastUpdatedMillis: Long? = null,
    val isRefreshing: Boolean = false,
    val lastActionError: String? = null,
    val lastActionMessage: String? = null
) {
    val minTempC: Double?
        get() = (sensorHistory.mapNotNull { it.temperatureC } + listOfNotNull(dht11.temperatureC)).minOrNull()
    val maxTempC: Double?
        get() = (sensorHistory.mapNotNull { it.temperatureC } + listOfNotNull(dht11.temperatureC)).maxOrNull()
    val minHumidityPct: Double?
        get() = (sensorHistory.mapNotNull { it.humidityPct } + listOfNotNull(dht11.humidityPct)).minOrNull()
    val maxHumidityPct: Double?
        get() = (sensorHistory.mapNotNull { it.humidityPct } + listOfNotNull(dht11.humidityPct)).maxOrNull()

    fun isSensorStale(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val ts = dht11.lastUpdatedMillis ?: return true
        return (nowMillis - ts) > Dht11State.STALE_AFTER_MILLIS
    }

    fun isLightOverrideActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        (light.manualOverrideUntilMillis ?: 0L) > nowMillis

    fun isFanOverrideActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        (fan.manualOverrideUntilMillis ?: 0L) > nowMillis
}
