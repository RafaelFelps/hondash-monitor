package com.monitorveicular.hondash.domain

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.serialization.Serializable

@Serializable
data class ChannelStats(val min: Float, val max: Float, val avg: Float, val count: Int)

/** Acumula mín/máx/média, distância, tempo em VTEC e melhor 0-100 km/h. */
class StatsAccumulator {
    private val min = HashMap<Channel, Float>()
    private val max = HashMap<Channel, Float>()
    private val sum = HashMap<Channel, Double>()
    private val count = HashMap<Channel, Int>()
    var firstMs: Long? = null; private set
    var lastMs: Long? = null; private set
    var distanceKm = 0.0; private set
    var vtecMs = 0L; private set
    var best0to100Ms: Long? = null; private set
    private var launchStartMs: Long? = null
    private var prev: TelemetrySample? = null

    fun add(s: TelemetrySample) {
        if (firstMs == null) firstMs = s.timestampMs
        lastMs = s.timestampMs
        for ((c, v) in s.values) {
            if (v.isNaN()) continue
            min[c] = minOf(min[c] ?: v, v)
            max[c] = maxOf(max[c] ?: v, v)
            sum[c] = (sum[c] ?: 0.0) + v
            count[c] = (count[c] ?: 0) + 1
        }
        val p = prev
        if (p != null) {
            val dt = (s.timestampMs - p.timestampMs).coerceIn(0, 2000)
            val v0 = p[Channel.VSS]; val v1 = s[Channel.VSS]
            if (v0 != null && v1 != null) distanceKm += (v0 + v1) / 2.0 * dt / 3_600_000.0
            if (p.has(Flag.VTEC)) vtecMs += dt
        }
        // 0-100 km/h: começa quando o carro está parado, conta até cruzar 100.
        val speed = s[Channel.VSS]
        if (speed != null) {
            if (speed <= 0.5f) launchStartMs = s.timestampMs
            else if (speed >= 100f && launchStartMs != null) {
                val t = s.timestampMs - launchStartMs!!
                if (t in 1500..30_000 && (best0to100Ms == null || t < best0to100Ms!!)) best0to100Ms = t
                launchStartMs = null
            }
        }
        prev = s
    }

    fun stats(): Map<Channel, ChannelStats> = count.keys.associateWith { c ->
        ChannelStats(min.getValue(c), max.getValue(c), (sum.getValue(c) / count.getValue(c)).toFloat(), count.getValue(c))
    }

    val durationMs: Long get() = (lastMs ?: 0L) - (firstMs ?: 0L)

    fun reset() {
        min.clear(); max.clear(); sum.clear(); count.clear()
        firstMs = null; lastMs = null; distanceKm = 0.0; vtecMs = 0; best0to100Ms = null; launchStartMs = null; prev = null
    }
}

/** Buffer circular de amostras para os gráficos ao vivo. */
class RingBuffer<T>(private val capacity: Int) {
    private val data = ArrayDeque<T>(capacity)
    fun add(item: T) { if (data.size == capacity) data.removeFirst(); data.addLast(item) }
    fun snapshot(): List<T> = data.toList()
    val size get() = data.size
    fun clear() = data.clear()
}
