package com.monitorveicular.hondash

import com.monitorveicular.hondash.domain.AlertEngine
import com.monitorveicular.hondash.domain.AlertRule
import com.monitorveicular.hondash.domain.SessionCsv
import com.monitorveicular.hondash.domain.StatsAccumulator
import com.monitorveicular.hondash.domain.downsample
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.source.SimulatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class DomainTest {
    private fun s(t: Long, vararg v: Pair<Channel, Float>, flags: Set<Flag> = emptySet()) = TelemetrySample(t, mapOf(*v), flags)

    @Test fun alertTriggersOnceWithHysteresis() {
        val e = AlertEngine(listOf(AlertRule("ect", Channel.ECT, true, 100f)))
        assertEquals(1, e.evaluate(s(0, Channel.ECT to 101f)).second.size)
        assertEquals(0, e.evaluate(s(1, Channel.ECT to 99.5f)).second.size) // dentro da histerese, continua ativo
        assertEquals(1, e.evaluate(s(2, Channel.ECT to 99.5f)).first.size)
        assertEquals(0, e.evaluate(s(3, Channel.ECT to 90f)).first.size)
        assertEquals(1, e.evaluate(s(4, Channel.ECT to 102f)).second.size)
        assertEquals(2, e.triggeredCount)
    }

    @Test fun conditionalAlertNeedsThrottle() {
        val e = AlertEngine(listOf(AlertRule("lean", Channel.AFR, true, 13.8f, onlyWhenTpsAbove = 80f)))
        assertEquals(0, e.evaluate(s(0, Channel.AFR to 15f, Channel.TPS to 20f)).first.size)
        assertEquals(1, e.evaluate(s(1, Channel.AFR to 15f, Channel.TPS to 90f)).first.size)
    }

    @Test fun milAlert() {
        val e = AlertEngine(emptyList())
        assertEquals(AlertEngine.MIL_ID, e.evaluate(s(0, flags = setOf(Flag.MIL))).second.single().id)
    }

    @Test fun statsDistanceAndZeroToHundred() {
        val acc = StatsAccumulator()
        // 0 -> 100 km/h em 8 s, depois 100 km/h por 36 s (1 km)
        for (i in 0..80) acc.add(s(i * 100L, Channel.VSS to i * 1.25f))
        for (i in 1..360) acc.add(s(8000 + i * 100L, Channel.VSS to 100f))
        assertEquals(8000L, acc.best0to100Ms)
        assertEquals(1.11, acc.distanceKm, 0.02)
        assertEquals(100f, acc.stats().getValue(Channel.VSS).max)
    }

    @Test fun csvRoundTrip() {
        val w = StringWriter()
        w.write(SessionCsv.header() + "\n")
        val a = s(1000, Channel.RPM to 3000f, Channel.MAP to 0.55f, flags = setOf(Flag.VTEC))
        SessionCsv.write(w, a, 1000)
        val back = SessionCsv.read(w.toString().reader().buffered()).single()
        assertEquals(3000f, back[Channel.RPM])
        assertEquals(0.55f, back[Channel.MAP]!!, 0.001f)
        assertTrue(back.has(Flag.VTEC))
        assertTrue(SessionCsv.header().startsWith("timestamp_ms,tempo_s,rpm_rpm"))
    }

    @Test fun downsampleKeepsPeaks() {
        val pts = (0 until 10_000).map { it.toLong() to if (it == 5000) 99f else 1f }
        val d = downsample(pts, 200)
        assertTrue(d.size <= 210)
        assertTrue(d.any { it.second == 99f })
    }

    @Test fun simulatorProducesPlausibleData() {
        val sim = SimulatorEngine(42)
        var maxRpm = 0f; var maxSpeed = 0f
        var last: TelemetrySample? = null
        for (i in 0 until 6000) { // 10 minutos
            last = sim.step(100, i * 100L)
            maxRpm = maxOf(maxRpm, last[Channel.RPM]!!); maxSpeed = maxOf(maxSpeed, last[Channel.VSS]!!)
        }
        assertNotNull(last)
        assertTrue("rpm $maxRpm", maxRpm in 3000f..8400f)
        assertTrue("vss $maxSpeed", maxSpeed in 40f..250f)
        assertTrue(last!![Channel.ECT]!! > 60f)
    }
}
