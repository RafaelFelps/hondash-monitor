package com.monitorveicular.hondash.source

import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** Uma fonte de dados de telemetria (HonDash, ELM327 ou simulador). */
interface TelemetrySource {
    val state: StateFlow<ConnectionState>

    /** Inicia a coleta. Cada amostra recebida é entregue em [onSample]. */
    fun start(scope: CoroutineScope, onSample: (TelemetrySample) -> Unit)
    fun stop()

    /** Recebe linhas do log de comunicação (exibidas em Diagnóstico). */
    var logger: ((String) -> Unit)?

    val supportsDtc: Boolean get() = false
    suspend fun readDtcs(): List<Dtc> = emptyList()
    suspend fun clearDtcs(): Boolean = false
}
