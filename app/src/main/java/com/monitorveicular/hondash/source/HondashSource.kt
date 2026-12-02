package com.monitorveicular.hondash.source

import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * Conecta ao backend WebSocket do HonDash (ws://<ip-do-raspberry>:5678).
 * Reconecta sozinho com espera progressiva se a conexão cair.
 */
class HondashSource(private val host: String, private val port: Int = 5678) : TelemetrySource {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state
    override var logger: ((String) -> Unit)? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .pingInterval(5, TimeUnit.SECONDS)
        .build()

    private var socket: WebSocket? = null
    private var job: Job? = null
    @Volatile private var closedByUser = false
    @Volatile private var lastMessageAt = 0L

    val url get() = "ws://$host:$port"

    override fun start(scope: CoroutineScope, onSample: (TelemetrySample) -> Unit) {
        closedByUser = false
        job = scope.launch {
            var backoff = 1000L
            while (isActive && !closedByUser) {
                val current = _state.value
                if (current !is ConnectionState.Connected && current !is ConnectionState.Connecting) {
                    _state.value = ConnectionState.Connecting("Conectando a $url…")
                    socket = client.newWebSocket(Request.Builder().url(url).build(), listener(onSample))
                }
                delay(backoff)
                val st = _state.value
                if (st is ConnectionState.Connected) {
                    backoff = 1000L
                    // Sem dados por 5 s: força reconexão.
                    if (System.currentTimeMillis() - lastMessageAt > 5000) {
                        socket?.cancel()
                        _state.value = ConnectionState.Error("Sem dados do HonDash, reconectando…")
                    }
                } else if (st is ConnectionState.Error) {
                    backoff = (backoff * 2).coerceAtMost(8000L)
                }
            }
        }
    }

    private fun listener(onSample: (TelemetrySample) -> Unit) = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            lastMessageAt = System.currentTimeMillis()
            _state.value = ConnectionState.Connected("HonDash $url")
        }
        override fun onMessage(webSocket: WebSocket, text: String) {
            lastMessageAt = System.currentTimeMillis()
            HondashParser.parse(text)?.let(onSample)
        }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (!closedByUser) _state.value = ConnectionState.Error("Falha: ${t.message ?: "sem resposta"}")
        }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (!closedByUser) _state.value = ConnectionState.Error("Conexão encerrada")
        }
    }

    fun toggleHondashDatalog() { socket?.send(HondashParser.TOGGLE_DATALOG) }

    override fun stop() {
        closedByUser = true
        job?.cancel()
        socket?.close(1000, "bye")
        socket = null
        _state.value = ConnectionState.Disconnected
    }
}
