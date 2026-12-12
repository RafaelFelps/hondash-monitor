package com.monitorveicular.hondash.ui.screens.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.monitorveicular.hondash.data.ToolsData
import com.monitorveicular.hondash.domain.PerfResult
import com.monitorveicular.hondash.domain.PerfTest
import com.monitorveicular.hondash.domain.PerformanceRun
import com.monitorveicular.hondash.domain.TripMeter
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.ui.screens.Section
import com.monitorveicular.hondash.ui.screens.StatBox
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono
import kotlinx.coroutines.flow.filterNotNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun secs(ms: Long) = "%.2f s".format(ms / 1000.0)

@Composable
fun MeasurementsScreen(repo: TelemetryRepository, settings: AppSettings, tools: ToolsData, onBack: () -> Unit) {
    val results by tools.performance.value.collectAsStateWithLifecycle()
    val sample by repo.latest.collectAsStateWithLifecycle()
    var test by remember { mutableStateOf(PerfTest.ZERO_100) }
    var run by remember { mutableStateOf<PerformanceRun?>(null) }
    val trip = remember { TripMeter() }
    var tick by remember { mutableIntStateOf(0) }
    val u = settings.units

    // Alimenta a medição e o trajeto com cada amostra nova
    LaunchedEffect(Unit) {
        repo.latest.filterNotNull().collect { s ->
            trip.feed(s)
            run?.let { r ->
                val before = r.state
                r.feed(s)
                if (r.state == PerformanceRun.State.DONE && before != PerformanceRun.State.DONE) {
                    r.result?.let { res -> tools.performance.update { (listOf(res) + it).take(200) } }
                }
            }
            tick++
        }
    }
    @Suppress("UNUSED_EXPRESSION") tick
    val best = remember(results) { PerformanceRun.best(results) }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")) }

    Column(Modifier.fillMaxSize()) {
        ToolHeader("Medições", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Section("Desempenho") {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PerfTest.entries.forEach { t ->
                            FilterChip(test == t, { test = t; run = null }, { Text(t.label, fontSize = 12.sp) })
                        }
                    }
                    val r = run
                    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(AppColors.SurfaceHigh).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        val color = when (r?.state) {
                            PerformanceRun.State.ARMED -> AppColors.Green
                            PerformanceRun.State.RUNNING -> AppColors.Amber
                            PerformanceRun.State.DONE -> AppColors.Blue
                            PerformanceRun.State.FAILED -> AppColors.Red
                            else -> AppColors.Muted
                        }
                        Text(r?.instruction ?: "Toque em Iniciar", color = color, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(secs(r?.elapsedMs ?: 0), fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 54.sp, color = AppColors.Text)
                        Text("${u.format(Channel.VSS, sample?.get(Channel.VSS))} ${u.unit(Channel.VSS)}  •  ${"%.0f".format(r?.distanceM ?: 0.0)} m",
                            fontFamily = Mono, color = AppColors.Muted)
                        r?.result?.let { res ->
                            Text(resultLine(res), color = AppColors.Text, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                            best[res.test]?.takeIf { it.timeMs == res.timeMs }?.let {
                                Text("Novo recorde!", color = AppColors.Green, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                        Button(onClick = { run = PerformanceRun(test) }) { Text(if (run == null) "Iniciar" else "Reiniciar") }
                        if (run != null) OutlinedButton(onClick = { run = null }) { Text("Cancelar") }
                    }
                    Text("Use só em local seguro e permitido. A precisão depende da leitura da velocidade da ECU (1 km/h) e da frequência de leitura.",
                        color = AppColors.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            item {
                Section("Trajeto") {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatBox("Distância", "%.2f km".format(trip.distanceM / 1000), Modifier.weight(1f))
                        StatBox("Tempo", formatClock(trip.timeMs), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatBox("Média", "%.0f km/h".format(trip.avgSpeed), Modifier.weight(1f))
                        StatBox("Máxima", "%.0f km/h".format(trip.maxSpeed), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Button(onClick = { if (trip.running) trip.stop() else trip.start(); tick++ }) { Text(if (trip.running) "Pausar" else "Iniciar") }
                        OutlinedButton(onClick = { trip.reset(); tick++ }) { Text("Zerar") }
                    }
                }
            }
            if (best.isNotEmpty()) item {
                Section("Recordes") {
                    PerfTest.entries.mapNotNull { best[it] }.forEach { b ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(b.test.label, color = AppColors.Text, modifier = Modifier.weight(1f))
                            Text(secs(b.timeMs), fontFamily = Mono, color = AppColors.Green, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (results.isNotEmpty()) item { Text("HISTÓRICO", fontSize = 11.sp, color = AppColors.Muted, fontWeight = FontWeight.SemiBold) }
            items(results.take(50)) { res ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Surface).padding(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(res.test.label, color = AppColors.Text)
                        Text(fmt.format(Date(res.dateMs)) + " • " + resultLine(res), color = AppColors.Muted, fontSize = 12.sp)
                    }
                    Text(secs(res.timeMs), fontFamily = Mono, color = AppColors.Text, fontWeight = FontWeight.Bold)
                }
            }
            if (results.isNotEmpty()) item {
                TextButton(onClick = { tools.performance.set(emptyList()) }) { Text("Limpar histórico", color = AppColors.Muted) }
            }
        }
    }
}

private fun resultLine(r: PerfResult): String = buildString {
    append("%.0f m".format(r.distanceM))
    if (r.test.distanceM != null) append(" • saiu a %.0f km/h".format(r.speedKmh))
    r.maxRpm?.let { append(" • máx %.0f rpm".format(it)) }
}

private fun formatClock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
}
