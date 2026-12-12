package com.monitorveicular.hondash

import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.Backup
import com.monitorveicular.hondash.data.DtcHistoryStore
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.ToolsData
import com.monitorveicular.hondash.domain.FuelEntry
import com.monitorveicular.hondash.model.Dtc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupTest {
    private fun tmp() = Files.createTempDirectory("bk").toFile()

    private class Env {
        val root: File = Files.createTempDirectory("env").toFile()
        val settings = SettingsStore(null, AppSettings())
        val tools = ToolsData(File(root, "tools"))
        val dtcFile = File(root, "dtc.json")
        val dtc = DtcHistoryStore(dtcFile)
        val sessions = File(root, "sessions").apply { mkdirs() }
        val backup = Backup(settings, tools, dtcFile, sessions, "1.1.0")
    }

    @Test fun roundTrip() {
        val a = Env()
        a.settings.update { it.copy(shiftLightRpm = 6500f, keepScreenOn = false) }
        a.tools.fuel.update { it + FuelEntry(1, 0, 1000.0, 40.0, 6.0) }
        a.dtc.record(listOf(Dtc("P0505", "Marcha lenta")), 5)
        File(a.sessions, "20261201_100000.csv").writeText("timestamp_ms\n")
        File(a.sessions, "20261201_100000.json").writeText("{}")
        val out = ByteArrayOutputStream()
        a.backup.export(out, includeSessions = true)

        val b = Env()
        File(b.sessions, "20261201_100000.json").writeText("{\"keep\":true}")
        val r = b.backup.import(ByteArrayInputStream(out.toByteArray()))
        assertTrue(r.settings)
        assertTrue(r.dtcHistory)
        assertEquals(1, r.tools)
        assertEquals(0, r.sessions) // a sessão já existia: não sobrescreve
        assertTrue(File(b.sessions, "20261201_100000.csv").exists())
        assertEquals("{\"keep\":true}", File(b.sessions, "20261201_100000.json").readText())
        assertEquals(6500f, b.settings.settings.value.shiftLightRpm)
        assertFalse(b.settings.settings.value.keepScreenOn)
        assertEquals(1000.0, b.tools.fuel.value.value.single().odometerKm, 0.0)
        b.dtc.reload()
        assertEquals("P0505", b.dtc.history.value.single().code)
    }

    @Test fun rejectsForeignZipAndUnsafeNames() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("sessions/../../evil.json")); z.write("x".toByteArray()); z.closeEntry()
        }
        val e = Env()
        val err = runCatching { e.backup.import(ByteArrayInputStream(out.toByteArray())) }.exceptionOrNull()
        assertTrue(err is IllegalArgumentException)
        assertFalse(File(e.root, "evil.json").exists())
        assertFalse(Backup.safeName("../x.json"))
        assertTrue(Backup.safeName("20261201_100000.csv"))
    }
}
