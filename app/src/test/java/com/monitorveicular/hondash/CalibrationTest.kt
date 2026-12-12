package com.monitorveicular.hondash

import com.monitorveicular.hondash.domain.Calibration
import com.monitorveicular.hondash.domain.ChannelCalibration
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.TelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class CalibrationTest {
    @Test fun appliesGainAndOffsetOnlyToConfiguredChannels() {
        val s = TelemetrySample(0, mapOf(Channel.VSS to 100f, Channel.ECT to 90f, Channel.BAT to 13.8f))
        val out = Calibration.apply(s, listOf(ChannelCalibration(Channel.VSS, gain = 1.05f), ChannelCalibration(Channel.ECT, offset = -3f)))
        assertEquals(105f, out[Channel.VSS]!!, 0.01f)
        assertEquals(87f, out[Channel.ECT]!!, 0.01f)
        assertEquals(13.8f, out[Channel.BAT]!!, 0.01f)
        assertSame(s, Calibration.apply(s, listOf(ChannelCalibration(Channel.VSS))))
    }

    @Test fun speedGainFromGps() {
        assertEquals(0.95f, Calibration.speedGain(100f, 95f)!!, 0.001f)
        assertEquals(0.9975f, Calibration.speedGain(100f, 95f, currentGain = 1.05f)!!, 0.001f)
        assertNull(Calibration.speedGain(2f, 3f))
    }

    @Test fun tireGain() {
        val o = Calibration.Tire.parse("185/60 R14")!!
        val n = Calibration.Tire.parse("195/50r15")!!
        assertEquals("195/50 R15", n.toString())
        // 185/60 R14 = 1814,6 mm; 195/50 R15 = 1809,6 mm
        assertEquals(1814.6, o.circumferenceMm, 0.5)
        assertEquals(0.9972f, Calibration.tireGain(o, n), 0.0005f)
        assertNull(Calibration.Tire.parse("abc"))
    }
}
