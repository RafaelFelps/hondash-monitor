package com.monitorveicular.hondash

import android.app.Application
import com.monitorveicular.hondash.data.SessionStore
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import java.io.File

class App : Application() {
    lateinit var settings: SettingsStore; private set
    lateinit var repo: TelemetryRepository; private set
    lateinit var tools: com.monitorveicular.hondash.data.ToolsData; private set
    lateinit var parking: ParkingTracker; private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        tools = com.monitorveicular.hondash.data.ToolsData(File(filesDir, "tools"))
        val sessionsDir = File(getExternalFilesDir(null) ?: filesDir, "sessions")
        // Migra gravações antigas da memória interna para a pasta acessível por cabo/adb.
        File(filesDir, "sessions").listFiles()?.forEach { f ->
            runCatching { f.copyTo(File(sessionsDir.apply { mkdirs() }, f.name), overwrite = false); f.delete() }
        }
        repo = TelemetryRepository(this, settings, SessionStore(sessionsDir),
            com.monitorveicular.hondash.data.DtcHistoryStore(File(filesDir, "dtc_history.json")))
        AlertNotifier(this, repo, settings).start()
        parking = ParkingTracker(this, repo, settings, tools.parking).also { it.start() }
    }
}
