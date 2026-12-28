package com.smarthome.app.domain.model

data class SensorHistoryPoint(
    val timestampMillis: Long,
    val temperatureC: Double?,
    val humidityPct: Double?
)

enum class ChartTimeRange(val label: String, val durationMillis: Long?) {
    FIVE_MIN("5m", 5 * 60_000L),
    FIFTEEN_MIN("15m", 15 * 60_000L),
    ONE_HOUR("1h", 60 * 60_000L),
    ALL("All", null);

    fun filter(history: List<SensorHistoryPoint>, nowMillis: Long = System.currentTimeMillis()): List<SensorHistoryPoint> {
        val window = durationMillis ?: return history
        return history.filter { nowMillis - it.timestampMillis <= window }
    }
}

data class MotionEvent(
    val id: String,
    val timestampMillis: Long,
    val detected: Boolean
)

enum class AlertSeverity(val label: String) {
    INFO("Info"),
    WARNING("Warning"),
    CRITICAL("Critical")
}

data class AlertEntry(
    val id: String,
    val timestampMillis: Long,
    val severity: AlertSeverity,
    val code: String,
    val message: String,
    val source: DataSource
)
