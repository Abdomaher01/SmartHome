package com.smarthome.app.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class Esp32ApiException(
    override val message: String,
    val code: String? = null,
    val httpStatus: Int? = null
) : IOException(message)

class Esp32RestClient(
    val okHttpClient: OkHttpClient = defaultClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(host: String, port: Int): String = "http://$host:$port"

    suspend fun getStatus(host: String, port: Int): Result<StatusResponseDto> =
        get("${baseUrl(host, port)}/api/status")

    suspend fun getSensors(host: String, port: Int): Result<SensorsResponseDto> =
        get("${baseUrl(host, port)}/api/sensors")

    suspend fun getDevices(host: String, port: Int): Result<DevicesResponseDto> =
        get("${baseUrl(host, port)}/api/devices")

    /** Room Light ON/OFF control (`POST /api/relay`). */
    suspend fun postRelay(host: String, port: Int, body: RelayCommandRequest): Result<RelayCommandResponse> =
        post("${baseUrl(host, port)}/api/relay", body)

    /** Independent Ceiling Fan ON/OFF control (`POST /api/fan`). */
    suspend fun postFan(host: String, port: Int, body: RelayCommandRequest): Result<RelayCommandResponse> =
        post("${baseUrl(host, port)}/api/fan", body)

    suspend fun postOled(host: String, port: Int, body: OledCommandRequest): Result<OledCommandResponse> =
        post("${baseUrl(host, port)}/api/oled", body)

    suspend fun postBuzzer(host: String, port: Int, body: BuzzerCommandRequest): Result<BuzzerCommandResponse> =
        post("${baseUrl(host, port)}/api/buzzer", body)

    suspend fun postSettings(host: String, port: Int, body: SettingsCommandRequest): Result<SettingsCommandResponse> =
        post("${baseUrl(host, port)}/api/settings", body)

    suspend fun postAutomation(host: String, port: Int, body: AutomationCommandRequest): Result<AutomationCommandResponse> =
        post("${baseUrl(host, port)}/api/automation", body)

    private suspend inline fun <reified T> get(url: String): Result<T> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(url).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw parseError(raw, response.code)
                }
                Esp32Json.decodeOrNull<T>(raw)
                    ?: throw Esp32ApiException("Invalid JSON response from ESP32", "PARSE_ERROR", response.code)
            }
        }
    }

    private suspend inline fun <reified Req, reified Res> post(url: String, payload: Req): Result<Res> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonBody = Esp32Json.encode(payload)
                val request = Request.Builder()
                    .url(url)
                    .post(jsonBody.toRequestBody(jsonMediaType))
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw parseError(raw, response.code)
                    }
                    Esp32Json.decodeOrNull<Res>(raw)
                        ?: throw Esp32ApiException("Invalid JSON response from ESP32", "PARSE_ERROR", response.code)
                }
            }
        }

    private fun parseError(raw: String, httpCode: Int): Esp32ApiException {
        val parsed = Esp32Json.decodeOrNull<ApiErrorResponse>(raw)
        val detail = parsed?.error
        return Esp32ApiException(
            message = detail?.message ?: "ESP32 returned HTTP $httpCode",
            code = detail?.code ?: "HTTP_$httpCode",
            httpStatus = httpCode
        )
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
