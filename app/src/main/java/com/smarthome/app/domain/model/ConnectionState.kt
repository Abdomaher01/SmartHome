package com.smarthome.app.domain.model

/**
 * How the Android device connects to the ESP32 controller over local Wi-Fi.
 */
enum class ConnectionMode(val label: String, val description: String) {
    SAME_ROUTER(
        label = "Same Router",
        description = "Phone and ESP32 share your home Wi-Fi network"
    ),
    ESP32_AP(
        label = "ESP32 Hotspot",
        description = "Connect directly to the ESP32 access point (no internet required)"
    )
}

/**
 * Real-time connection lifecycle state shown in the dashboard and connection wizard.
 */
sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data class Connecting(val host: String, val mode: ConnectionMode) : ConnectionState()
    data class Connected(
        val host: String,
        val mode: ConnectionMode,
        val deviceName: String,
        val firmwareVersion: String,
        val ssid: String?,
        val rssi: Int?,
        val uptimeSeconds: Long?,
        val freeHeapBytes: Long?,
        val timeSynced: Boolean,
        val connectedAtMillis: Long
    ) : ConnectionState()

    data class Reconnecting(
        val host: String,
        val attempt: Int,
        val lastError: String?
    ) : ConnectionState()

    data class Error(
        val host: String,
        val message: String,
        val code: String? = null
    ) : ConnectionState()

    val isConnected: Boolean get() = this is Connected
    val statusLabel: String
        get() = when (this) {
            is Connected -> "Connected"
            is Connecting -> "Connecting"
            is Reconnecting -> "Reconnecting"
            is Disconnected -> "Disconnected"
            is Error -> "Error"
        }
}

/**
 * Clearly distinguishes real ESP32 telemetry from simulated Mock Mode telemetry.
 */
enum class DataSource(val label: String) {
    REAL("ESP32 Live"),
    MOCK("Simulated Mock")
}

/**
 * Discovered local ESP32 candidate from mDNS (`_http._tcp` / `smartroom.local`).
 */
data class DiscoveredDevice(
    val serviceName: String,
    val host: String,
    val port: Int
)
