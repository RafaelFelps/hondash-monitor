package com.monitorveicular.hondash.data

import com.monitorveicular.hondash.domain.DtcHistory
import com.monitorveicular.hondash.domain.DtcRecord
import com.monitorveicular.hondash.model.Dtc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Histórico de códigos de falha salvo em JSON (sobrevive a apagar os códigos da ECU). */
class DtcHistoryStore(private val file: File?) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _history = MutableStateFlow(load())
    val history: StateFlow<List<DtcRecord>> = _history

    private fun load(): List<DtcRecord> = file?.takeIf { it.exists() }
        ?.let { runCatching { json.decodeFromString<List<DtcRecord>>(it.readText()) }.getOrNull() }.orEmpty()

    /** Registra uma leitura e devolve os códigos que acabaram de aparecer. */
    @Synchronized
    fun record(read: List<Dtc>, now: Long = System.currentTimeMillis()): List<DtcRecord> {
        val m = DtcHistory.merge(_history.value, read, now)
        save(m.history)
        return m.appeared
    }

    @Synchronized
    fun markCleared(now: Long = System.currentTimeMillis()) = save(DtcHistory.cleared(_history.value, now))

    @Synchronized
    fun clearHistory() = save(emptyList())

    @Synchronized
    fun replace(list: List<DtcRecord>) = save(list)

    /** Relê o arquivo (depois de restaurar um backup). */
    fun reload() { _history.value = load() }

    val path: File? get() = file

    private fun save(list: List<DtcRecord>) {
        _history.value = list
        file?.let { f -> runCatching { f.parentFile?.mkdirs(); f.writeText(json.encodeToString(list)) } }
    }
}
