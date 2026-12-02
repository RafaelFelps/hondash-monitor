package com.monitorveicular.hondash.model

import kotlinx.serialization.Serializable

/** Preferências de unidade de exibição. Internamente tudo é métrico (°C, km/h, bar). */
@Serializable
data class UnitPrefs(val fahrenheit: Boolean = false, val mph: Boolean = false, val psi: Boolean = false) {
    fun convert(c: Channel, v: Float): Float = when {
        fahrenheit && (c == Channel.ECT || c == Channel.IAT) -> v * 9f / 5f + 32f
        mph && c == Channel.VSS -> v * 0.621371f
        psi && c == Channel.MAP -> v * 14.5038f
        else -> v
    }
    fun unit(c: Channel): String = when {
        fahrenheit && (c == Channel.ECT || c == Channel.IAT) -> "°F"
        mph && c == Channel.VSS -> "mph"
        psi && c == Channel.MAP -> "psi"
        else -> c.unit
    }
    fun format(c: Channel, v: Float?): String = if (v == null) "--" else c.format(convert(c, v))
}
