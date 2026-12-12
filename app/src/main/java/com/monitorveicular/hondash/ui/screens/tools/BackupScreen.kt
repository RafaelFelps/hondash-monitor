package com.monitorveicular.hondash.ui.screens.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monitorveicular.hondash.data.Backup
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.ui.screens.Section
import com.monitorveicular.hondash.ui.screens.SettingToggle
import com.monitorveicular.hondash.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupScreen(backup: Backup?, repo: TelemetryRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var includeSessions by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null || backup == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            msg = runCatching {
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)!!.use { backup.export(it, includeSessions) } }
            }.fold({ "Backup salvo." to true }, { "Falha ao salvar: ${it.message}" to false })
            busy = false
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pendingImport = uri }

    Column(Modifier.fillMaxSize()) {
        ToolHeader("Backup e dados", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Section("Exportar") {
                    Text("Gera um arquivo .zip com as configurações (alarmes, calibração, painel), abastecimentos, locais de estacionamento, " +
                        "medições e histórico de códigos. Guarde no Drive ou mande para outro celular.",
                        color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                    SettingToggle("Incluir as gravações das sessões", includeSessions) { includeSessions = it }
                    Button(enabled = backup != null && !busy, onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        exportLauncher.launch("monitor-hondash-backup-$stamp.zip")
                    }) { Icon(Icons.Filled.FileDownload, null); Spacer(Modifier.width(6.dp)); Text("Exportar backup") }
                }
            }
            item {
                Section("Importar") {
                    Text("Restaura um backup. Configurações e registros atuais são substituídos; sessões do backup são somadas às que já estão no celular.",
                        color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                    OutlinedButton(enabled = backup != null && !busy, onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }) {
                        Icon(Icons.Filled.FileUpload, null); Spacer(Modifier.width(6.dp)); Text("Importar backup")
                    }
                }
            }
            item {
                if (busy) CircularProgressIndicator(Modifier.width(28.dp).height(28.dp))
                msg?.let { (text, ok) -> Text(text, color = if (ok) AppColors.Green else AppColors.Red) }
            }
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(onDismissRequest = { pendingImport = null }, containerColor = AppColors.Surface,
            title = { Text("Importar backup?") },
            text = { Text("As configurações, abastecimentos, locais, medições e histórico de códigos atuais serão substituídos pelos do arquivo.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        busy = true
                        msg = runCatching {
                            withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)!!.use { backup!!.import(it) } }
                        }.fold({ r ->
                            repo.dtcHistory.reload(); repo.sessions.refresh()
                            ("Backup restaurado: " + listOfNotNull(
                                "configurações".takeIf { r.settings }, "${r.tools} registro(s)".takeIf { r.tools > 0 },
                                "histórico de códigos".takeIf { r.dtcHistory }, "${r.sessions} sessão(ões) nova(s)".takeIf { r.sessions > 0 },
                            ).joinToString(", ")) to true
                        }, { (it.message ?: "Falha ao importar") to false })
                        busy = false
                    }
                }) { Text("Importar") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancelar") } })
    }
}
