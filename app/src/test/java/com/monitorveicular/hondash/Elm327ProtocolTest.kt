package com.monitorveicular.hondash

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.source.Elm327Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ProtocolTest {
    private fun pid(c: Channel) = Elm327Protocol.pids.first { it.channel == c }

    @Test fun decodesRpm() {
        assertEquals(1726f, Elm327Protocol.decodePid(pid(Channel.RPM), "41 0C 1A F8\r\r>")!!, 0.1f)
    }
    @Test fun decodesWithSearchingAndEcho() {
        assertEquals(50f, Elm327Protocol.decodePid(pid(Channel.ECT), "SEARCHING...\r41 05 5A\r>")!!, 0.1f)
    }
    @Test fun noDataReturnsNull() {
        assertNull(Elm327Protocol.decodePid(pid(Channel.RPM), "NO DATA\r>"))
    }
    @Test fun dtcCanFormat() {
        val d = Elm327Protocol.decodeDtcs("43 02 01 33 04 20\r>")
        assertEquals(listOf("P0133", "P0420"), d.map { it.code })
        assertTrue(d.first().description.contains("lambda"))
    }
    @Test fun dtcLegacyFormat() {
        val d = Elm327Protocol.decodeDtcs("43 01 43 00 00 00 00\r>")
        assertEquals(listOf("P0143"), d.map { it.code })
    }
    @Test fun dtcLetters() {
        assertEquals("C0123", Elm327Protocol.hexToDtc("4123"))
        assertEquals("U0100", Elm327Protocol.hexToDtc("C100"))
        assertEquals("B1234", Elm327Protocol.hexToDtc("9234"))
    }
    @Test fun noDtcs() {
        assertEquals(0, Elm327Protocol.decodeDtcs("43 00\r>").size)
        assertEquals(0, Elm327Protocol.decodeDtcs("NO DATA").size)
    }
}
