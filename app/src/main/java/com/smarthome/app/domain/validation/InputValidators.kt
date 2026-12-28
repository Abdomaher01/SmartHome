package com.smarthome.app.domain.validation

object InputValidators {
    private val ipv4Regex = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)$"
    )
    private val hostnameRegex = Regex(
        "^(?=.{1,253}$)(?!-)[A-Za-z0-9-]{1,63}(?<!-)(\\.(?!-)[A-Za-z0-9-]{1,63}(?<!-))*$"
    )

    fun normalizeHost(raw: String): String =
        raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("ws://")
            .removePrefix("wss://")
            .substringBefore("/")
            .substringBefore(":")
            .trim()

    fun validateHost(raw: String): String? {
        val host = normalizeHost(raw)
        if (host.isEmpty()) return "Enter an ESP32 IP address or hostname (e.g. 192.168.1.50 or smartroom.local)."
        if (host.any { it.isWhitespace() }) return "Host cannot contain spaces."
        if (!ipv4Regex.matches(host) && !hostnameRegex.matches(host)) {
            return "Enter a valid IPv4 address or hostname."
        }
        return null
    }

    fun validatePort(port: Int): String? =
        if (port in 1..65535) null else "Port must be between 1 and 65535."

    fun validateTempThresholdC(value: Double): String? =
        if (value in 0.0..60.0) null else "DHT11 temperature threshold should be between 0°C and 60°C."

    fun validateHumidityThresholdPct(value: Double): String? =
        if (value in 10.0..95.0) null else "DHT11 humidity threshold should be between 10% and 95%."

    fun validateCooldownSeconds(seconds: Int): String? =
        if (seconds in 1..600) null else "Cooldown must be between 1 and 600 seconds."
}
