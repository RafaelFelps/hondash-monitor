package com.monitorveicular.hondash.screens

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.monitorveicular.hondash.AppRoot
import com.monitorveicular.hondash.Tab
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.RecordingState
import com.monitorveicular.hondash.data.SessionStore
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.domain.SessionCsv
import com.monitorveicular.hondash.domain.SessionSummary
import com.monitorveicular.hondash.domain.StatsAccumulator
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.source.DtcDictionary
import com.monitorveicular.hondash.source.SimulatorEngine
import com.monitorveicular.hondash.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import java.io.File
import java.nio.file.Files

/**
 * Renderiza as telas reais do app (Compose via layoutlib) com dados do simulador.
 * Rode: ./gradlew recordPaparazziDebug  -> imagens em app/src/test/snapshots/images
 */
internal val fakeRegistryOwner = object : androidx.activity.result.ActivityResultRegistryOwner {
    override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I,
            options: androidx.core.app.ActivityOptionsCompat?) {}
    }
}

@androidx.compose.runtime.Composable
internal fun Wrap(content: @androidx.compose.runtime.Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.activity.compose.LocalActivityResultRegistryOwner provides fakeRegistryOwner,
    ) { AppTheme(content) }
}

open class ScreenshotsTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = deviceConfig(), maxPercentDifference = 1.0)
    open fun deviceConfig() = DeviceConfig.PIXEL_6

    protected val start = 1_764_350_000_000L

    protected fun simulate(n: Int, seed: Long = 7): List<TelemetrySample> {
        val sim = SimulatorEngine(seed)
        return (0 until n).map { sim.step(100, start + it * 100L) }
    }

    protected fun repo(samples: List<TelemetrySample>, sessionsDir: File = Files.createTempDirectory("s").toFile()): Pair<TelemetryRepository, SettingsStore> {
        val store = SettingsStore(null, AppSettings(backgroundMode = false))
        val repo = TelemetryRepository(paparazzi.context, store, SessionStore(sessionsDir))
        Thread.sleep(150)
        repo.setConnectionForPreview(ConnectionState.Connected("Hondash OBD • ECU OBD1"))
        samples.forEach { repo.process(it) }
        return repo to store
    }

    /** Pega um trecho que termina em aceleração forte (para o painel ficar interessante). */
    protected fun dashboardData(): List<TelemetrySample> {
        val all = simulate(9000)
        val idx = all.indices.drop(1200).firstOrNull { all[it][Channel.RPM]!! in 6200f..6900f && all[it].has(Flag.VTEC) } ?: all.lastIndex
        return all.subList(0, idx + 1)
    }

    @Test fun analises() {
        val data = simulate(3000)
        paparazzi.snapshot { Wrap {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.background(com.monitorveicular.hondash.ui.theme.AppColors.Background)
                .padding(16.dp)) { com.monitorveicular.hondash.ui.components.EngineAnalyses(data.drop(600)) }
        } }
    }

    @Test fun painel() {
        val (r, s) = repo(dashboardData())
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.PAINEL) } }
    }

    @Test fun graficos() {
        val (r, s) = repo(dashboardData())
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.GRAFICOS) } }
    }

    protected fun sessionsDir(): File {
        val dir = Files.createTempDirectory("sessions").toFile()
        val store = SessionStore(dir)
        listOf(Triple("20261128_183000", 18000, "Volta na serra"), Triple("20261127_210500", 9000, "Sessão 27/11 21:05"),
            Triple("20261125_074000", 6000, "Trajeto trabalho")).forEachIndexed { i, (id, n, name) ->
            val data = simulate(n, seed = 100L + i)
            val acc = StatsAccumulator(); data.forEach(acc::add)
            store.openWriter(id).use { w -> data.forEach { SessionCsv.write(w, it, data.first().timestampMs) } }
            store.saveSummary(SessionSummary(id, name, if (i == 1) "OBD-II ELM327 (Bluetooth)" else "HonDash (Wi-Fi)",
                start - i * 86_400_000L, acc.durationMs, data.size, acc.distanceKm, acc.vtecMs, acc.best0to100Ms ?: 7400L,
                alerts = listOf(2, 0, 1)[i], stats = acc.stats()))
        }
        return dir
    }

    @Test fun sessoes() {
        val (r, s) = repo(dashboardData(), sessionsDir())
        r.setRecordingForPreview(RecordingState("x", System.currentTimeMillis() - 754_000, 7540))
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.SESSOES) } }
    }

    @Test fun sessaoDetalhe() {
        val (r, s) = repo(dashboardData(), sessionsDir())
        r.sessions.load("20261128_183000")
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.SESSOES, initialSession = "20261128_183000") } }
    }

    @Test fun diagnostico() {
        val (r, s) = repo(dashboardData())
        r.previewSupportsDtc = true
        r.setDtcsForPreview(com.monitorveicular.hondash.source.HondaDlcProtocol.decodeDtcs(
            mapOf(0x40 to IntArray(16).also { it[0] = 0x01; it[10] = 0x10 })))
        listOf("Fonte: Hondash scanner (Bluetooth)", "Conectando por SPP seguro…", "Bluetooth conectado (SPP seguro)", "ECU respondendo").forEach(r::log)
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.DIAGNOSTICO) } }
    }

    @Test fun ajustes() {
        val (r, s) = repo(emptyList())
        s.update { it.copy(source = com.monitorveicular.hondash.model.SourceType.HONDASH_BT) }
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.AJUSTES) } }
    }
}

