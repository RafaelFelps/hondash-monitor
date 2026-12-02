package com.monitorveicular.hondash

import android.app.Application
import com.monitorveicular.hondash.data.SessionStore
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import java.io.File

class App : Application() {
    lateinit var settings: SettingsStore; private set
    lateinit var repo: TelemetryRepository; private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        val sessionsDir = File(getExternalFilesDir(null) ?: filesDir, "sessions")
        // Migra gravações antigas da memória interna para a pasta acessível por cabo/adb.
        File(filesDir, "sessions").listFiles()?.forEach { f ->
            runCatching { f.copyTo(File(sessionsDir.apply { mkdirs() }, f.name), overwrite = false); f.delete() }
        }
        repo = TelemetryRepository(this, settings, SessionStore(sessionsDir))
        AlertNotifier(this, repo, settings).start()
    }
}
