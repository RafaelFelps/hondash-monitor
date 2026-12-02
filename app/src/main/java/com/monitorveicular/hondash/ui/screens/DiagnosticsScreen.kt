package com.monitorveicular.hondash.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono
import kotlinx.coroutines.launch

@Composable
fun DiagnosticsScreen(repo: TelemetryRepository, settings: AppSettings) {
    val dtcs by repo.lastDtcs.collectAsStateWithLifecycle()
    val sample by repo.latest.collectAsStateWithLifecycle()
    val stats by repo.liveStats.collectAsStateWithLifecycle()
    val commLog by repo.commLog.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val u = settings.units

    fun read() = scope.launch {
        busy = true; error = null
        repo.readDtcs().onFailure { error = it.message }
        busy = false
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Section("Códigos de falha (DTC)") {
                Spacer(Modifier.height(8.dp))
                val mil = sample?.has(Flag.MIL) == true
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Luz de injeção: ", color = AppColors.Muted, fontSize = 13.sp)
                    Text(if (sample == null) "sem dados" else if (mil) "ACESA" else "apagada",
                        color = if (mil) AppColors.Amber else AppColors.Green, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                if (!repo.supportsDtc && sample != null) {
                    Text("Esta fonte informa só o estado da luz de injeção.",
                        color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { read() }, enabled = !busy) {
                        Icon(Icons.Filled.Search, null); Spacer(Modifier.width(6.dp)); Text("Ler códigos")
                    }
                    OutlinedButton(onClick = { confirmClear = true }, enabled = !busy && !dtcs.isNullOrEmpty()) {
                        Icon(Icons.Filled.DeleteSweep, null); Spacer(Modifier.width(6.dp)); Text("Apagar")
                    }
                    if (busy) CircularProgressIndicator(Modifier.padding(start = 4.dp).width(24.dp).height(24.dp), strokeWidth = 2.dp)
                }
                error?.let { Text(it, color = AppColors.Red, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        val list = dtcs
        if (list != null && list.isEmpty()) item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.Green.copy(alpha = 0.12f)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, null, tint = AppColors.Green)
                Text("  Nenhum código de falha registrado.", color = AppColors.Text)
            }
        }
        if (list != null) items(list) { DtcRow(it) }

        item {
            Section("Mín / Máx ao vivo") {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Desde a conexão", color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { repo.resetLiveStats() }) { Icon(Icons.Filled.Refresh, null); Text(" Zerar") }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("Canal", color = AppColors.Muted, fontSize = 11.sp, modifier = Modifier.weight(2.2f))
                    listOf("mín", "atual", "máx").forEach { Text(it, color = AppColors.Muted, fontSize = 11.sp, modifier = Modifier.weight(1f)) }
                }
                Channel.entries.filter { it != Channel.GEAR && stats[it] != null }.forEach { c ->
                    val st = stats.getValue(c)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(c.label, color = AppColors.Text, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1.5f))
                        Text(u.unit(c), color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.weight(0.7f))
                        listOf(st.min, sample?.get(c), st.max).forEach {
                            Text(u.format(c, it), fontFamily = Mono, fontSize = 13.sp, color = AppColors.Text, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (stats.isEmpty()) Text("Conecte-se para ver os valores.", color = AppColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Section("Log de comunicação") {
                Spacer(Modifier.height(6.dp))
                if (commLog.isEmpty()) Text("Toque em Conectar para ver a conversa com o scanner.", color = AppColors.Muted, fontSize = 12.sp)
                commLog.takeLast(40).asReversed().forEach {
                    Text(it, fontFamily = Mono, fontSize = 11.sp, color = AppColors.Muted, modifier = Modifier.padding(vertical = 1.dp))
                }
            }
        }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Apagar códigos de falha?") },
        text = { Text("A luz de injeção será apagada. Em ECUs Honda isso também zera os aprendizados (marcha lenta e correção de combustível), que se refazem rodando. Se o defeito continuar, o código volta.") },
        confirmButton = {
            TextButton(onClick = {
                confirmClear = false
                scope.launch { busy = true; repo.clearDtcs().onFailure { error = it.message }; busy = false }
            }) { Text("Apagar", color = AppColors.Red) }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun DtcRow(d: Dtc) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(d.code, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (d.pending) AppColors.Amber else AppColors.Red)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(d.description, color = AppColors.Text, fontSize = 14.sp)
            Text(if (d.pending) "Pendente" else "Confirmado", color = AppColors.Muted, fontSize = 12.sp)
        }
    }
}
