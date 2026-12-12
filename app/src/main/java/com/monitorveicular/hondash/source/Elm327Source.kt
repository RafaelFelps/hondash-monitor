package com.monitorveicular.hondash.source

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** Leitor OBD-II ELM327 via Bluetooth clássico (SPP). Requer o adaptador pareado nas configurações do Android. */
class Elm327Source(private val adapter: BluetoothAdapter?, private val deviceAddress: String, private val intervalMs: Long = 0) : TelemetrySource {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state
    override var logger: ((String) -> Unit)? = null
    override val supportsDtc = true

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private var job: Job? = null
    private val io = Mutex()

    @SuppressLint("MissingPermission")
    override fun start(scope: CoroutineScope, onSample: (TelemetrySample) -> Unit) {
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    connect()
                    var cycle = 0
                    val last = HashMap<Channel, Float>()
                    while (isActive) {
                        val cycleStart = System.currentTimeMillis()
                        val pids = if (cycle % 5 == 0) Elm327Protocol.pids else Elm327Protocol.fastPids
                        for (pid in pids) {
                            Elm327Protocol.decodePid(pid, command(pid.command))?.let { last[pid.channel] = it }
                        }
                        onSample(TelemetrySample(System.currentTimeMillis(), HashMap(last)))
                        cycle++
                        val wait = intervalMs - (System.currentTimeMillis() - cycleStart)
                        if (wait > 0) delay(wait)
                    }
                } catch (e: Exception) {
                    if (!isActive) break
                    _state.value = ConnectionState.Error("ELM327: ${e.message ?: "erro de comunicação"}")
                    closeSocket()
                    delay(3000)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connect() {
        _state.value = ConnectionState.Connecting("Conectando ao ELM327…")
        val link = BluetoothLink.open(adapter, deviceAddress) { logger?.invoke(it) }
        val device = link.device
        socket = link.socket; input = link.input; output = link.output
        for (cmd in Elm327Protocol.initCommands) { command(cmd, if (cmd == "ATZ") 2500 else 1500) }
        // Primeira requisição força a detecção do protocolo OBD.
        command("0100", 8000)
        _state.value = ConnectionState.Connected("ELM327 ${device.name ?: deviceAddress}")
    }

    private suspend fun command(cmd: String, timeoutMs: Long = 1500): String = io.withLock {
        withContext(Dispatchers.IO) {
            val out = output ?: error("desconectado")
            val inp = input ?: error("desconectado")
            out.write("$cmd\r".toByteArray()); out.flush()
            val sb = StringBuilder()
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                if (inp.available() > 0) {
                    val ch = inp.read().toChar()
                    if (ch == '>') break
                    sb.append(ch)
                } else Thread.sleep(5)
            }
            sb.toString()
        }
    }

    override suspend fun readDtcs(): List<Dtc> =
        Elm327Protocol.decodeDtcs(command("03", 5000)) + Elm327Protocol.decodeDtcs(command("07", 5000), pending = true)

    override suspend fun clearDtcs(): Boolean = Elm327Protocol.clearedOk(command("04", 5000))

    private fun closeSocket() {
        runCatching { socket?.close() }
        socket = null; input = null; output = null
    }

    override fun stop() {
        job?.cancel(); closeSocket()
        _state.value = ConnectionState.Disconnected
    }

    companion object { val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB") }
}
