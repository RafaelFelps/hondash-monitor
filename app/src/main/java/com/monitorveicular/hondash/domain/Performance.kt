package com.monitorveicular.hondash.domain

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.serialization.Serializable

/** Testes de desempenho medidos pela velocidade da ECU. */
@Serializable
enum class PerfTest(val label: String, val from: Float, val to: Float?, val distanceM: Double? = null) {
    ZERO_60("0-60 km/h", 0f, 60f),
    ZERO_100("0-100 km/h", 0f, 100f),
    ROLL_60_100("Retomada 60-100", 60f, 100f),
    ROLL_80_120("Retomada 80-120", 80f, 120f),
    QUARTER_MILE("402 m (1/4 milha)", 0f, null, 402.336),
    METERS_1000("1000 m", 0f, null, 1000.0),
    BRAKE_100_0("Frenagem 100-0", 100f, 0f);

    val braking get() = to != null && to < from
    val standing get() = from == 0f && !braking
}

@Serializable
data class PerfResult(
    val test: PerfTest,
    val dateMs: Long,
    val timeMs: Long,
    val distanceM: Double,
    /** Velocidade ao final (para testes de distância) ou inicial (frenagem). */
    val speedKmh: Float,
    val maxRpm: Float? = null,
)

/** Uma medição em andamento: alimente com cada amostra e acompanhe [state]. */
class PerformanceRun(val test: PerfTest, private val timeoutMs: Long = 60_000) {
    enum class State { WAITING, ARMED, RUNNING, DONE, FAILED }

    var state = State.WAITING; private set
    var result: PerfResult? = null; private set
    var startMs = 0L; private set
    var elapsedMs = 0L; private set
    var distanceM = 0.0; private set
    private var prevT = 0L
    private var prevV: Float? = null
    private var maxRpm: Float? = null

    /** Texto de instrução para o motorista. */
    val instruction: String get() = when (state) {
        State.WAITING -> when {
            test.braking -> "Acelere acima de ${test.from.toInt()} km/h"
            test.standing -> "Pare o carro para começar"
            else -> "Fique abaixo de ${test.from.toInt()} km/h"
        }
        State.ARMED -> when {
            test.braking -> "Freie quando quiser: começa ao passar de ${test.from.toInt()} km/h"
            test.standing -> "Pronto! Acelere"
            else -> "Pronto! Acelere: começa em ${test.from.toInt()} km/h"
        }
        State.RUNNING -> "Medindo…"
        State.DONE -> "Concluído"
        State.FAILED -> "Tempo esgotado, tente de novo"
    }

    fun feed(s: TelemetrySample) {
        val v = s[Channel.VSS] ?: return
        val t = s.timestampMs
        val pv = prevV
        when (state) {
            State.WAITING -> if (armCondition(v)) state = State.ARMED
            State.ARMED -> {
                if (!armCondition(v) && pv != null && startCondition(pv, v)) {
                    startMs = if (test.standing) prevT else cross(prevT, pv, t, v, test.from)
                    distanceM = 0.0; maxRpm = s[Channel.RPM]
                    state = State.RUNNING
                    // Já integra o trecho desde o início
                    distanceM += segment(startMs, t, if (test.standing) 0f else test.from, v)
                    checkFinish(prevT, pv, t, v)
                } else if (!armCondition(v) && !test.standing && !test.braking && v > test.from) {
                    // passou do ponto de início sem ter cruzado: volta a esperar
                    state = State.WAITING
                }
            }
            State.RUNNING -> {
                if (pv != null) distanceM += segment(prevT, t, pv, v)
                s[Channel.RPM]?.let { r -> maxRpm = maxOf(maxRpm ?: r, r) }
                elapsedMs = t - startMs
                if (pv != null) checkFinish(prevT, pv, t, v)
                if (state == State.RUNNING) {
                    when {
                        abort(v) -> { state = State.WAITING; if (armCondition(v)) state = State.ARMED }
                        elapsedMs > timeoutMs -> state = State.FAILED
                    }
                }
            }
            State.DONE, State.FAILED -> {}
        }
        prevT = t; prevV = v
    }

    private fun armCondition(v: Float) = when {
        test.braking -> v >= test.from + 2f
        test.standing -> v <= 0.5f
        else -> v < test.from - 2f
    }

    private fun startCondition(pv: Float, v: Float) = when {
        test.braking -> pv > test.from && v <= test.from
        test.standing -> v > 0.5f
        else -> pv < test.from && v >= test.from
    }

    private fun abort(v: Float) = when {
        test.braking -> v > test.from + 5f
        test.standing -> v <= 0.5f && distanceM < 2.0
        else -> v < test.from - 5f
    }

    private fun checkFinish(t0: Long, v0: Float, t1: Long, v1: Float) {
        val target = test.to
        val dist = test.distanceM
        val end: Long? = when {
            test.braking && v1 <= 0.5f -> t1
            !test.braking && target != null && v1 >= target -> cross(t0, v0, t1, v1, target)
            dist != null && distanceM >= dist -> {
                // Volta proporcionalmente no último trecho para achar o instante exato da distância
                val segD = segment(t0, t1, v0, v1)
                val over = distanceM - dist
                val frac = if (segD > 0) (1 - over / segD).coerceIn(0.0, 1.0) else 1.0
                distanceM = dist
                t0 + ((t1 - t0) * frac).toLong()
            }
            else -> null
        }
        if (end != null) {
            elapsedMs = end - startMs
            state = State.DONE
            result = PerfResult(test, System.currentTimeMillis(), elapsedMs, distanceM,
                if (test.braking) test.from else v1, maxRpm)
        }
    }

    companion object {
        /** Instante interpolado em que a velocidade cruzou [target]. */
        fun cross(t0: Long, v0: Float, t1: Long, v1: Float, target: Float): Long {
            if (v1 == v0) return t1
            val f = ((target - v0) / (v1 - v0)).coerceIn(0f, 1f)
            return t0 + ((t1 - t0) * f).toLong()
        }

        /** Distância (m) percorrida entre dois instantes, pela média das velocidades (km/h). */
        fun segment(t0: Long, t1: Long, v0: Float, v1: Float): Double =
            ((v0 + v1) / 2.0 / 3.6) * ((t1 - t0).coerceIn(0, 2000) / 1000.0)

        /** Melhor resultado de cada teste. */
        fun best(results: List<PerfResult>): Map<PerfTest, PerfResult> =
            results.groupBy { it.test }.mapValues { (_, l) -> l.minBy { it.timeMs } }
    }
}

/** Medidor de trajeto: distância, tempo, velocidade média e máxima desde o início. */
class TripMeter {
    var running = false; private set
    var distanceM = 0.0; private set
    var timeMs = 0L; private set
    var maxSpeed = 0f; private set
    private var prev: TelemetrySample? = null

    fun start() { running = true; prev = null }
    fun stop() { running = false; prev = null }
    fun reset() { distanceM = 0.0; timeMs = 0; maxSpeed = 0f; prev = null }

    fun feed(s: TelemetrySample) {
        if (!running) return
        val v = s[Channel.VSS] ?: return
        prev?.let { p ->
            val pv = p[Channel.VSS] ?: v
            distanceM += PerformanceRun.segment(p.timestampMs, s.timestampMs, pv, v)
            timeMs += (s.timestampMs - p.timestampMs).coerceIn(0, 2000)
        }
        maxSpeed = maxOf(maxSpeed, v)
        prev = s
    }

    val avgSpeed: Float get() = if (timeMs > 0) (distanceM / (timeMs / 1000.0) * 3.6).toFloat() else 0f
}
