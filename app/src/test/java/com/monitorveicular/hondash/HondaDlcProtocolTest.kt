package com.monitorveicular.hondash

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.source.HondaDlcProtocol
import com.monitorveicular.hondash.source.HondaDlcProtocol.EcuKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HondaDlcProtocolTest {
    private fun frame(data: IntArray): IntArray {
        val head = intArrayOf(0x00, data.size + 3) + data
        return head + HondaDlcProtocol.checksum(head)
    }

    @Test fun requestsMatchKnownBytes() {
        // Valores conhecidos dos projetos de referência: 20 05 00 10 CB / 20 05 10 10 BB / 20 05 20 10 AB
        assertArrayEquals(byteArrayOf(0x20, 0x05, 0x00, 0x10, 0xCB.toByte()), HondaDlcProtocol.readRequest(0x00, 0x10))
        assertArrayEquals(byteArrayOf(0x20, 0x05, 0x10, 0x10, 0xBB.toByte()), HondaDlcProtocol.readRequest(0x10, 0x10))
        assertArrayEquals(byteArrayOf(0x20, 0x05, 0x20, 0x10, 0xAB.toByte()), HondaDlcProtocol.readRequest(0x20, 0x10))
    }

    @Test fun extractsResponseAfterEcho() {
        val data = IntArray(16) { it + 1 }
        val echo = intArrayOf(0x20, 0x05, 0x00, 0x10, 0xCB)
        val buf = echo + frame(data)
        assertArrayEquals(data, HondaDlcProtocol.extractResponse(buf, buf.size, 16))
    }

    @Test fun rejectsBadChecksumAndIncomplete() {
        val f = frame(IntArray(16) { 7 })
        val bad = f.copyOf().also { it[it.lastIndex] = (it.last() + 1) and 0xFF }
        assertNull(HondaDlcProtocol.extractResponse(bad, bad.size, 16))
        assertNull(HondaDlcProtocol.extractResponse(f, f.size - 1, 16))
    }

    @Test fun decodesRowsObd1() {
        // OBD1: rpm = 1875000 / (raw + 1). raw 0x0270 (624) -> 3000 rpm
        val row0 = IntArray(16).also { it[0] = 0x02; it[1] = 0x70; it[2] = 80; it[0x0C] = 0x08; it[0x0B] = 0x21; it[0x08] = 0x08 }
        val row1 = IntArray(16).also { it[2] = 140; it[4] = 124; it[5] = 40; it[7] = 146 }
        val row2 = IntArray(16).also { it[0] = 128; it[1] = 140; it[4] = 0x02; it[5] = 0x71; it[6] = 104 }
        var kind = HondaDlcProtocol.detectKind(0x0270, EcuKind.UNKNOWN)
        assertEquals(EcuKind.OBD1, kind)
        val d = HondaDlcProtocol.decode(mapOf(0x00 to row0, 0x10 to row1, 0x20 to row2), kind)
        assertEquals(3000f, d.values[Channel.RPM]!!, 2f)
        assertEquals(80f, d.values[Channel.VSS])
        assertEquals(0.95f, d.values[Channel.MAP]!!, 0.01f)      // 140*0.716-5 = 95 kPa
        assertEquals(50f, d.values[Channel.TPS]!!, 0.1f)
        assertEquals(13.97f, d.values[Channel.BAT]!!, 0.05f)
        assertEquals(0f, d.values[Channel.STFT]!!, 0.01f)
        assertEquals(2.5f, d.values[Channel.INJ]!!, 0.01f)
        assertEquals(20f, d.values[Channel.IGN]!!, 0.01f)
        assertTrue(d.flags.containsAll(listOf(Flag.VTEC, Flag.MIL, Flag.FUEL_RELAY, Flag.BRAKE)))
        assertEquals(-100f + 140f / 1.28f, d.values[Channel.LTFT]!!, 0.1f)
    }

    @Test fun ignoresMissingLtftStartupO2AndVtecAtIdle() {
        val row0 = IntArray(16).also { it[0] = 0x0C; it[1] = 0x80; it[0x0C] = 0x08 }  // OBD2 raw 3200 = 800 rpm
        val row1 = IntArray(16).also { it[5] = 190 }                                  // 3,7 V: sonda aquecendo
        val row2 = IntArray(16).also { it[0] = 130; it[1] = 0 }
        val d = HondaDlcProtocol.decode(mapOf(0x00 to row0, 0x10 to row1, 0x20 to row2), EcuKind.OBD2)
        assertEquals(800f, d.values[Channel.RPM]!!, 1f)
        assertFalse(Flag.VTEC in d.flags)
        assertNull(d.values[Channel.O2V])
        assertNull(d.values[Channel.LTFT])
        assertNotNull(d.values[Channel.STFT])
    }

    @Test fun obd2RpmAndDetection() {
        assertEquals(EcuKind.OBD2, HondaDlcProtocol.detectKind(0, EcuKind.UNKNOWN))
        assertEquals(EcuKind.OBD2, HondaDlcProtocol.detectKind(12000, EcuKind.UNKNOWN))
        assertEquals(EcuKind.OBD1, HondaDlcProtocol.detectKind(0xFFFF, EcuKind.UNKNOWN))
        assertEquals(EcuKind.UNKNOWN, HondaDlcProtocol.detectKind(2800, EcuKind.UNKNOWN))
        assertEquals(3000f, HondaDlcProtocol.rpm(12000, EcuKind.OBD2))
        assertEquals(0f, HondaDlcProtocol.rpm(0xFFFF, EcuKind.OBD1))
    }

    @Test fun thermistorIsPlausible() {
        val warm = HondaDlcProtocol.thermistor(50)
        val cold = HondaDlcProtocol.thermistor(180)
        assertTrue("warm $warm", warm in 70f..100f)
        assertTrue("cold $cold", cold in 0f..40f)
    }

    @Test fun decodesHondaDtcs() {
        val row = IntArray(16).also { it[0] = 0x01; it[3] = 0x10; it[8] = 0x01 }
        val d = HondaDlcProtocol.decodeDtcs(mapOf(0x40 to row))
        assertEquals(listOf("Honda 01", "Honda 06", "Honda 17"), d.map { it.code })
    }
}
