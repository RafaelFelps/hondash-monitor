package com.monitorveicular.hondash

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.source.HondashParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class HondashParserTest {
    @Test fun parsesDataMessage() {
        val msg = """{"data": {"bat": 13.9, "gear": 3, "iat": 31, "tps": 22, "ect": 88, "rpm": 3200, "vss": 60,
            "o2": 14.7, "o2_cmd": 14.7, "cam": 20, "mil": false, "fan": true, "bksw": false, "flr": true,
            "vtp": false, "vts": false, "vtec": "on", "eth": 0, "scs": false, "fmw": "4.2", "map": 0.65,
            "an0": 0.1, "time": "12:00", "odo": 1234, "style": "day", "name": "KPRO4", "ver": "3.1", "hddlg": false}}"""
        val s = HondashParser.parse(msg, 1000L)!!
        assertEquals(3200f, s[Channel.RPM])
        assertEquals(60f, s[Channel.VSS])
        assertEquals(0.65f, s[Channel.MAP]!!, 0.001f)
        assertEquals(3f, s[Channel.GEAR])
        assertTrue(s.has(Flag.VTEC)); assertTrue(s.has(Flag.FAN)); assertFalse(s.has(Flag.MIL))
        assertEquals(1000L, s.timestampMs)
    }

    @Test fun ignoresNonDataMessages() {
        assertNull(HondashParser.parse("""{"action":"alert","message":"x"}"""))
        assertNull(HondashParser.parse("""{"setup": {}}"""))
        assertNull(HondashParser.parse("not json"))
    }

    @Test fun normalizesUnitsAndNeutral() {
        val s = HondashParser.parse("""{"data":{"map": 1013, "o2": 1.0, "gear": "N"}}""")!!
        assertEquals(1.013f, s[Channel.MAP]!!, 0.001f)
        assertEquals(14.7f, s[Channel.AFR]!!, 0.01f)
        assertEquals(0f, s[Channel.GEAR])
    }
}
