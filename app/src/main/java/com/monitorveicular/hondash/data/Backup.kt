package com.monitorveicular.hondash.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupManifest(val app: String = APP_ID, val version: String = "", val createdMs: Long = 0, val sessions: Int = 0) {
    companion object { const val APP_ID = "monitor-hondash" }
}

data class ImportResult(val settings: Boolean, val tools: Int, val dtcHistory: Boolean, val sessions: Int)

/**
 * Backup completo em .zip: configurações, combustível, estacionamento, medições,
 * histórico de códigos e (opcional) as sessões gravadas.
 */
class Backup(
    private val settings: SettingsStore,
    private val tools: ToolsData,
    private val dtcFile: File?,
    private val sessionsDir: File?,
    private val version: String = "",
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun export(out: OutputStream, includeSessions: Boolean, now: Long = System.currentTimeMillis()) {
        val sessionFiles = if (includeSessions) sessionsDir?.listFiles { f -> f.extension == "csv" || f.extension == "json" }.orEmpty().toList() else emptyList()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
            put(MANIFEST, json.encodeToString(BackupManifest.serializer(),
                BackupManifest(version = version, createdMs = now, sessions = sessionFiles.count { it.extension == "json" })).toByteArray())
            put(SETTINGS, settings.exportJson().toByteArray())
            tools.files.filter { it.exists() }.forEach { put("tools/${it.name}", it.readBytes()) }
            dtcFile?.takeIf { it.exists() }?.let { put(DTC, it.readBytes()) }
            sessionFiles.forEach { f -> zip.putNextEntry(ZipEntry("sessions/${f.name}")); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
        }
    }

    /** Restaura um backup. Configurações e dados das ferramentas são substituídos; sessões são somadas às existentes. */
    fun import(input: InputStream): ImportResult {
        var manifestOk = false
        var settingsOk = false; var toolsCount = 0; var dtcOk = false; var sessions = 0
        val toolNames = tools.files.map { it.name }.toSet()
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.isDirectory) continue
                val name = e.name
                // O manifesto vem primeiro: nada é restaurado de um arquivo que não seja backup do app.
                if (!manifestOk && name != MANIFEST) break
                when {
                    name == MANIFEST -> {
                        val m = runCatching { json.decodeFromString(BackupManifest.serializer(), zip.readBytes().decodeToString()) }.getOrNull()
                        manifestOk = m?.app == BackupManifest.APP_ID
                    }
                    name == SETTINGS -> { settingsOk = settings.importJson(zip.readBytes().decodeToString()) }
                    name.startsWith("tools/") -> {
                        val n = name.removePrefix("tools/")
                        if (n in toolNames && tools.dir != null) { File(tools.dir.apply { mkdirs() }, n).writeBytes(zip.readBytes()); toolsCount++ }
                    }
                    name == DTC -> dtcFile?.let { it.parentFile?.mkdirs(); it.writeBytes(zip.readBytes()); dtcOk = true }
                    name.startsWith("sessions/") -> {
                        val n = name.removePrefix("sessions/")
                        if (safeName(n) && sessionsDir != null) {
                            val target = File(sessionsDir.apply { mkdirs() }, n)
                            if (!target.exists()) { target.outputStream().use { zip.copyTo(it) }; if (n.endsWith(".json")) sessions++ }
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        if (!manifestOk) throw IllegalArgumentException("Este arquivo não é um backup do Monitor Hondash")
        tools.reloadAll()
        return ImportResult(settingsOk, toolsCount, dtcOk, sessions)
    }

    companion object {
        const val MANIFEST = "manifest.json"
        const val SETTINGS = "settings.json"
        const val DTC = "dtc_history.json"

        /** Só aceita nomes simples (sem pastas), evitando escrever fora da pasta das sessões. */
        fun safeName(n: String) = n.matches(Regex("""[A-Za-z0-9_\-]+\.(csv|json)"""))
    }
}
