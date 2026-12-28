package com.smarthome.app.data.network

import com.smarthome.app.data.api.Esp32Json
import com.smarthome.app.data.api.WsEventDto
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.math.min

sealed class WsStatus {
    data object Closed : WsStatus()
    data object Connecting : WsStatus()
    data object Open : WsStatus()
    data class Reconnecting(val attempt: Int, val error: String?) : WsStatus()
    data class Failed(val error: String) : WsStatus()
}

class Esp32WebSocketClient(
    private val okHttpClient: OkHttpClient,
    private val scope: CoroutineScope
) {
    private val _events = MutableSharedFlow<WsEventDto>(extraBufferCapacity = 64)
    val events: SharedFlow<WsEventDto> = _events.asSharedFlow()

    private val _status = MutableStateFlow<WsStatus>(WsStatus.Closed)
    val status: StateFlow<WsStatus> = _status.asStateFlow()

    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var targetHost: String? = null
    private var targetPort: Int = 80
    private var autoReconnect: Boolean = true
    private var intentionalClose: Boolean = false
    private var reconnectAttempt: Int = 0

    fun connect(host: String, port: Int = 80, autoReconnect: Boolean = true) {
        disconnect()
        this.targetHost = host
        this.targetPort = port
        this.autoReconnect = autoReconnect
        this.intentionalClose = false
        this.reconnectAttempt = 0
        openSocket()
    }

    fun disconnect() {
        intentionalClose = true
        reconnectJob?.cancel()
        reconnectJob = null
        webSocket?.close(1000, "Client closed")
        webSocket = null
        _status.value = WsStatus.Closed
    }

    private fun openSocket() {
        val host = targetHost ?: return
        val url = "ws://$host:$targetPort/ws"
        _status.value = if (reconnectAttempt == 0) {
            WsStatus.Connecting
        } else {
            WsStatus.Reconnecting(reconnectAttempt, null)
        }

        val request = Request.Builder().url(url).build()
        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                _status.value = WsStatus.Open
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                Esp32Json.decodeOrNull<WsEventDto>(text)?.let { event ->
                    _events.tryEmit(event)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (intentionalClose) {
                    _status.value = WsStatus.Closed
                } else {
                    scheduleReconnect(reason.ifBlank { "WebSocket closed ($code)" })
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val msg = t.message ?: "WebSocket connection failed"
                if (intentionalClose) {
                    _status.value = WsStatus.Closed
                } else if (autoReconnect) {
                    scheduleReconnect(msg)
                } else {
                    _status.value = WsStatus.Failed(msg)
                }
            }
        })
    }

    private fun scheduleReconnect(lastError: String) {
        if (intentionalClose || !autoReconnect) {
            _status.value = WsStatus.Failed(lastError)
            return
        }
        reconnectAttempt++
        val delayMs = min(15_000L, 1_000L * (1L shl min(reconnectAttempt - 1, 4)))
        _status.value = WsStatus.Reconnecting(reconnectAttempt, lastError)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!intentionalClose) {
                openSocket()
            }
        }
    }
}
