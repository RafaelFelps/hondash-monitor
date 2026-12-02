package com.monitorveicular.hondash.source

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Dtc

/** Comandos e decodificação do ELM327 (OBD-II modo 01, 03, 04 e 07). Sem dependência de Android. */
object Elm327Protocol {
    val initCommands = listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")

    data class Pid(val command: String, val channel: Channel, val bytes: Int, val decode: (IntArray) -> Float)

    val pids = listOf(
        Pid("010C", Channel.RPM, 2) { (it[0] * 256 + it[1]) / 4f },
        Pid("010D", Channel.VSS, 1) { it[0].toFloat() },
        Pid("0111", Channel.TPS, 1) { it[0] * 100f / 255f },
        Pid("010B", Channel.MAP, 1) { it[0] / 100f },            // kPa -> bar
        Pid("0105", Channel.ECT, 1) { it[0] - 40f },
        Pid("010F", Channel.IAT, 1) { it[0] - 40f },
        Pid("0104", Channel.LOAD, 1) { it[0] * 100f / 255f },
        Pid("0142", Channel.BAT, 2) { (it[0] * 256 + it[1]) / 1000f },
    )

    /** PIDs rápidos são lidos todo ciclo; os lentos (temperaturas, bateria) a cada N ciclos. */
    val fastPids = pids.filter { it.channel in setOf(Channel.RPM, Channel.VSS, Channel.TPS, Channel.MAP, Channel.LOAD) }
    val slowPids = pids - fastPids.toSet()

    /** Limpa a resposta do ELM: remove eco, prompt '>', "SEARCHING..." e espaços. */
    fun clean(raw: String): String = raw
        .replace(">", "")
        .replace("SEARCHING...", "")
        .lines().map { it.trim() }.filter { it.isNotEmpty() }
        .joinToString("") { it.replace(" ", "") }
        .uppercase()

    fun isError(clean: String) = clean.isEmpty() || listOf("NODATA", "ERROR", "UNABLETOCONNECT", "?", "STOPPED", "BUSINIT")
        .any { clean.contains(it) }

    /** Decodifica uma resposta de modo 01. Ex.: "410C1AF8" -> RPM 1726. */
    fun decodePid(pid: Pid, raw: String): Float? {
        val c = clean(raw)
        if (isError(c)) return null
        val header = "41" + pid.command.substring(2)
        val idx = c.indexOf(header)
        if (idx < 0) return null
        val dataHex = c.substring(idx + header.length)
        if (dataHex.length < pid.bytes * 2) return null
        val bytes = IntArray(pid.bytes) { dataHex.substring(it * 2, it * 2 + 2).toIntOrNull(16) ?: return null }
        return pid.decode(bytes)
    }

    /** Decodifica a resposta de "03" (confirmados) ou "07" (pendentes), em CAN ou protocolos antigos. */
    fun decodeDtcs(raw: String, pending: Boolean = false): List<Dtc> {
        val marker = if (pending) "47" else "43"
        val lines = raw.replace(">", "").lines()
            .map { it.trim().replace(" ", "").uppercase() }
            .filter { it.isNotEmpty() && !it.startsWith("SEARCHING") }
            .map { it.replace(Regex("^[0-9A-F]:"), "") }
        if (lines.isEmpty() || lines.any { isError(it) }) return emptyList()
        val payload = if (lines.size > 1 && lines.all { it.startsWith(marker) }) {
            // Protocolos não-CAN: cada linha = marcador + 3 códigos.
            lines.joinToString("") { it.drop(2) }
        } else {
            val joined = lines.joinToString("")
            val i = joined.indexOf(marker)
            if (i < 0) return emptyList()
            var body = joined.substring(i + 2)
            if (body.length % 4 == 2) body = body.drop(2) // CAN: primeiro byte é a quantidade
            body
        }
        return payload.chunked(4)
            .filter { it.length == 4 && it != "0000" }
            .distinct()
            .map { val code = hexToDtc(it); Dtc(code, DtcDictionary.describe(code), pending) }
    }

    /** Converte 2 bytes no formato SAE J2012. "0133" -> "P0133", "C123" -> "U0123"... */
    fun hexToDtc(hex4: String): String {
        val first = hex4[0].digitToInt(16)
        val letter = "PCBU"[first shr 2]
        val d1 = first and 0x3
        return "$letter$d1${hex4.substring(1)}"
    }

    fun clearedOk(raw: String) = clean(raw).contains("44")
}
