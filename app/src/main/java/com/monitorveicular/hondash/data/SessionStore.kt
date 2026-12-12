package com.monitorveicular.hondash.data

import com.monitorveicular.hondash.domain.SessionCsv
import com.monitorveicular.hondash.domain.SessionSummary
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedWriter
import java.io.File

/** Sessões gravadas: <id>.csv com os dados brutos e <id>.json com o resumo. */
class SessionStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; allowStructuredMapKeys = true }
    private val _sessions = MutableStateFlow<List<SessionSummary>>(emptyList())
    val sessions: StateFlow<List<SessionSummary>> = _sessions

    init { dir.mkdirs(); refresh() }

    val directory: File get() = dir

    fun refresh() {
        _sessions.value = dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { runCatching { json.decodeFromString<SessionSummary>(it.readText()) }.getOrNull() }
            .sortedByDescending { it.startMs }
    }

    fun csvFile(id: String) = File(dir, "$id.csv")

    fun openWriter(id: String): BufferedWriter = csvFile(id).bufferedWriter().also {
        it.write(SessionCsv.header()); it.write("\n")
    }

    fun saveSummary(summary: SessionSummary) {
        File(dir, "${summary.id}.json").writeText(json.encodeToString(summary))
        refresh()
    }

    fun rename(id: String, name: String) {
        _sessions.value.find { it.id == id }?.let { saveSummary(it.copy(name = name)) }
    }

    @Volatile private var cache: Pair<String, List<TelemetrySample>>? = null

    /** Último arquivo carregado, para reabrir a sessão na hora. */
    fun cached(id: String): List<TelemetrySample>? = cache?.takeIf { it.first == id }?.second

    fun load(id: String): List<TelemetrySample> = cached(id)
        ?: (csvFile(id).takeIf { it.exists() }?.bufferedReader()?.use { SessionCsv.read(it) } ?: emptyList())
            .also { cache = id to it }

    fun delete(id: String) {
        if (cache?.first == id) cache = null
        csvFile(id).delete(); File(dir, "$id.json").delete(); refresh()
    }
}
