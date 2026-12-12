package com.monitorveicular.hondash

import com.monitorveicular.hondash.data.DtcHistoryStore
import com.monitorveicular.hondash.domain.DtcHistory
import com.monitorveicular.hondash.domain.RateMeter
import com.monitorveicular.hondash.domain.SampleThrottle
import com.monitorveicular.hondash.model.Dtc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class PollingDtcTest {
    @Test fun throttleLimitsRateButToleratesJitter() {
        val t = SampleThrottle(200)
        val accepted = (0 until 50).map { it * 50L }.filter { t.accept(it) }
        assertEquals(listOf(0L, 200L, 400L), accepted.take(3))
        assertEquals(13, accepted.size)
        // Fonte que já lê a ~5 Hz com variação não perde amostras
        val t2 = SampleThrottle(200)
        assertTrue(listOf(0L, 195L, 390L, 600L, 790L).all { t2.accept(it) })
        assertTrue(SampleThrottle(0).let { th -> (0..10).all { th.accept(it.toLong()) } })
    }

    @Test fun rateMeter() {
        val m = RateMeter(3000)
        var r = 0f
        for (i in 0..40) r = m.add(i * 100L)
        assertEquals(10f, r, 0.1f)
    }

    @Test fun historyTracksNewReturningAndGoneCodes() {
        val p0505 = Dtc("P0505", "Marcha lenta")
        val c1 = Dtc("1", "Sonda O2")
        var m = DtcHistory.merge(emptyList(), listOf(p0505), 1000)
        assertEquals(listOf("P0505"), m.appeared.map { it.code })
        m = DtcHistory.merge(m.history, listOf(p0505), 2000)
        assertTrue(m.appeared.isEmpty())
        assertEquals(2, m.history.single().occurrences)
        m = DtcHistory.merge(m.history, listOf(c1), 3000)
        assertEquals(listOf("1"), m.appeared.map { it.code })
        assertFalse(m.history.first { it.code == "P0505" }.active)
        // P0505 voltou: avisa de novo
        m = DtcHistory.merge(m.history, listOf(p0505, c1), 4000)
        assertEquals(listOf("P0505"), m.appeared.map { it.code })
        val cleared = DtcHistory.cleared(m.history, 5000)
        assertTrue(cleared.none { it.active })
        assertEquals(5000L, cleared.first().clearedMs)
    }

    @Test fun storePersists() {
        val f = Files.createTempFile("dtc", ".json").toFile().also { it.delete() }
        DtcHistoryStore(f).record(listOf(Dtc("P0301", "Falha cilindro 1")), 10)
        val reloaded = DtcHistoryStore(f).history.value
        assertEquals("P0301", reloaded.single().code)
        assertEquals(10L, reloaded.single().firstSeenMs)
    }
}
