package com.monitorveicular.hondash

import com.monitorveicular.hondash.domain.AlertEngine
import com.monitorveicular.hondash.domain.AlertRule
import com.monitorveicular.hondash.domain.ShiftLightEngine
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.TelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmsShiftLightTest {
    private fun s(t: Long, vararg v: Pair<Channel, Float>) = TelemetrySample(t, mapOf(*v))

    @Test fun minDurationFiltersShortSpikes() {
        val e = AlertEngine(listOf(AlertRule("bat", Channel.BAT, above = false, threshold = 12.5f, minDurationMs = 2000)))
        // Queda de 0,3 s logo após a partida: não dispara
        assertTrue(e.evaluate(s(0, Channel.BAT to 11.8f)).second.isEmpty())
        assertTrue(e.evaluate(s(300, Channel.BAT to 14f)).second.isEmpty())
        // Queda mantida por 2 s: dispara, com o início no primeiro instante abaixo do limite
        assertTrue(e.evaluate(s(1000, Channel.BAT to 12f)).second.isEmpty())
        assertTrue(e.evaluate(s(2500, Channel.BAT to 12f)).second.isEmpty())
        val fired = e.evaluate(s(3000, Channel.BAT to 12f)).second.single()
        assertEquals(1000L, fired.sinceMs)
    }

    @Test fun customRuleOnAnyChannelAndCriticalFlag() {
        val r = AlertRule.custom(Channel.IAT, above = true, threshold = 50f, critical = true, now = 1)
        val e = AlertEngine(listOf(r))
        val a = e.evaluate(s(0, Channel.IAT to 55f)).second.single()
        assertTrue(a.critical)
        assertTrue(r.custom)
    }

    @Test fun mergeKeepsCustomRulesAndMigratesDurations() {
        val custom = AlertRule.custom(Channel.TPS, above = true, threshold = 90f, now = 5)
        val oldBat = AlertRule.defaults.first { it.id == "bat_low_running" }.copy(threshold = 12.4f, minDurationMs = 0)
        val merged = AlertEngine.mergeWithDefaults(listOf(oldBat, custom), keepDurations = false)
        assertTrue(merged.any { it.id == custom.id })
        val bat = merged.first { it.id == "bat_low_running" }
        assertEquals(12.4f, bat.threshold, 0.001f)
        assertEquals(2000L, bat.minDurationMs)
        // Depois da migração, a duração escolhida pelo usuário é mantida
        assertEquals(0L, AlertEngine.mergeWithDefaults(listOf(oldBat), keepDurations = true).first { it.id == "bat_low_running" }.minDurationMs)
    }

    @Test fun shiftLightFiresOncePerGear() {
        val e = ShiftLightEngine(7000f)
        assertFalse(e.update(6500f))
        assertTrue(e.update(7050f))
        assertFalse(e.update(7300f))
        assertFalse(e.update(6800f)) // ainda não rearmou (precisa cair 400 rpm)
        assertFalse(e.update(4500f)) // troca feita
        assertTrue(e.update(7001f))
    }

    @Test fun shiftLightLeds() {
        assertEquals(0 to false, ShiftLightEngine.ledsLit(5000f, 7000f, 1500f))
        assertEquals(5 to false, ShiftLightEngine.ledsLit(6250f, 7000f, 1500f))
        assertEquals(10 to true, ShiftLightEngine.ledsLit(7000f, 7000f, 1500f))
    }
}
