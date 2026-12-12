package com.monitorveicular.hondash.domain

import kotlinx.serialization.Serializable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Lugar onde o carro foi estacionado. */
@Serializable
data class ParkingSpot(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val accuracyM: Float? = null,
    /** Salvo sozinho quando o carro desligou. */
    val auto: Boolean = false,
    val address: String? = null,
    val note: String = "",
) {
    val latLon get() = "%.6f,%.6f".format(java.util.Locale.US, lat, lon)
}

object Parking {
    const val MAX_HISTORY = 30

    /** Coloca o novo local no topo, mantendo no máximo [MAX_HISTORY]. */
    fun add(history: List<ParkingSpot>, spot: ParkingSpot) = (listOf(spot) + history).take(MAX_HISTORY)

    /** Distância em metros entre dois pontos (fórmula de haversine). */
    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }

    fun formatDistance(m: Double) = if (m < 1000) "${m.toInt()} m" else "%.1f km".format(m / 1000)

    fun formatElapsed(ms: Long): String {
        val min = ms / 60_000
        return when {
            min < 1 -> "agora há pouco"
            min < 60 -> "há $min min"
            min < 48 * 60 -> "há ${min / 60} h ${min % 60} min"
            else -> "há ${min / 1440} dias"
        }
    }
}
