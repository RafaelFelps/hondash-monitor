package com.monitorveicular.hondash.source

import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Fonte simulada a 10 Hz (mesma taxa do HonDash). */
class SimulatorSource(private val periodMs: Long = 100) : TelemetrySource {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state
    override var logger: ((String) -> Unit)? = null
    override val supportsDtc = true
    private val engine = SimulatorEngine()
    private var job: Job? = null

    override fun start(scope: CoroutineScope, onSample: (TelemetrySample) -> Unit) {
        _state.value = ConnectionState.Connected("Simulador (10 Hz)")
        job = scope.launch {
            while (isActive) {
                onSample(engine.step(periodMs, System.currentTimeMillis()))
                delay(periodMs)
            }
        }
    }

    override fun stop() { job?.cancel(); _state.value = ConnectionState.Disconnected }
    override suspend fun readDtcs(): List<Dtc> { delay(600); return engine.dtcs.toList() }
    override suspend fun clearDtcs(): Boolean { delay(600); engine.clearDtcs(); return true }
}
