package com.smarthome.app.domain.model

/**
 * Three-state hardware capability indicator so the app never assumes a feature
 * is supported simply because a UI control exists.
 */
enum class CapabilityStatus(val label: String) {
    SUPPORTED("Supported"),
    NOT_SUPPORTED("Not Supported"),
    UNKNOWN("Unknown / Not Reported");

    val isSupported: Boolean get() = this == SUPPORTED

    companion object {
        fun fromNullableBoolean(value: Boolean?): CapabilityStatus = when (value) {
            true -> SUPPORTED
            false -> NOT_SUPPORTED
            null -> UNKNOWN
        }
    }
}

/**
 * Capabilities reported by the ESP32 firmware in `GET /api/status`.
 * Unreported fields remain [CapabilityStatus.UNKNOWN].
 */
data class HardwareCapabilities(
    val oledBrightness: CapabilityStatus = CapabilityStatus.UNKNOWN,
    val oledCustomText: CapabilityStatus = CapabilityStatus.UNKNOWN,
    val buzzerVolume: CapabilityStatus = CapabilityStatus.UNKNOWN,
    val rtcTime: CapabilityStatus = CapabilityStatus.UNKNOWN,
    val relayAutoOffTimer: CapabilityStatus = CapabilityStatus.UNKNOWN,
    val localAutomation: CapabilityStatus = CapabilityStatus.UNKNOWN,
    val dht11Calibration: CapabilityStatus = CapabilityStatus.UNKNOWN,
    /** Confirms that the ESP32 fan output drives a motor-rated relay or contactor (NOT a light relay). */
    val fanMotorRatedRelay: CapabilityStatus = CapabilityStatus.UNKNOWN,
    val maxAutomationRules: Int? = null,
    val isSimulated: Boolean = false
)
