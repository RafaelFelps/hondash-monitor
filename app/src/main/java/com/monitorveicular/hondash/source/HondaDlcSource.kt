package com.monitorveicular.hondash.source

import android.bluetooth.BluetoothAdapter
import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.source.HondaDlcProtocol.EcuKind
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
import java.io.IOException

/**
 * Scanner Hondash (Bluetooth "OBD") ligado no DLC de 3/5 pinos das ECUs Honda 92-01.
 * Fala o protocolo Honda PGM-FI direto pela ponte Bluetooth <-> linha K.
 */
class HondaDlcSource(
    private val adapter: BluetoothAdapter?,
    private val address: String,
    private val forcedKind: EcuKind = EcuKind.UNKNOWN,
    /** Intervalo mínimo entre leituras completas (0 = o mais rápido possível). */
    private val intervalMs: Long = 0,
) : TelemetrySource {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state
    override var logger: ((String) -> Unit)? = null
    override val supportsDtc = true

    private var link: BluetoothLink? = null
    private var job: Job? = null
    private val io = Mutex()
    private var kind = forcedKind
    private val buf = IntArray(256)
    private val guard = RowGuard()

    private fun log(s: String) = logger?.invoke(s)

    override fun start(scope: CoroutineScope, onSample: (TelemetrySample) -> Unit) {
        job = scope.launch(Dispatchers.IO) {
            var backoff = 3000L
            while (isActive) {
                try {
                    _state.value = ConnectionState.Connecting("Conectando ao scanner Hondash…")
                    val l = BluetoothLink.open(adapter, address, ::log)
                    link = l
                    backoff = 3000L
                    _state.value = ConnectionState.Connecting("Scanner ${l.name} conectado, chamando a ECU…")
                    delay(300)
                    drain()
                    guard.reset()
                    var fails = 0
                    var initSent = false
                    var everOk = false
                    while (isActive) {
                        val cycleStart = System.currentTimeMillis()
                        val rows = HashMap<Int, IntArray>()
                        var answered = false
                        for (addr in HondaDlcProtocol.dataRows) {
                            var r = readRow(addr)
                            if (r != null) answered = true
                            if (r != null && !guard.accept(addr, r)) {
                                // Resposta atrasada de outro pedido: espera o resto chegar, limpa e pede de novo.
                                log("Resposta fora de ordem no endereço %02X descartada".format(addr))
                                delay(150)
                                r = readRow(addr)?.takeIf { guard.accept(addr, it) }
                            }
                            r?.let { rows[addr] = it }
                        }
                        if (rows.isEmpty() && answered) continue
                        if (rows.isEmpty()) {
                            fails++
                            if (fails == 3 && !initSent) {
                                log("Sem resposta. Enviando inicialização OBD2A/2B…")
                                io.withLock { l.output.write(HondaDlcProtocol.obd2Init); l.output.flush() }
                                delay(300); drain(); initSent = true
                            }
                            if (fails >= 5) {
                                _state.value = ConnectionState.Error(
                                    if (everOk) "ECU parou de responder" else
                                        "Scanner conectado, mas a ECU não responde. Ligue a ignição (painel aceso) e confira o conector de 3 pinos.")
                            }
                            // Ignição desligada: consulta devagar para poupar bateria.
                            delay(if (fails > 20) 5000 else 400)
                            continue
                        }
                        if (fails > 0 || !everOk) log("ECU respondendo")
                        fails = 0; everOk = true
                        rows[0x00]?.let { r -> kind = HondaDlcProtocol.detectKind(r[0] * 256 + r[1], kind) }
                        val d = HondaDlcProtocol.decode(rows, kind)
                        val kindLabel = when (kind) { EcuKind.OBD1 -> "OBD1"; EcuKind.OBD2 -> "OBD2A/2B"; else -> "detectando tipo" }
                        val st = _state.value
                        val detail = "Hondash ${l.name} • ECU $kindLabel"
                        if (st !is ConnectionState.Connected || st.detail != detail) _state.value = ConnectionState.Connected(detail)
                        onSample(TelemetrySample(System.currentTimeMillis(), d.values, d.flags, rows))
                        val wait = intervalMs - (System.currentTimeMillis() - cycleStart)
                        if (wait > 0) delay(wait)
                    }
                } catch (e: SecurityException) {
                    _state.value = ConnectionState.Error("Permita o acesso a \"Dispositivos próximos\" para usar o Bluetooth")
                    log("Sem permissão Bluetooth: ${e.message}")
                    closeLink(); delay(4000)
                } catch (e: Exception) {
                    if (!isActive) break
                    _state.value = ConnectionState.Error(e.message ?: "Erro de comunicação")
                    log("Erro: ${e.message}")
                    closeLink(); delay(backoff)
                    backoff = (backoff * 2).coerceAtMost(30_000L) // fora de alcance: tenta a cada 30 s no máximo
                }
            }
        }
    }

    private fun drain() {
        val inp = link?.input ?: return
        var n = 0
        while (inp.available() > 0 && n < 4096) { inp.read(); n++ }
        if (n > 0) log("Descartados $n bytes")
    }

    /** Envia o pedido e espera a resposta (até 300 ms). Loga os bytes brutos quando falha. */
    private suspend fun readRow(addr: Int, len: Int = HondaDlcProtocol.ROW_LEN): IntArray? = io.withLock {
        withContext(Dispatchers.IO) {
            val l = link ?: throw IOException("desconectado")
            drain()
            val req = HondaDlcProtocol.readRequest(addr, len)
            l.output.write(req); l.output.flush()
            var size = 0
            val deadline = System.currentTimeMillis() + 300
            while (System.currentTimeMillis() < deadline && size < buf.size) {
                val avail = l.input.available()
                if (avail > 0) {
                    repeat(avail.coerceAtMost(buf.size - size)) { buf[size++] = l.input.read() and 0xFF }
                    HondaDlcProtocol.extractResponse(buf, size, len)?.let { return@withContext it }
                } else Thread.sleep(3)
            }
            log("Pedido ${HondaDlcProtocol.hex(req)} -> " + if (size == 0) "sem resposta" else "${size}B: ${HondaDlcProtocol.hex(buf, size.coerceAtMost(40))}")
            null
        }
    }

    override suspend fun readDtcs(): List<Dtc> {
        val rows = HashMap<Int, IntArray>()
        for (a in HondaDlcProtocol.dtcRows) readRow(a)?.let { rows[a] = it }
        if (rows.isEmpty()) throw IOException("A ECU não respondeu à leitura de códigos")
        return HondaDlcProtocol.decodeDtcs(rows)
    }

    /** Reset da ECU Honda: apaga códigos e também zera os aprendizados de marcha lenta/correção. */
    override suspend fun clearDtcs(): Boolean = io.withLock {
        withContext(Dispatchers.IO) {
            val l = link ?: return@withContext false
            l.output.write(HondaDlcProtocol.resetRequest()); l.output.flush()
            Thread.sleep(500); drain()
            log("Reset da ECU enviado")
            true
        }
    }

    private fun closeLink() { link?.close(); link = null }

    override fun stop() {
        job?.cancel(); closeLink()
        _state.value = ConnectionState.Disconnected
    }
}
