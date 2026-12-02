package com.monitorveicular.hondash.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.domain.SessionSummary
import com.monitorveicular.hondash.domain.SessionAlerts
import com.monitorveicular.hondash.domain.AlertRule
import com.monitorveicular.hondash.domain.sessionAlerts
import com.monitorveicular.hondash.domain.worstText
import com.monitorveicular.hondash.domain.formatAlertDuration
import com.monitorveicular.hondash.export.ReportExporter
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.ui.components.ChartCard
import com.monitorveicular.hondash.ui.components.LineChart
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono
import com.monitorveicular.hondash.domain.downsample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))

@Composable
fun SessionsScreen(repo: TelemetryRepository, settings: AppSettings, onOpen: (String) -> Unit) {
    val sessions by repo.sessions.sessions.collectAsStateWithLifecycle()
    val rec by repo.recording.collectAsStateWithLifecycle()
    val conn by repo.connection.collectAsStateWithLifecycle()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Section("Gravação") {
                Spacer(Modifier.height(8.dp))
                val r = rec
                if (r != null) {
                    val secs = (System.currentTimeMillis() - r.startMs) / 1000
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(AppColors.Red))
                        Text("  Gravando", color = AppColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("   %02d:%02d".format(secs / 60, secs % 60), color = AppColors.Text, fontFamily = Mono, fontWeight = FontWeight.Bold)
                        Text("   ${r.samples} amostras", color = AppColors.Muted, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { repo.stopRecording() }, colors = ButtonDefaults.buttonColors(containerColor = AppColors.SurfaceHigh)) {
                        Icon(Icons.Filled.Stop, null); Text("  Parar e salvar")
                    }
                } else {
                    Text("Grave o percurso para ver gráficos completos, mín/máx e exportar relatório.", color = AppColors.Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { repo.startRecording() }, enabled = conn is ConnectionState.Connected) {
                        Icon(Icons.Filled.FiberManualRecord, null); Text("  Iniciar gravação")
                    }
                }
            }
        }
        if (sessions.isEmpty()) item {
            Text("Nenhuma sessão gravada ainda.", color = AppColors.Muted, modifier = Modifier.padding(8.dp))
        }
        items(sessions, key = { it.id }) { s -> SessionRow(s, settings) { onOpen(s.id) } }
    }
}

@Composable
private fun SessionRow(s: SessionSummary, settings: AppSettings, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.Surface).clickable(onClick = onClick).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.name, fontWeight = FontWeight.SemiBold, color = AppColors.Text, modifier = Modifier.weight(1f))
            if (s.alerts > 0) Text("${s.alerts} alerta${if (s.alerts > 1) "s" else ""}", color = AppColors.Amber, fontSize = 12.sp)
        }
        Text("${dateFmt.format(Date(s.startMs))}  •  ${s.source}", color = AppColors.Muted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        val u = settings.units
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("Duração", ReportExporter.formatDuration(s.durationMs), Modifier.weight(1f))
            StatBox("Distância", "%.1f %s".format(if (u.mph) s.distanceKm * 0.621371 else s.distanceKm, if (u.mph) "mi" else "km"), Modifier.weight(1f))
            StatBox("Vel. máx.", u.format(Channel.VSS, s.stats[Channel.VSS]?.max), Modifier.weight(1f))
        }
    }
}

