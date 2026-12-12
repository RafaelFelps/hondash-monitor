package com.monitorveicular.hondash

import com.monitorveicular.hondash.domain.PerfTest
import com.monitorveicular.hondash.domain.PerformanceRun
import com.monitorveicular.hondash.domain.TripMeter
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.TelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Test

class PerformanceTest {
    private fun s(t: Long, v: Float) = TelemetrySample(t, mapOf(Channel.VSS to v, Channel.RPM to 3000f + v * 30))

    /** Parado 1 s, depois acelera a 10 km/h por segundo (amostras a 10 Hz). */
    private fun launch(run: PerformanceRun, startV: Float = 0f, accel: Float = 10f, seconds: Int = 15) {
        for (i in 0..10) run.feed(s(i * 100L, startV))
        for (i in 1..seconds * 10) run.feed(s(1000L + i * 100L, startV + accel * i / 10f))
    }

    @Test fun zeroTo100() {
        val r = PerformanceRun(PerfTest.ZERO_100)
        launch(r)
        assertEquals(PerformanceRun.State.DONE, r.state)
        assertEquals(10_000.0, r.result!!.timeMs.toDouble(), 150.0)
        // 0-100 em 10 s com aceleração constante = 138,9 m
        assertEquals(138.9, r.result!!.distanceM, 3.0)
    }

    @Test fun rollingStartsOnlyWhenCrossingFrom() {
        val r = PerformanceRun(PerfTest.ROLL_60_100)
        launch(r, startV = 40f, accel = 5f, seconds = 15)
        assertEquals(PerformanceRun.State.DONE, r.state)
        assertEquals(8_000.0, r.result!!.timeMs.toDouble(), 150.0)
    }

    @Test fun quarterMile() {
        val r = PerformanceRun(PerfTest.QUARTER_MILE)
        launch(r, accel = 8f, seconds = 40)
        assertEquals(PerformanceRun.State.DONE, r.state)
        // d = a t²/2 com a = 8 km/h/s = 2,222 m/s² -> t = sqrt(2*402,3/2,222) = 19,0 s
        assertEquals(19_030.0, r.result!!.timeMs.toDouble(), 200.0)
        assertEquals(402.336, r.result!!.distanceM, 0.01)
    }

    @Test fun braking() {
        val r = PerformanceRun(PerfTest.BRAKE_100_0)
        for (i in 0..10) r.feed(s(i * 100L, 105f))
        // desacelera 30 km/h por segundo
        var v = 105f; var t = 1000L
        while (v > 0f) { t += 100; v = (v - 3f).coerceAtLeast(0f); r.feed(s(t, v)) }
        assertEquals(PerformanceRun.State.DONE, r.state)
        assertEquals(3_333.0, r.result!!.timeMs.toDouble(), 150.0)
        assertEquals(46.3, r.result!!.distanceM, 2.5)
    }

    @Test fun waitsForStop() {
        val r = PerformanceRun(PerfTest.ZERO_60)
        r.feed(s(0, 30f))
        assertEquals(PerformanceRun.State.WAITING, r.state)
        r.feed(s(100, 0f))
        assertEquals(PerformanceRun.State.ARMED, r.state)
    }

    @Test fun tripMeter() {
        val m = TripMeter(); m.start()
        for (i in 0..600) m.feed(s(i * 100L, 60f))
        assertEquals(1000.0, m.distanceM, 1.0)
        assertEquals(60f, m.avgSpeed, 0.1f)
    }
}
