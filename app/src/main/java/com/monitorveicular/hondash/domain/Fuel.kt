package com.monitorveicular.hondash.domain

import kotlinx.serialization.Serializable
import java.util.Calendar

@Serializable
enum class FuelType(val label: String) { GASOLINA("Gasolina"), ETANOL("Etanol"), OUTRO("Outro") }

/** Um abastecimento. */
@Serializable
data class FuelEntry(
    val id: Long,
    val timeMs: Long,
    val odometerKm: Double,
    val liters: Double,
    val pricePerLiter: Double,
    val fuel: FuelType = FuelType.GASOLINA,
    /** Encheu o tanque: necessário para calcular o consumo. */
    val fullTank: Boolean = true,
    val note: String = "",
) {
    val total: Double get() = liters * pricePerLiter
}

/** Consumo medido entre dois abastecimentos de tanque cheio. */
data class FuelSegment(val fromKm: Double, val toKm: Double, val liters: Double, val cost: Double, val endMs: Long, val fuel: FuelType) {
    val km get() = toKm - fromKm
    val kmPerLiter get() = if (liters > 0) km / liters else 0.0
}

data class FuelSummary(
    val segments: List<FuelSegment>,
    val avgKmPerLiter: Double?,
    val lastKmPerLiter: Double?,
    val costPerKm: Double?,
    val totalSpent: Double,
    val totalLiters: Double,
    val spentThisMonth: Double,
    val kmTracked: Double,
)

object FuelStats {
    fun summarize(entries: List<FuelEntry>, now: Long = System.currentTimeMillis()): FuelSummary {
        val sorted = entries.sortedWith(compareBy<FuelEntry> { it.odometerKm }.thenBy { it.timeMs })
        val segments = ArrayList<FuelSegment>()
        var lastFull: FuelEntry? = null
        var liters = 0.0; var cost = 0.0
        for (e in sorted) {
            if (lastFull != null) { liters += e.liters; cost += e.total }
            if (e.fullTank) {
                if (lastFull != null && e.odometerKm > lastFull.odometerKm && liters > 0)
                    segments += FuelSegment(lastFull.odometerKm, e.odometerKm, liters, cost, e.timeMs, e.fuel)
                lastFull = e; liters = 0.0; cost = 0.0
            }
        }
        val km = segments.sumOf { it.km }
        val segLiters = segments.sumOf { it.liters }
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val month = cal.get(Calendar.MONTH); val year = cal.get(Calendar.YEAR)
        val thisMonth = entries.filter { e ->
            val c = Calendar.getInstance().apply { timeInMillis = e.timeMs }
            c.get(Calendar.MONTH) == month && c.get(Calendar.YEAR) == year
        }.sumOf { it.total }
        return FuelSummary(
            segments = segments,
            avgKmPerLiter = if (segLiters > 0) km / segLiters else null,
            lastKmPerLiter = segments.lastOrNull()?.kmPerLiter,
            costPerKm = if (km > 0) segments.sumOf { it.cost } / km else null,
            totalSpent = entries.sumOf { it.total },
            totalLiters = entries.sumOf { it.liters },
            spentThisMonth = thisMonth,
            kmTracked = km,
        )
    }

    /**
     * Etanol ou gasolina: compensa etanol se o preço dele for até [ratio] do preço da gasolina.
     * Sem consumo medido dos dois, usa a regra dos 70%.
     */
    fun ethanolPays(ethanolPrice: Double, gasolinePrice: Double, ratio: Double = 0.7): Boolean = ethanolPrice <= gasolinePrice * ratio

    /** Razão de consumo etanol/gasolina medida no próprio carro, quando há dados dos dois. */
    fun measuredRatio(summary: FuelSummary): Double? {
        fun avg(t: FuelType) = summary.segments.filter { it.fuel == t }.let { s ->
            val l = s.sumOf { it.liters }; if (l > 0) s.sumOf { it.km } / l else null }
        val e = avg(FuelType.ETANOL) ?: return null
        val g = avg(FuelType.GASOLINA) ?: return null
        return e / g
    }
}
