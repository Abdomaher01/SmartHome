package com.smarthome.app.data.api

import kotlinx.serialization.json.Json

object Esp32Json {
    val codec: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
    }

    inline fun <reified T> decodeOrNull(raw: String): T? =
        runCatching { codec.decodeFromString<T>(raw) }.getOrNull()

    inline fun <reified T> encode(value: T): String =
        codec.encodeToString(value)
}
