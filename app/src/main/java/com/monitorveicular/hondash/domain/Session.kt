package com.monitorveicular.hondash.domain

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.serialization.Serializable
import java.io.BufferedReader
import java.io.Writer
import java.util.Locale

@Serializable
data class SessionSummary(
    val id: String,
    val name: String,
    val source: String,
    val startMs: Long,
    val durationMs: Long,
    val samples: Int,
    val distanceKm: Double,
    val vtecMs: Long,
    val best0to100Ms: Long? = null,
    val alerts: Int,
    val stats: Map<Channel, ChannelStats>,
    val dtcs: List<String> = emptyList(),
    /** Lista dos alertas (a partir da 1.0.4). Sessões antigas só têm a contagem em [alerts]. */
    val alertEvents: List<AlertEvent>? = null,
)

/** Formato CSV das sessões: legível no Excel/LibreOffice e reimportável pelo app. */
object SessionCsv {
    val channels = Channel.entries
    val flags = listOf(Flag.VTEC, Flag.MIL, Flag.FAN, Flag.BRAKE)

    fun header(): String = buildList {
        add("timestamp_ms"); add("tempo_s")
        channels.forEach { add("${it.key}_${it.unit.replace("°", "").replace("/", "").ifEmpty { "n" }}".lowercase()) }
        flags.forEach { add(it.key) }
        rawRows.forEach { add("raw_%02x".format(it)) }
    }.joinToString(",")

    val rawRows = listOf(0x00, 0x10, 0x20)

    fun row(s: TelemetrySample, startMs: Long): String = buildString {
        append(s.timestampMs).append(',')
        append(String.format(Locale.US, "%.2f", (s.timestampMs - startMs) / 1000.0))
        for (c in channels) {
            append(',')
            s[c]?.let { append(String.format(Locale.US, "%.${maxOf(c.decimals, 1)}f", it)) }
        }
        for (f in flags) append(',').append(if (s.has(f)) 1 else 0)
        for (r in rawRows) {
            append(',')
            s.raw?.get(r)?.forEach { b -> append("%02X".format(b)) }
        }
    }

    fun write(w: Writer, s: TelemetrySample, startMs: Long) { w.write(row(s, startMs)); w.write("\n") }

    fun read(r: BufferedReader): List<TelemetrySample> {
        val header = r.readLine()?.split(",") ?: return emptyList()
        val chIdx = channels.mapNotNull { c -> header.indexOfFirst { it.startsWith(c.key + "_") }.takeIf { it >= 0 }?.let { c to it } }
        val flIdx = flags.mapNotNull { f -> header.indexOf(f.key).takeIf { it >= 0 }?.let { f to it } }
        val out = ArrayList<TelemetrySample>()
        r.lineSequence().forEach { line ->
            val cols = line.split(",")
            val ts = cols.getOrNull(0)?.toLongOrNull() ?: return@forEach
            val values = HashMap<Channel, Float>()
            for ((c, i) in chIdx) cols.getOrNull(i)?.toFloatOrNull()?.let { values[c] = it }
            val fl = flIdx.filter { (_, i) -> cols.getOrNull(i) == "1" }.map { it.first }.toSet()
            out += TelemetrySample(ts, values, fl)
        }
        return out
    }
}

/** Reduz uma série longa para no máximo [maxPoints] pontos preservando picos (min/máx por balde). */
fun downsample(values: List<Pair<Long, Float>>, maxPoints: Int): List<Pair<Long, Float>> {
    if (values.size <= maxPoints || maxPoints < 4) return values
    val bucket = values.size.toDouble() / (maxPoints / 2)
    val out = ArrayList<Pair<Long, Float>>(maxPoints)
    var i = 0.0
    while (i < values.size) {
        val slice = values.subList(i.toInt(), minOf(values.size, (i + bucket).toInt().coerceAtLeast(i.toInt() + 1)))
        val mn = slice.minBy { it.second }; val mx = slice.maxBy { it.second }
        if (mn.first <= mx.first) { out += mn; if (mx !== mn) out += mx } else { out += mx; out += mn }
        i += bucket
    }
    return out
}
