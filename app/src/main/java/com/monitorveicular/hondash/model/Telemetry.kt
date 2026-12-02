package com.monitorveicular.hondash.model

/**
 * Canais de telemetria suportados. As chaves seguem os nomes usados pelo
 * WebSocket do HonDash (porta 5678), para que o mapeamento seja direto.
 */
enum class Channel(
    val key: String,
    val label: String,
    val unit: String,
    val min: Float,
    val max: Float,
    val decimals: Int,
) {
    RPM("rpm", "Rotação", "rpm", 0f, 9000f, 0),
    VSS("vss", "Velocidade", "km/h", 0f, 260f, 0),
    ECT("ect", "Temp. motor", "°C", 0f, 130f, 0),
    IAT("iat", "Temp. do ar", "°C", -10f, 90f, 0),
    TPS("tps", "Acelerador", "%", 0f, 100f, 0),
    MAP("map", "Pressão coletor", "bar", 0f, 2.5f, 2),
    AFR("o2", "Mistura", "AFR", 10f, 20f, 1),
    AFR_CMD("o2_cmd", "Mistura alvo", "AFR", 10f, 20f, 1),
    BAT("bat", "Bateria", "V", 10f, 16f, 1),
    GEAR("gear", "Marcha", "", 0f, 6f, 0),
    CAM("cam", "Ângulo VTC", "°", -10f, 60f, 0),
    ETH("eth", "Etanol", "%", 0f, 100f, 0),
    LOAD("load", "Carga motor", "%", 0f, 100f, 0),
    O2V("o2v", "Sonda O2", "V", 0f, 1.1f, 2),
    IGN("ign", "Avanço ignição", "°", -10f, 50f, 1),
    STFT("stft", "Correção curta", "%", -30f, 30f, 1),
    LTFT("ltft", "Correção longa", "%", -30f, 30f, 1),
    INJ("inj", "Tempo injeção", "ms", 0f, 20f, 2),
    IAC("iac", "Válvula IAC", "%", 0f, 100f, 0);

    fun format(value: Float?): String {
        if (value == null || value.isNaN()) return "--"
        return if (decimals == 0) value.toInt().toString() else "%.${decimals}f".format(value)
    }

    companion object {
        private val byKey = entries.associateBy { it.key }
        fun fromKey(key: String): Channel? = byKey[key]
        /** Canais que aparecem por padrão nos gráficos. */
        val chartable = listOf(RPM, VSS, ECT, IAT, TPS, MAP, AFR, O2V, BAT, IGN, STFT, LTFT, INJ, CAM, LOAD)
    }
}

/** Indicadores ligados/desligados vindos da ECU. */
enum class Flag(val key: String, val label: String) {
    VTEC("vtec", "VTEC"),
    MIL("mil", "Injeção (MIL)"),
    FAN("fan", "Ventoinha"),
    BRAKE("bksw", "Freio"),
    FUEL_RELAY("flr", "Relé bomba"),
    SCS("scs", "Conector SCS"),
    AC("ac", "Ar-condicionado");
}

/** Uma amostra de dados num instante. Valores ausentes simplesmente não estão no mapa. */
data class TelemetrySample(
    val timestampMs: Long,
    val values: Map<Channel, Float>,
    val flags: Set<Flag> = emptySet(),
    /** Bytes brutos lidos da ECU (endereço -> dados), gravados na sessão para diagnóstico. */
    val raw: Map<Int, IntArray>? = null,
) {
    operator fun get(c: Channel): Float? = values[c]
    fun has(f: Flag) = f in flags
}

enum class SourceType(val label: String, val description: String) {
    HONDASH_BT("Hondash scanner (Bluetooth)", "Scanner Hondash \"OBD\" no conector de 3 pinos. ECUs Honda OBD1/OBD2A 92-01."),
    SIMULATOR("Simulador", "Dados realistas gerados no celular. Funciona sem carro."),
    HONDASH("HonDash Raspberry (Wi-Fi)", "Painel HonDash em Raspberry Pi com K-Pro/S300, via WebSocket."),
    ELM327("OBD-II ELM327 (Bluetooth)", "Leitor OBD-II genérico. Permite ler e apagar códigos de falha."),
}

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val detail: String) : ConnectionState
    data class Connected(val detail: String) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

data class Dtc(val code: String, val description: String, val pending: Boolean = false)
