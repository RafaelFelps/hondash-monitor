package com.monitorveicular.hondash

import com.monitorveicular.hondash.domain.DashboardLayout
import com.monitorveicular.hondash.model.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardLayoutTest {
    @Test fun toggleAndMove() {
        var l = DashboardLayout(tiles = listOf(Channel.ECT, Channel.BAT))
        l = l.toggle(Channel.TPS)
        assertEquals(listOf(Channel.ECT, Channel.BAT, Channel.TPS), l.tiles)
        l = l.move(Channel.TPS, -1)
        assertEquals(listOf(Channel.ECT, Channel.TPS, Channel.BAT), l.tiles)
        assertSame(l, l.move(Channel.ECT, -1))
        l = l.toggle(Channel.ECT)
        assertFalse(Channel.ECT in l.tiles)
        assertTrue(Channel.GEAR !in DashboardLayout.selectable)
    }
}
