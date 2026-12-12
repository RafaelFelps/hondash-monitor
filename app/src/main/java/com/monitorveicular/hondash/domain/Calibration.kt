package com.monitorveicular.hondash.domain

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.serialization.Serializable
import kotlin.math.PI

/** Ajuste fino de um parâmetro: valor mostrado = lido × [gain] + [offset]. */
@Serializable
data class ChannelCalibration(val channel: Channel, val gain: Float = 1f, val offset: Float = 0f) {
    val isIdentity get() = gain == 1f && offset == 0f
    fun apply(v: Float) = v * gain + offset
}

object Calibration {
    /** Parâmetros que fazem sentido calibrar. */
    val channels = listOf(Channel.VSS, Channel.RPM, Channel.ECT, Channel.IAT, Channel.BAT, Channel.MAP, Channel.TPS, Channel.O2V, Channel.AFR)

    fun apply(s: TelemetrySample, cal: List<ChannelCalibration>): TelemetrySample {
        val active = cal.filterNot { it.isIdentity }
        if (active.isEmpty()) return s
        val values = HashMap(s.values)
        for (c in active) values[c.channel]?.let { values[c.channel] = c.apply(it) }
        return s.copy(values = values)
    }

    /** Fator de correção do velocímetro a partir de uma velocidade de referência (GPS ou radar). */
    fun speedGain(appSpeed: Float, realSpeed: Float, currentGain: Float = 1f): Float? {
        if (appSpeed <= 5f || realSpeed <= 5f) return null
        return currentGain * realSpeed / appSpeed
    }

    /** Pneu no formato largura/perfil aro, ex.: 185/60 R14. */
    data class Tire(val widthMm: Int, val aspect: Int, val rimIn: Int) {
        /** Circunferência de rolagem em mm. */
        val circumferenceMm: Double get() = PI * (rimIn * 25.4 + 2.0 * widthMm * aspect / 100.0)
        override fun toString() = "$widthMm/$aspect R$rimIn"

        companion object {
            private val re = Regex("""(\d{3})\s*/\s*(\d{2})\s*R?\s*(\d{2})""", RegexOption.IGNORE_CASE)
            fun parse(text: String): Tire? = re.find(text)?.destructured?.let { (w, a, r) -> Tire(w.toInt(), a.toInt(), r.toInt()) }
        }
    }

    /** Fator de velocidade ao trocar o pneu original pelo novo (pneu maior = velocidade real maior). */
    fun tireGain(original: Tire, current: Tire): Float = (current.circumferenceMm / original.circumferenceMm).toFloat()
}
