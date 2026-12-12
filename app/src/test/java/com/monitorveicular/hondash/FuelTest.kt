package com.monitorveicular.hondash

import com.monitorveicular.hondash.data.JsonStore
import com.monitorveicular.hondash.domain.FuelEntry
import com.monitorveicular.hondash.domain.FuelStats
import com.monitorveicular.hondash.domain.FuelType
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class FuelTest {
    private val day = 86_400_000L

    @Test fun consumptionBetweenFullTanksIncludingPartials() {
        val now = 1_765_000_000_000L
        val entries = listOf(
            FuelEntry(1, now - 30 * day, 10_000.0, 40.0, 6.0),
            FuelEntry(2, now - 20 * day, 10_200.0, 15.0, 6.0, fullTank = false),
            FuelEntry(3, now - 10 * day, 10_480.0, 25.0, 6.2),
            FuelEntry(4, now, 10_880.0, 40.0, 6.0),
        )
        val s = FuelStats.summarize(entries, now)
        assertEquals(2, s.segments.size)
        assertEquals(12.0, s.segments[0].kmPerLiter, 0.01) // 480 km / 40 L
        assertEquals(10.0, s.lastKmPerLiter!!, 0.01)        // 400 km / 40 L
        assertEquals(880.0 / 80.0, s.avgKmPerLiter!!, 0.01)
        assertEquals((90 + 155 + 240) / 880.0, s.costPerKm!!, 0.001)
        assertEquals(95 * 6.0 + 25 * 6.2, s.totalSpent, 0.01)
    }

    @Test fun noConsumptionWithSingleEntry() {
        val s = FuelStats.summarize(listOf(FuelEntry(1, 0, 1000.0, 30.0, 5.0)))
        assertNull(s.avgKmPerLiter)
        assertTrue(s.segments.isEmpty())
    }

    @Test fun ethanolOrGasoline() {
        assertTrue(FuelStats.ethanolPays(4.0, 6.0))
        assertFalse(FuelStats.ethanolPays(4.5, 6.0))
        val entries = listOf(
            FuelEntry(1, 0, 0.0, 40.0, 6.0, FuelType.GASOLINA), FuelEntry(2, 1, 500.0, 40.0, 6.0, FuelType.GASOLINA),
            FuelEntry(3, 2, 850.0, 40.0, 4.0, FuelType.ETANOL),
        )
        assertEquals(350.0 / 500.0, FuelStats.measuredRatio(FuelStats.summarize(entries))!!, 0.001)
    }

    @Test fun jsonStorePersists() {
        val f = Files.createTempFile("fuel", ".json").toFile().also { it.delete() }
        val ser = ListSerializer(FuelEntry.serializer())
        JsonStore(f, ser, emptyList()).update { it + FuelEntry(7, 0, 1.0, 2.0, 3.0) }
        assertEquals(7L, JsonStore(f, ser, emptyList()).value.value.single().id)
    }
}
