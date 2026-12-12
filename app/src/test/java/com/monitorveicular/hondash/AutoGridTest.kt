package com.monitorveicular.hondash

import com.monitorveicular.hondash.auto.AutoGrid
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.model.UnitPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoGridTest {
    private val s = TelemetrySample(0, mapOf(Channel.VSS to 82f, Channel.RPM to 3150f, Channel.ECT to 104f, Channel.BAT to 14.1f))

    @Test fun cellsShowValueUnitAndLabel() {
        val cells = AutoGrid.cells(s, AutoGrid.defaults, UnitPrefs(), setOf(Channel.ECT), null)
        assertEquals(6, cells.size)
        assertEquals("82 km/h", cells[0].title)
        assertEquals("Velocidade", cells[0].subtitle)
        assertTrue(cells[2].warn)
        assertEquals("-- V", cells[4].title)
    }

    @Test fun alertTakesFirstSlot() {
        val cells = AutoGrid.cells(s, AutoGrid.defaults, UnitPrefs(), emptySet(), "Temp. motor > 103 °C")
        assertEquals(AutoGrid.MAX_CELLS, cells.size)
        assertEquals("ALERTA", cells[0].title)
        assertEquals("Monitor Hondash", AutoGrid.title(ConnectionState.Connected("x")))
    }
}
