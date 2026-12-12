package com.monitorveicular.hondash

import com.monitorveicular.hondash.domain.Parking
import com.monitorveicular.hondash.domain.ParkingSpot
import org.junit.Assert.assertEquals
import org.junit.Test

class ParkingTest {
    @Test fun distance() {
        // Praça da Sé -> MASP (São Paulo): ~2,9 km
        val d = Parking.distanceM(-23.5505, -46.6333, -23.5614, -46.6559)
        assertEquals(2600.0, d, 300.0)
        assertEquals("850 m", Parking.formatDistance(850.4))
        assertEquals("2.6 km".replace('.', '.'), Parking.formatDistance(2600.0).replace(',', '.'))
    }

    @Test fun historyKeepsNewestFirstAndLimit() {
        var h = emptyList<ParkingSpot>()
        repeat(40) { h = Parking.add(h, ParkingSpot(it.toLong(), 0.0, 0.0)) }
        assertEquals(Parking.MAX_HISTORY, h.size)
        assertEquals(39L, h.first().timeMs)
        assertEquals("-23.550500,-46.633300", ParkingSpot(0, -23.5505, -46.6333).latLon)
    }

    @Test fun elapsed() {
        assertEquals("há 5 min", Parking.formatElapsed(5 * 60_000L))
        assertEquals("há 2 h 10 min", Parking.formatElapsed(130 * 60_000L))
    }
}
