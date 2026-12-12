package com.monitorveicular.hondash.domain

/**
 * Detecta o momento de trocar de marcha: dispara uma vez quando a rotação cruza [shiftAt]
 * e só rearma depois que ela cai [rearmBelow] rpm abaixo do ponto (troca feita).
 */
class ShiftLightEngine(var shiftAt: Float, var rearmBelow: Float = 400f) {
    private var armed = true

    /** Retorna true quando é hora de avisar a troca. */
    fun update(rpm: Float?): Boolean {
        val v = rpm ?: return false
        if (armed && v >= shiftAt) { armed = false; return true }
        if (!armed && v < shiftAt - rearmBelow) armed = true
        return false
    }

    fun reset() { armed = true }

    companion object {
        /** Quantos LEDs (de [leds]) ficam acesos e se a barra deve piscar. */
        fun ledsLit(rpm: Float?, shiftAt: Float, range: Float, leds: Int = 10): Pair<Int, Boolean> {
            val v = rpm ?: 0f
            val r = range.coerceAtLeast(100f)
            val lit = (((v - (shiftAt - r)) / r) * leds).toInt().coerceIn(0, leds)
            return lit to (v >= shiftAt)
        }
    }
}