/** Ferramentas (só retrato). */
class ToolsScreenshotsTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 1.0)

    private fun setup(): Triple<TelemetryRepository, SettingsStore, com.monitorveicular.hondash.data.ToolsData> {
        val store = SettingsStore(null, AppSettings(backgroundMode = false))
        val repo = TelemetryRepository(paparazzi.context, store, SessionStore(Files.createTempDirectory("s").toFile()))
        Thread.sleep(150)
        repo.setConnectionForPreview(ConnectionState.Connected("Hondash OBD • ECU OBD1"))
        val tools = com.monitorveicular.hondash.data.ToolsData(null)
        val day = 86_400_000L; val now = 1_765_500_000_000L
        tools.fuel.set(listOf(
            com.monitorveicular.hondash.domain.FuelEntry(1, now - 40 * day, 152_310.0, 38.2, 6.19),
            com.monitorveicular.hondash.domain.FuelEntry(2, now - 26 * day, 152_742.0, 36.9, 6.29, note = "Shell Av. Brasil"),
            com.monitorveicular.hondash.domain.FuelEntry(3, now - 12 * day, 153_160.0, 40.1, 4.19, com.monitorveicular.hondash.domain.FuelType.ETANOL),
            com.monitorveicular.hondash.domain.FuelEntry(4, now - 2 * day, 153_480.0, 37.5, 4.15, com.monitorveicular.hondash.domain.FuelType.ETANOL),
        ))
        tools.performance.set(listOf(
            com.monitorveicular.hondash.domain.PerfResult(com.monitorveicular.hondash.domain.PerfTest.ZERO_100, now - day, 8_740, 131.0, 100f, 7_350f),
            com.monitorveicular.hondash.domain.PerfResult(com.monitorveicular.hondash.domain.PerfTest.ROLL_60_100, now - 2 * day, 5_120, 113.0, 100f, 6_900f),
            com.monitorveicular.hondash.domain.PerfResult(com.monitorveicular.hondash.domain.PerfTest.QUARTER_MILE, now - 3 * day, 16_480, 402.3, 138f, 7_800f),
        ))
        return Triple(repo, store, tools)
    }

    @Test fun ferramentas() {
        val (r, s, t) = setup()
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.FERRAMENTAS, tools = t) } }
    }

    @Test fun combustivel() {
        val (r, s, t) = setup()
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.FERRAMENTAS, initialTool = com.monitorveicular.hondash.ui.screens.tools.Tool.COMBUSTIVEL, tools = t) } }
    }

    @Test fun medicoes() {
        val (r, s, t) = setup()
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.FERRAMENTAS, initialTool = com.monitorveicular.hondash.ui.screens.tools.Tool.MEDICOES, tools = t) } }
    }

    @Test fun personalizarPainel() {
        val (r, s, t) = setup()
        paparazzi.snapshot { Wrap { AppRoot(r, s, Tab.FERRAMENTAS, initialTool = com.monitorveicular.hondash.ui.screens.tools.Tool.PAINEL, tools = t) } }
    }
}

/** Mesmas telas com o celular deitado. */
class LandscapeScreenshotsTest : ScreenshotsTest() {
    override fun deviceConfig() = DeviceConfig.PIXEL_6.copy(
        orientation = com.android.resources.ScreenOrientation.LANDSCAPE, screenWidth = 2400, screenHeight = 1080)
}
