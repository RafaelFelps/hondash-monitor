package com.monitorveicular.hondash.source

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Converte as mensagens do WebSocket do HonDash em [TelemetrySample].
 *
 * O backend do HonDash (src/websocket.py) envia a cada ~100 ms:
 *   {"data": {"rpm": 3200, "vss": 60, "ect": 88, "iat": 30, "tps": 22, "map": 0.65,
 *             "o2": 14.7, "o2_cmd": 14.7, "bat": 13.9, "gear": 3, "cam": 20,
 *             "vtec": false, "mil": false, "fan": false, ...}}
 * As unidades seguem o setup do HonDash (padrão: °C, km/h, bar, AFR).
 */
object HondashParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val channelKeys = listOf(
        Channel.RPM, Channel.VSS, Channel.ECT, Channel.IAT, Channel.TPS, Channel.MAP,
        Channel.AFR, Channel.AFR_CMD, Channel.BAT, Channel.GEAR, Channel.CAM, Channel.ETH,
    )

    /** Retorna null quando a mensagem não é de dados (setup, alert, datalogs...). */
    fun parse(text: String, nowMs: Long = System.currentTimeMillis()): TelemetrySample? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val data = root["data"] as? JsonObject ?: return null
        val values = HashMap<Channel, Float>()
        for (c in channelKeys) {
            val v = number(data[c.key]) ?: continue
            values[c] = normalize(c, v)
        }
        val flags = HashSet<Flag>()
        for (f in Flag.entries) if (bool(data[f.key])) flags += f
        return TelemetrySample(nowMs, values, flags)
    }

    /** Tolera bar/mbar e AFR/lambda caso o usuário tenha mudado as unidades no HonDash. */
    private fun normalize(c: Channel, v: Float): Float = when {
        c == Channel.MAP && v > 10f -> v / 1000f          // mbar -> bar
        (c == Channel.AFR || c == Channel.AFR_CMD) && v in 0.3f..2f -> v * 14.7f // lambda -> AFR
        else -> v
    }

    internal fun number(e: JsonElement?): Float? {
        val p = e as? JsonPrimitive ?: return null
        p.floatOrNull?.let { return if (it.isNaN()) null else it }
        return when (p.content.trim().uppercase()) {
            "N" -> 0f
            "R" -> -1f
            "TRUE", "ON" -> 1f
            "FALSE", "OFF" -> 0f
            else -> null
        }
    }

    internal fun bool(e: JsonElement?): Boolean {
        val p = e as? JsonPrimitive ?: return false
        p.booleanOrNull?.let { return it }
        p.floatOrNull?.let { return it != 0f }
        return p.content.trim().lowercase() in setOf("on", "true", "yes", "1")
    }

    /** Mensagem para ligar/desligar o datalog interno do HonDash. */
    const val TOGGLE_DATALOG = """{"action":"toggle_datalog"}"""
}