@Composable
fun SessionDetailScreen(repo: TelemetryRepository, settings: AppSettings, id: String, onBack: () -> Unit) {
    val sessions by repo.sessions.sessions.collectAsStateWithLifecycle()
    val summary = sessions.find { it.id == id }
    var samples by remember(id) { mutableStateOf(repo.sessions.cached(id)) }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) { if (samples == null) samples = withContext(Dispatchers.IO) { repo.sessions.load(id) } }
    if (summary == null) { onBack(); return }
    val u = settings.units

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
                Column(Modifier.weight(1f)) {
                    Text(summary.name, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = AppColors.Text)
                    Text(dateFmt.format(Date(summary.startMs)) + "  •  " + summary.source, fontSize = 12.sp, color = AppColors.Muted)
                }
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Excluir", tint = AppColors.Muted) }
            }
        }
        item {
            val alerts = remember(summary, samples) { sessionAlerts(summary, samples, settings.alertRules) }
            AlertSummarySection(summary, alerts, settings.alertRules)
        }
        item {
            val boxes = listOf(
                "Duração" to ReportExporter.formatDuration(summary.durationMs),
                "Distância" to "%.1f %s".format(if (u.mph) summary.distanceKm * 0.621371 else summary.distanceKm, if (u.mph) "mi" else "km"),
                "0-100 km/h" to (summary.best0to100Ms?.let { "%.1f s".format(it / 1000f) } ?: "--"),
                "Rotação máx." to "${summary.stats[Channel.RPM]?.max?.toInt() ?: "--"}",
                "Vel. máx. (${u.unit(Channel.VSS)})" to u.format(Channel.VSS, summary.stats[Channel.VSS]?.max),
                "Tempo VTEC" to ReportExporter.formatDuration(summary.vtecMs),
            )
            boxes.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (k, v) -> StatBox(k, v, Modifier.weight(1f)) }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    val data = samples ?: return@Button
                    scope.launch(Dispatchers.IO) { ReportExporter.sharePdf(context, summary, data, u, settings.alertRules) }
                }, enabled = samples != null, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("Relatório PDF")
                }
                OutlinedButton(onClick = {
                    scope.launch(Dispatchers.IO) { ReportExporter.shareCsv(context, repo.sessions.csvFile(id), summary) }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.TableChart, null); Spacer(Modifier.width(6.dp)); Text("Dados CSV")
                }
            }
        }
        item {
            Section("Mín / Média / Máx") {
                Spacer(Modifier.height(6.dp))
                Channel.entries.filter { it != Channel.GEAR && summary.stats[it] != null }.forEach { c ->
                    val st = summary.stats.getValue(c)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(c.label, color = AppColors.Text, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1.5f))
                        Text(u.unit(c), color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.weight(0.7f))
                        listOf(st.min, st.avg, st.max).forEach {
                            Text(u.format(c, it), fontFamily = Mono, fontSize = 13.sp, color = AppColors.Text, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        val data = samples
        if (data != null && data.size > 20) item {
            Text("Análises", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = AppColors.Text, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            com.monitorveicular.hondash.ui.components.EngineAnalyses(data,
                if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600) 2 else 1)
        }
        if (data == null) item { Text("Carregando dados…", color = AppColors.Muted) }
        else if (data.size > 1) {
            val t0 = data.first().timestampMs; val t1 = data.last().timestampMs
            items(listOf(Channel.RPM, Channel.VSS, Channel.ECT, Channel.MAP, Channel.TPS, Channel.O2V, Channel.IGN, Channel.BAT, Channel.AFR).filter { c -> summary.stats[c] != null }) { c ->
                val pts = downsample(data.mapNotNull { s -> s[c]?.let { s.timestampMs to u.convert(c, it) } }, 500)
                val st = summary.stats.getValue(c)
                ChartCard(c.label, u.unit(c), u.format(c, st.avg) + " méd", u.format(c, st.min), u.format(c, st.max), channelColor(c)) {
                    LineChart(pts, t0, t1, u.convert(c, st.min), u.convert(c, st.max).let { if (it == u.convert(c, st.min)) it + 1 else it }, channelColor(c), height = 110.dp)
                }
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Excluir sessão?") },
        text = { Text("Os dados desta sessão serão apagados do celular.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; repo.sessions.delete(id); onBack() }) { Text("Excluir", color = AppColors.Red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
}


private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR"))

@Composable
private fun AlertSummarySection(summary: SessionSummary, alerts: SessionAlerts?, rules: List<AlertRule>) {
    val n = when {
        alerts == null -> summary.alerts
        alerts.reconstructed -> maxOf(alerts.recordedCount, alerts.events.distinctBy { it.id }.size + alerts.discarded.size)
        else -> alerts.events.size
    }
    Section(if (n == 0) "Alertas" else "Alertas ($n)") {
        Spacer(Modifier.height(6.dp))
        when {
            alerts == null -> Text("Carregando alertas…", color = AppColors.Muted, fontSize = 13.sp)
            alerts.events.isEmpty() && alerts.discarded.isNotEmpty() -> DiscardedAlerts(alerts)
            alerts.events.isEmpty() -> Text(
                if (alerts.reconstructed && alerts.recordedCount > 0)
                    "Na gravação foram contados ${alerts.recordedCount} alerta(s), mas com as leituras corrigidas nenhum se confirma (eram leituras erradas de versões anteriores)."
                else "Nenhum alerta nesta sessão.",
                color = AppColors.Green, fontSize = 13.sp)
            else -> {
                // Resumo: uma linha por tipo de alerta, na ordem em que apareceram.
                alerts.events.groupBy { it.id }.values.forEach { g ->
                    val e = g.first()
                    val worst = g.mapNotNull { it.worstValue }.let { vs ->
                        val above = rules.find { it.id == e.id }?.above ?: true
                        if (vs.isEmpty()) null else if (above) vs.max() else vs.min()
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                        Text(timeFmt.format(Date(e.startMs)), fontFamily = Mono, fontSize = 13.sp, color = AppColors.Muted,
                            modifier = Modifier.width(72.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.message + if (g.size > 1) "  (${g.size}×)" else "", fontSize = 13.sp,
                                color = if (e.critical) AppColors.Red else AppColors.Amber, fontWeight = FontWeight.SemiBold)
                            val details = listOfNotNull(
                                e.copy(worstValue = worst).worstText(rules)?.let { "pior valor $it" },
                                "total " + formatAlertDuration(g.sumOf { it.endMs - it.startMs }),
                                if (g.size > 1) "primeiro aos " + formatAlertDuration(e.startMs - summary.startMs)
                                else "aos " + formatAlertDuration(e.startMs - summary.startMs) + " da sessão",
                            )
                            Text(details.joinToString("  •  "), fontSize = 12.sp, color = AppColors.Muted)
                        }
                    }
                }
                if (alerts.events.size > alerts.events.distinctBy { it.id }.size) {
                    var all by remember { mutableStateOf(false) }
                    androidx.compose.material3.TextButton(onClick = { all = !all }) {
                        Text(if (all) "Ocultar lista completa" else "Ver todos os ${alerts.events.size} alertas em ordem")
                    }
                    if (all) alerts.events.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(timeFmt.format(Date(e.startMs)), fontFamily = Mono, fontSize = 12.sp, color = AppColors.Muted, modifier = Modifier.width(72.dp))
                            Text(listOfNotNull(e.message, e.worstText(rules)).joinToString("  •  "), fontSize = 12.sp, color = AppColors.Text, modifier = Modifier.weight(1f))
                        }
                    }
                }
                DiscardedAlerts(alerts)
            }
        }
    }
}


@Composable
private fun DiscardedAlerts(alerts: SessionAlerts) {
    alerts.discarded.forEach { (e, reason) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
            Text(timeFmt.format(Date(e.startMs)), fontFamily = Mono, fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.width(72.dp))
            Column(Modifier.weight(1f)) {
                Text(e.message, fontSize = 13.sp, color = AppColors.Muted, fontWeight = FontWeight.SemiBold,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                Text("Descartado: $reason. Não era um problema no carro.", fontSize = 12.sp, color = AppColors.Muted)
            }
        }
    }
    if (alerts.reconstructed) Text(
        "Sessão gravada antes da 1.0.4: alertas reconstruídos a partir dos dados, com as regras atuais.",
        fontSize = 11.sp, color = AppColors.Muted, modifier = Modifier.padding(top = 4.dp))
}
