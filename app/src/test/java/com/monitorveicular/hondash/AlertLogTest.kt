package com.monitorveicular.hondash

import com.monitorveicular.hondash.domain.AlertLog
import com.monitorveicular.hondash.domain.AlertRule
import com.monitorveicular.hondash.domain.SessionSummary
import com.monitorveicular.hondash.domain.sessionAlerts
import com.monitorveicular.hondash.domain.worstText
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.TelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertLogTest {
    private fun s(t: Long, vararg v: Pair<Channel, Float>) = TelemetrySample(t, mapOf(*v))

    @Test fun replayFindsEventWithDurationAndWorstValue() {
        val samples = (0..100).map { i ->
            val ect = if (i in 20..40) 104f + (i - 20) * 0.1f else 90f
            s(i * 100L, Channel.ECT to ect, Channel.RPM to 900f)
        }
        val ev = AlertLog.replay(samples, AlertRule.defaults)
        assertEquals(1, ev.size)
        assertEquals("ect_high", ev[0].id)
        assertEquals(2000L, ev[0].startMs)
        assertEquals(4100L, ev[0].endMs)
        assertEquals(106f, ev[0].worstValue!!, 0.01f)
        assertEquals("106 °C", ev[0].worstText(AlertRule.defaults))
    }

    @Test fun replayIgnoresOldBogusReadings() {
        // Gravações antigas: LTFT -100% (ECU sem correção longa) e O2 3,7 V na partida
        val samples = (0..50).map { s(it * 100L, Channel.LTFT to -100f, Channel.RPM to 900f, Channel.O2V to 3.7f, Channel.TPS to 90f) }
        assertTrue(AlertLog.replay(samples, AlertRule.defaults).isEmpty())
    }

    @Test fun oldSessionShowsDiscardedBogusAlert() {
        // Caso real: LTFT sempre -100% e queda da bateria logo após a partida
        val samples = (0..50).map { i -> s(i * 100L, Channel.LTFT to -100f, Channel.RPM to 1000f, Channel.BAT to if (i == 10) 11.8f else 14f) }
        val sum = SessionSummary("x", "x", "x", 0, 5000, 51, 0.0, 0, null, 2, emptyMap())
        val a = sessionAlerts(sum, samples, AlertRule.defaults)!!
        assertTrue(a.reconstructed)
        // A queda de 0,1 s da bateria não vira alarme: a regra padrão exige 2 s (1.1.0)
        assertTrue(a.events.isEmpty())
        assertEquals(listOf("ltft_rich"), a.discarded.map { it.first.id })
    }

    @Test fun recordedEventsWinOverReplay() {
        val sum = SessionSummary("x", "x", "x", 0, 1000, 10, 0.0, 0, null, 2, emptyMap(), alertEvents = emptyList())
        val a = sessionAlerts(sum, null, AlertRule.defaults)!!
        assertFalse(a.reconstructed)
        assertEquals(0, a.events.size)
    }
}
