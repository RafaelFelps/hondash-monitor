package com.monitorveicular.hondash.data

import android.content.Context
import com.monitorveicular.hondash.domain.AlertRule
import com.monitorveicular.hondash.model.SourceType
import com.monitorveicular.hondash.model.UnitPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class AppSettings(
    val source: SourceType = SourceType.HONDASH_BT,
    val scannerAddress: String = "",
    val scannerName: String = "",
    /** UNKNOWN = detectar automaticamente. */
    val ecuKind: com.monitorveicular.hondash.source.HondaDlcProtocol.EcuKind = com.monitorveicular.hondash.source.HondaDlcProtocol.EcuKind.UNKNOWN,
    val hondashHost: String = "192.168.4.1",
    val hondashPort: Int = 5678,
    val elmAddress: String = "",
    val elmName: String = "",
    val units: UnitPrefs = UnitPrefs(),
    val keepScreenOn: Boolean = true,
    val alertSound: Boolean = true,
    val alertVibration: Boolean = true,
    val autoRecord: Boolean = true,
    /** Serviço em segundo plano: conecta sozinho quando o carro liga e alerta mesmo com o app fechado. */
    val backgroundMode: Boolean = true,
    val chartWindowSec: Int = 60,
    val shiftLightRpm: Float = 7200f,
    val shiftLightEnabled: Boolean = true,
    /** Faixa (rpm) antes do ponto de troca em que as luzes vão acendendo. */
    val shiftLightRangeRpm: Float = 1500f,
    val shiftLightSound: Boolean = true,
    val shiftLightFlash: Boolean = true,
    val alertRules: List<AlertRule> = AlertRule.defaults,
    /** Frequência de leitura dos parâmetros. */
    val pollRate: com.monitorveicular.hondash.domain.PollRate = com.monitorveicular.hondash.domain.PollRate.MAX,
    /** Gerenciador de DTC: lê os códigos sozinho ao conectar, periodicamente e quando a luz de injeção acende. */
    val dtcAutoRead: Boolean = true,
    val dtcAutoIntervalMin: Int = 10,
    val dtcNotify: Boolean = true,
    /** Ajustes finos dos sensores (ganho e deslocamento). */
    val calibrations: List<com.monitorveicular.hondash.domain.ChannelCalibration> = emptyList(),
    /** Salva o local do carro sozinho quando ele é desligado. */
    val parkingAuto: Boolean = true,
    /** Personalização do Painel. */
    val dashboard: com.monitorveicular.hondash.domain.DashboardLayout = com.monitorveicular.hondash.domain.DashboardLayout(),
    /** Valores mostrados na grade do Android Auto. */
    val autoTiles: List<com.monitorveicular.hondash.model.Channel> = com.monitorveicular.hondash.auto.AutoGrid.defaults,
    /** Versão do formato salvo, para migrações. */
    val schema: Int = 0,
)

/** Persiste as configurações em SharedPreferences como JSON. */
class SettingsStore(context: Context?, initial: AppSettings? = null) {
    /** Sem contexto (testes/prévias) funciona só em memória. */
    private val prefs = context?.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _settings = MutableStateFlow(initial ?: load())
    val settings: StateFlow<AppSettings> = _settings

    private fun load(): AppSettings = (prefs?.getString("json", null)
        ?.let { runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull() } ?: AppSettings())
        .let {
            it.copy(source = SourceType.HONDASH_BT, schema = SCHEMA,
                alertRules = com.monitorveicular.hondash.domain.AlertEngine.mergeWithDefaults(it.alertRules, keepDurations = it.schema >= 2))
        }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs?.edit()?.putString("json", json.encodeToString(next))?.apply()
    }

    fun exportJson(): String = json.encodeToString(_settings.value)

    /** Substitui as configurações pelas de um backup. Retorna false se o texto não for válido. */
    fun importJson(text: String): Boolean {
        val imported = runCatching { json.decodeFromString<AppSettings>(text) }.getOrNull() ?: return false
        update {
            imported.copy(source = SourceType.HONDASH_BT, schema = SCHEMA,
                alertRules = com.monitorveicular.hondash.domain.AlertEngine.mergeWithDefaults(imported.alertRules, keepDurations = imported.schema >= 2))
        }
        return true
    }

    companion object {
        /** 2 = alarmes com duração mínima (1.1.0). */
        const val SCHEMA = 2
    }
}
