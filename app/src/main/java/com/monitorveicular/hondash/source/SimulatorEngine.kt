package com.monitorveicular.hondash.source

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.model.TelemetrySample
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Modelo simples de um Civic com motor K20 andando na cidade/estrada.
 * Gera acelerações, trocas de marcha, VTEC acima de 5800 rpm, aquecimento do motor etc.
 * Não depende de Android, então também é usado nos testes.
 */
class SimulatorEngine(seed: Long = System.nanoTime()) {
    private val rnd = Random(seed)
    private val ratios = floatArrayOf(0f, 3.27f, 2.13f, 1.52f, 1.15f, 0.92f, 0.74f)
    private val finalDrive = 4.76f
    private val tireCircM = 1.94f

    var speedKmh = 0f; private set
    var gear = 1; private set
    var rpm = 850f; private set
    var ect = 28f; private set
    private var iat = 27f
    private var throttle = 0f
    private var targetThrottle = 0f
    private var phaseLeftMs = 0L
    private var shiftCooldownMs = 0L
    private var cam = 0f
    var dtcs = mutableListOf(Dtc("P0420", DtcDictionary.describe("P0420")), Dtc("P2646", DtcDictionary.describe("P2646"), pending = true))
        private set

    private var targetSpeed = 0f
    private var aggressive = false

    fun step(dtMs: Long, now: Long): TelemetrySample {
        val dt = dtMs / 1000f
        // O "motorista" escolhe uma velocidade alvo de tempos em tempos.
        phaseLeftMs -= dtMs
        if (phaseLeftMs <= 0) {
            val r = rnd.nextFloat()
            aggressive = false
            targetSpeed = when {
                r < 0.12f -> 0f                                   // semáforo
                r < 0.45f -> 30f + rnd.nextFloat() * 30f          // cidade
                r < 0.75f -> 70f + rnd.nextFloat() * 40f          // estrada
                r < 0.90f -> 110f + rnd.nextFloat() * 20f         // rodovia
                else -> { aggressive = true; 110f + rnd.nextFloat() * 50f } // pé embaixo
            }
            phaseLeftMs = (if (targetSpeed == 0f) 4000 + rnd.nextInt(5000) else 8000 + rnd.nextInt(14000)).toLong()
        }
        val err = targetSpeed - speedKmh
        targetThrottle = when {
            aggressive && err > 3f -> 100f
            err < -6f -> 0f
            targetSpeed == 0f -> 0f
            else -> (6f + speedKmh * 0.18f + err * 2.2f).coerceIn(0f, 70f)
        }
        throttle += (targetThrottle - throttle) * min(1f, dt * 5f)

        // Dinâmica longitudinal (m/s²): tração por marcha, arrasto aerodinâmico, rolagem e freio.
        val v = speedKmh / 3.6f
        val vtecBoost = if (rpm > 5800f) 1.15f else 1f
        val traction = 4.2f * Math.pow((ratios[gear] / ratios[1]).toDouble(), 0.8).toFloat() * throttle / 100f * vtecBoost
        val drag = 0.15f + 0.00031f * v * v
        val brake = if (err < -6f || (targetSpeed == 0f && speedKmh > 0f)) 3.2f else 0f
        speedKmh = max(0f, (v + (traction - drag - brake) * dt) * 3.6f)

        // Rotação a partir da velocidade e marcha.
        val wheelRpm = speedKmh / 3.6f / tireCircM * 60f
        val coupled = wheelRpm * ratios[gear] * finalDrive
        rpm = if (gear == 1 && coupled < 1500f) max(850f + throttle * 22f, coupled) else max(800f, coupled)
        rpm += rnd.nextFloat() * 30f - 15f

        // Trocas de marcha.
        shiftCooldownMs -= dtMs
        if (shiftCooldownMs <= 0) {
            val upAt = if (throttle > 85f) 8000f else 2500f + throttle * 25f
            val downAt = if (throttle > 85f) 4500f else 1400f
            if (rpm > upAt && gear < 6) { gear++; shiftCooldownMs = 700 }
            else if (gear > 1 && rpm < downAt && wheelRpm * ratios[gear - 1] * finalDrive < 7200f) { gear--; shiftCooldownMs = 700 }
            if (speedKmh < 3f) gear = 1
        }
        rpm = rpm.coerceIn(700f, 8300f)

        // Térmico: aquece até ~88 °C, sobe sob carga, ventoinha segura em ~95 °C.
        val heat = 0.08f + throttle / 100f * 0.35f
        val cooling = if (ect > 95f) 0.6f else (speedKmh / 100f) * 0.15f + 0.02f
        ect += (heat - cooling * ((ect - 25f) / 70f)) * dt * 4f
        ect = ect.coerceIn(20f, 118f)
        iat += ((30f + throttle * 0.08f - speedKmh * 0.03f) - iat) * dt * 0.1f

        val map = (0.30f + throttle / 100f * 0.72f + rnd.nextFloat() * 0.02f).coerceAtMost(1.02f)
        val afrTarget = when { throttle > 70f -> 12.5f; throttle < 3f && speedKmh > 10f -> 19.5f; else -> 14.7f }
        val afr = afrTarget + rnd.nextFloat() * 0.6f - 0.3f
        cam += ((if (rpm in 2500f..6500f) throttle * 0.4f else 5f) - cam) * dt * 2f
        val bat = 14.1f - (if (ect > 95f) 0.4f else 0f) + rnd.nextFloat() * 0.15f

        val flags = buildSet {
            if (rpm > 5800f && throttle > 40f) add(Flag.VTEC)
            if (ect > 95f) add(Flag.FAN)
            if (throttle < 1f && speedKmh > 3f) add(Flag.BRAKE)
            add(Flag.FUEL_RELAY)
            if (dtcs.any { !it.pending }) add(Flag.MIL)
        }
        return TelemetrySample(
            now,
            mapOf(
                Channel.RPM to rpm, Channel.VSS to speedKmh, Channel.ECT to ect, Channel.IAT to iat,
                Channel.TPS to throttle, Channel.MAP to map, Channel.AFR to afr, Channel.AFR_CMD to afrTarget,
                Channel.BAT to bat, Channel.GEAR to gear.toFloat(), Channel.CAM to cam,
                Channel.LOAD to (map / 1.02f * 100f).coerceAtMost(100f),
                Channel.O2V to (if (afr < 14.7f) 0.8f else 0.15f) + rnd.nextFloat() * 0.08f,
                Channel.IGN to (12f + rpm / 400f - throttle * 0.08f).coerceIn(5f, 40f),
                Channel.STFT to rnd.nextFloat() * 6f - 3f,
                Channel.LTFT to 2.3f,
                Channel.INJ to (1.8f + map * 9f),
                Channel.IAC to if (throttle < 3f) 32f else 18f,
            ),
            flags,
        )
    }

    fun clearDtcs() { dtcs = mutableListOf() }
}
