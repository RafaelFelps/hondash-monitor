package com.monitorveicular.hondash.data

import android.bluetooth.BluetoothManager
import android.content.Context
import com.monitorveicular.hondash.domain.ActiveAlert
import com.monitorveicular.hondash.domain.AlertEngine
import com.monitorveicular.hondash.domain.ChannelStats
import com.monitorveicular.hondash.domain.RingBuffer
import com.monitorveicular.hondash.domain.SessionCsv
import com.monitorveicular.hondash.domain.SessionSummary
import com.monitorveicular.hondash.domain.StatsAccumulator
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.SourceType
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.source.BluetoothLink
import com.monitorveicular.hondash.source.Elm327Source
import com.monitorveicular.hondash.source.HondaDlcSource
import com.monitorveicular.hondash.source.HondashSource
import com.monitorveicular.hondash.source.SimulatorSource
import com.monitorveicular.hondash.source.TelemetrySource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel as KChannel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordingState(val id: String, val startMs: Long, val samples: Int)

/**
 * Centro do app: mantém a fonte ativa, o último valor, o histórico para os gráficos,
 * estatísticas ao vivo, alertas e a gravação de sessões.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TelemetryRepository(
    private val context: Context,
    private val settingsStore: SettingsStore,
    val sessions: SessionStore,
    val dtcHistory: DtcHistoryStore = DtcHistoryStore(null),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inbox = KChannel<TelemetrySample>(256, BufferOverflow.DROP_OLDEST)

    private var source: TelemetrySource? = null
    private val _sourceFlow = MutableStateFlow<TelemetrySource?>(null)
    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connection: StateFlow<ConnectionState> = _connection

    private val _latest = MutableStateFlow<TelemetrySample?>(null)
    val latest: StateFlow<TelemetrySample?> = _latest
    private val _latestRaw = MutableStateFlow<TelemetrySample?>(null)
    /** Última amostra antes da calibração (para a tela de calibração). */
    val latestRaw: StateFlow<TelemetrySample?> = _latestRaw

    /** 5 minutos a 10 Hz. */
    private val history = RingBuffer<TelemetrySample>(3000)
    private val _historyTick = MutableStateFlow(0L)
    val historyTick: StateFlow<Long> = _historyTick
    fun historySnapshot(): List<TelemetrySample> = synchronized(history) { history.snapshot() }

    private val liveAcc = StatsAccumulator()
    private val _liveStats = MutableStateFlow<Map<Channel, ChannelStats>>(emptyMap())
    val liveStats: StateFlow<Map<Channel, ChannelStats>> = _liveStats

    private val alertEngine = AlertEngine(settingsStore.settings.value.alertRules)
    private val _alerts = MutableStateFlow<List<ActiveAlert>>(emptyList())
    val alerts: StateFlow<List<ActiveAlert>> = _alerts
    private val _alertEvents = MutableSharedFlow<ActiveAlert>(extraBufferCapacity = 8)
    val alertEvents: SharedFlow<ActiveAlert> = _alertEvents

    private val shiftEngine = com.monitorveicular.hondash.domain.ShiftLightEngine(settingsStore.settings.value.shiftLightRpm)
    private val _shiftEvents = MutableSharedFlow<Float>(extraBufferCapacity = 4)
    /** Emite a rotação no momento em que é hora de trocar de marcha (Shift-Light). */
    val shiftEvents: SharedFlow<Float> = _shiftEvents

    private val _recording = MutableStateFlow<RecordingState?>(null)
    val recording: StateFlow<RecordingState?> = _recording
    private var writer: BufferedWriter? = null
    private val recAcc = StatsAccumulator()
    private var recAlertsAtStart = 0
    private var recSourceLabel = ""

    private val throttle = com.monitorveicular.hondash.domain.SampleThrottle()
    private val rateMeter = com.monitorveicular.hondash.domain.RateMeter()
    private val _sampleRate = MutableStateFlow(0f)
    /** Amostras por segundo realmente recebidas. */
    val sampleRate: StateFlow<Float> = _sampleRate

    private val _dtcEvents = MutableSharedFlow<List<com.monitorveicular.hondash.domain.DtcRecord>>(extraBufferCapacity = 4)
    /** Códigos de falha que acabaram de aparecer (para notificar). */
    val dtcEvents: SharedFlow<List<com.monitorveicular.hondash.domain.DtcRecord>> = _dtcEvents
    private val _lastAutoDtcRead = MutableStateFlow<Long?>(null)
    val lastAutoDtcRead: StateFlow<Long?> = _lastAutoDtcRead
    private var dtcJob: kotlinx.coroutines.Job? = null
    private var prevMil = false

    private val _lastDtcs = MutableStateFlow<List<Dtc>?>(null)
    val lastDtcs: StateFlow<List<Dtc>?> = _lastDtcs
    internal fun setDtcsForPreview(list: List<Dtc>) { _lastDtcs.value = list }
    internal fun setRecordingForPreview(r: RecordingState?) { _recording.value = r }
    internal fun setConnectionForPreview(c: ConnectionState) { _connection.value = c }

    internal var previewSupportsDtc = false
    private val _commLog = MutableStateFlow<List<String>>(emptyList())
    /** Últimas linhas do log de comunicação com o scanner. */
    val commLog: StateFlow<List<String>> = _commLog
    private val logFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    fun log(line: String) {
        val entry = logFmt.format(Date()) + "  " + line
        android.util.Log.i("MonitorHondash", line)
        synchronized(_commLog) { _commLog.value = (_commLog.value + entry).takeLast(120) }
    }

    val supportsDtc: Boolean get() = previewSupportsDtc || source?.supportsDtc == true

    init {
        scope.launch {
            for (s in inbox) {
                throttle.intervalMs = settingsStore.settings.value.pollRate.intervalMs
                if (throttle.accept(s.timestampMs)) {
                    _latestRaw.value = s
                    process(com.monitorveicular.hondash.domain.Calibration.apply(s, settingsStore.settings.value.calibrations))
                }
            }
        }
        _sourceFlow.flatMapLatest { it?.state ?: flowOf(ConnectionState.Disconnected) }
            .onEach { st ->
                _connection.value = st
                if (st is ConnectionState.Connected) {
                    startDtcManager()
                    stopRecJob?.cancel(); stopRecJob = null
                    if (settingsStore.settings.value.autoRecord && _recording.value == null) startRecording()
                } else {
                    dtcJob?.cancel(); dtcJob = null
                }
                if (st !is ConnectionState.Connected && _recording.value != null && stopRecJob == null) {
                    // Ignição desligada ou fora de alcance: salva a sessão se não voltar em 20 s.
                    stopRecJob = scope.launch {
                        kotlinx.coroutines.delay(20_000)
                        if (_connection.value !is ConnectionState.Connected) { stopRecording(); log("Gravação salva (ECU parou de responder)") }
                        stopRecJob = null
                    }
                }
            }
            .launchIn(scope)
        settingsStore.settings.onEach { alertEngine.rules = it.alertRules }.launchIn(scope)
    }

    private var lastStatsPush = 0L
    private val recAlerts = com.monitorveicular.hondash.domain.AlertLog { alertEngine.rules }
    private var stopRecJob: kotlinx.coroutines.Job? = null

    /** Dispara um alerta de teste (som, vibração e notificação). */
    fun emitTestAlert() {
        _alertEvents.tryEmit(ActiveAlert("test", "Alerta de teste: temperatura do motor 105 °C", 105f, System.currentTimeMillis(), critical = true))
    }

    val isActive: Boolean get() = source != null

    /** Também usado pelos testes de captura de tela para injetar dados. */
    internal fun process(s: TelemetrySample) {
        _latest.value = s
        _sampleRate.value = rateMeter.add(s.timestampMs)
        val mil = s.has(com.monitorveicular.hondash.model.Flag.MIL)
        if (mil && !prevMil && settingsStore.settings.value.dtcAutoRead && supportsDtc) {
            scope.launch { log("Luz de injeção acendeu: lendo os códigos"); autoReadDtcs() }
        }
        prevMil = mil
        synchronized(history) { history.add(s) }
        _historyTick.value = s.timestampMs
        liveAcc.add(s)
        if (s.timestampMs - lastStatsPush > 500) { _liveStats.value = liveAcc.stats(); lastStatsPush = s.timestampMs }
        val (active, fresh) = alertEngine.evaluate(s)
        _alerts.value = active
        fresh.forEach { _alertEvents.tryEmit(it) }
        val st = settingsStore.settings.value
        if (st.shiftLightEnabled) {
            shiftEngine.shiftAt = st.shiftLightRpm
            if (shiftEngine.update(s[Channel.RPM])) _shiftEvents.tryEmit(s[Channel.RPM] ?: 0f)
        }
        writer?.let { w ->
            val rec = _recording.value ?: return@let
            runCatching { SessionCsv.write(w, s, rec.startMs) }
            recAcc.add(s)
            recAlerts.add(s.timestampMs, active)
            _recording.value = rec.copy(samples = rec.samples + 1)
        }
    }

    @android.annotation.SuppressLint("MissingPermission") // findHondash/d.name protegidos por runCatching; o app pede a permissão antes
    fun connect() {
        disconnect()
        val st = settingsStore.settings.value
        val btAdapter = { context.getSystemService(BluetoothManager::class.java)?.adapter }
        val src: TelemetrySource = when (st.source) {
            SourceType.HONDASH_BT -> {
                val adapter = btAdapter()
                var address = st.scannerAddress
                if (address.isBlank()) {
                    BluetoothLink.findHondash(adapter)?.let { d ->
                        address = d.address
                        settingsStore.update { it.copy(scannerAddress = d.address, scannerName = runCatching { d.name }.getOrNull() ?: "OBD") }
                        log("Scanner encontrado entre os pareados: ${d.address}")
                    }
                }
                HondaDlcSource(adapter, address, st.ecuKind, st.pollRate.intervalMs)
            }
            SourceType.SIMULATOR -> SimulatorSource(maxOf(100L, st.pollRate.intervalMs))
            SourceType.HONDASH -> HondashSource(st.hondashHost.trim(), st.hondashPort)
            SourceType.ELM327 -> {
                val bt = context.getSystemService(BluetoothManager::class.java)?.adapter
                Elm327Source(bt, st.elmAddress, st.pollRate.intervalMs)
            }
        }
        recSourceLabel = st.source.label
        throttle.reset(); rateMeter.reset(); _sampleRate.value = 0f; prevMil = false
        liveAcc.reset(); alertEngine.reset(); synchronized(history) { history.clear() }
        _lastDtcs.value = null
        _commLog.value = emptyList()
        log("Fonte: ${st.source.label}")
        src.logger = ::log
        source = src
        _sourceFlow.value = src
        src.start(scope) { inbox.trySend(it) }
    }

    fun disconnect() {
        dtcJob?.cancel(); dtcJob = null
        if (_recording.value != null) stopRecording()
        source?.stop()
        source = null
        _sourceFlow.value = null
        _latest.value = null; _latestRaw.value = null
        _alerts.value = emptyList()
    }

    fun resetLiveStats() { liveAcc.reset(); _liveStats.value = emptyMap() }

    fun startRecording() {
        if (_recording.value != null) return
        val now = System.currentTimeMillis()
        val id = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        writer = sessions.openWriter(id)
        recAcc.reset()
        recAlertsAtStart = alertEngine.triggeredCount
        recAlerts.reset()
        _recording.value = RecordingState(id, now, 0)
    }

    fun stopRecording(): SessionSummary? {
        val rec = _recording.value ?: return null
        _recording.value = null
        runCatching { writer?.flush(); writer?.close() }
        writer = null
        val name = "Sessão " + SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")).format(Date(rec.startMs))
        val summary = SessionSummary(
            id = rec.id, name = name, source = recSourceLabel, startMs = rec.startMs,
            durationMs = recAcc.durationMs, samples = rec.samples, distanceKm = recAcc.distanceKm,
            vtecMs = recAcc.vtecMs, best0to100Ms = recAcc.best0to100Ms,
            alerts = alertEngine.triggeredCount - recAlertsAtStart, stats = recAcc.stats(),
            dtcs = _lastDtcs.value?.map { it.code }.orEmpty(),
            alertEvents = recAlerts.events(),
        )
        if (rec.samples == 0) { sessions.delete(rec.id); return null }
        sessions.saveSummary(summary)
        return summary
    }

    suspend fun readDtcs(): Result<List<Dtc>> = withContext(Dispatchers.IO) {
        runCatching {
            val src = source ?: error("Conecte-se a uma fonte primeiro")
            if (!src.supportsDtc) error("Esta fonte não lê códigos de falha. Use o ELM327 ou o simulador.")
            src.readDtcs().also { list ->
                _lastDtcs.value = list
                val appeared = dtcHistory.record(list)
                if (appeared.isNotEmpty()) {
                    log("Código(s) novo(s): " + appeared.joinToString { it.code })
                    if (settingsStore.settings.value.dtcNotify) _dtcEvents.tryEmit(appeared)
                }
            }
        }
    }

    /** Gerenciador automático de DTC: lê logo após conectar e depois a cada N minutos. */
    private fun startDtcManager() {
        if (dtcJob != null || !settingsStore.settings.value.dtcAutoRead) return
        dtcJob = scope.launch {
            kotlinx.coroutines.delay(5000)
            while (true) {
                if (!settingsStore.settings.value.dtcAutoRead) break
                if (supportsDtc) autoReadDtcs()
                kotlinx.coroutines.delay(settingsStore.settings.value.dtcAutoIntervalMin.coerceAtLeast(1) * 60_000L)
            }
        }
    }

    private suspend fun autoReadDtcs() {
        readDtcs().onSuccess { _lastAutoDtcRead.value = System.currentTimeMillis() }
            .onFailure { log("Leitura automática de códigos falhou: ${it.message}") }
    }

    suspend fun clearDtcs(): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val src = source ?: error("Conecte-se a uma fonte primeiro")
            src.clearDtcs().also { if (it) { _lastDtcs.value = emptyList(); dtcHistory.markCleared() } }
        }
    }
}
