package com.monitorveicular.hondash

import com.monitorveicular.hondash.domain.AlertEngine
import com.monitorveicular.hondash.domain.AlertRule
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.source.RowGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Casos tirados das gravações reais: rotação de 8000+ rpm e alerta de bateria na partida. */
class FalsePositivesTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16) }.toIntArray()
    private fun s(t: Long, rpm: Float, bat: Float) = TelemetrySample(t, mapOf(Channel.RPM to rpm, Channel.BAT to bat))

    private val row00 = hex("0BD80000000000000800944101000001")
    private val row10 = hex("8589460018C4009300FF0000FF000000")
    private val row20 = hex("8600800003885C001D00170000000000")

    @Test fun guardRejectsResponsesFromAnotherRow() {
        val g = RowGuard()
        assertTrue(g.accept(0x00, row00)); assertTrue(g.accept(0x10, row10)); assertTrue(g.accept(0x20, row20))
        // Linha 0x20 entregue como 0x00 (dava 8576 rpm e 128 km/h)
        assertFalse(g.accept(0x00, hex("8700800003895B001D00170000000000")))
        // Linha 0x00 entregue como 0x10 (dava bateria em 0 V)
        assertFalse(g.accept(0x10, hex("0BEB0000000000000800944101000001")))
        // Linha 0x10 entregue como 0x00
        assertFalse(g.accept(0x00, hex("8389440018C4009500FF0000FF000000")))
        // Leituras normais continuam passando, inclusive com o motor acelerando
        assertTrue(g.accept(0x00, hex("1AF01600000000000000944101000000")))
        assertTrue(g.accept(0x10, hex("8489470020C4009400FF0000FF000000")))
    }

    @Test fun guardRecoversIfReferenceWasWrong() {
        val g = RowGuard(maxRejects = 3)
        g.accept(0x00, row20); g.accept(0x20, row00)   // primeiro ciclo trocado
        repeat(3) { assertFalse(g.accept(0x00, row00)) }
        assertTrue(g.accept(0x00, row00))
        assertTrue(g.accept(0x00, hex("0BE00000000000000800944101000001")))
    }

    @Test fun batteryAlertWaitsAfterEngineStart() {
        val e = AlertEngine(AlertRule.defaults.filter { it.id == "bat_low_running" })
        // Partida: tensão baixa por alguns segundos enquanto o alternador começa a carregar
        assertTrue(e.evaluate(s(0, 200f, 9.8f)).second.isEmpty())
        var t = 300L
        while (t <= 10_000) { assertTrue(e.evaluate(s(t, 900f, 12.2f)).second.isEmpty()); t += 300 }
        // Depois do período de partida, bateria baixa mantida ainda dispara
        while (t < 18_000) { e.evaluate(s(t, 900f, 12.2f)); t += 300 }
        assertEquals(1, e.triggeredCount)
        // Motor desligado e religado: o período de partida recomeça
        e.reset()
        e.evaluate(s(20_000, 0f, 12.4f))
        assertTrue(e.evaluate(s(20_300, 800f, 12.0f)).second.isEmpty())
        assertTrue(e.evaluate(s(24_000, 800f, 12.0f)).second.isEmpty())
    }

    @Test fun customRunningRulesGetStartGrace() {
        val old = AlertRule.custom(Channel.BAT, above = false, threshold = 12.5f, onlyWhenRpmAbove = 400f, now = 1)
            .copy(ignoreAfterStartMs = 0)
        val merged = AlertEngine.mergeWithDefaults(listOf(old)).first { it.id == old.id }
        assertEquals(AlertRule.START_GRACE_MS, merged.ignoreAfterStartMs)
        assertEquals(0L, AlertRule.custom(Channel.ECT, above = true, threshold = 100f, now = 2).ignoreAfterStartMs)
    }
}
