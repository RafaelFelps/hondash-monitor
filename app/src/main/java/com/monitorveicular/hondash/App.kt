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
    lateinit var backup: com.monitorveicular.hondash.data.Backup; private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        tools = com.monitorveicular.hondash.data.ToolsData(File(filesDir, "tools"))
        val sessionsDir = File(getExternalFilesDir(null) ?: filesDir, "sessions")
        // Migra gravações antigas da memória interna para a pasta acessível por cabo/adb.
        File(filesDir, "sessions").listFiles()?.forEach { f ->
            runCatching { f.copyTo(File(sessionsDir.apply { mkdirs() }, f.name), overwrite = false); f.delete() }
        }
        val dtcFile = File(filesDir, "dtc_history.json")
        repo = TelemetryRepository(this, settings, SessionStore(sessionsDir), com.monitorveicular.hondash.data.DtcHistoryStore(dtcFile))
        backup = com.monitorveicular.hondash.data.Backup(settings, tools, dtcFile, sessionsDir, BuildConfig.VERSION_NAME)
        AlertNotifier(this, repo, settings).start()
        parking = ParkingTracker(this, repo, settings, tools.parking).also { it.start() }
    }
}
