package com.monitorveicular.hondash.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.ui.components.ChartCard
import com.monitorveicular.hondash.ui.components.EngineAnalyses
import com.monitorveicular.hondash.ui.components.LineChart
import com.monitorveicular.hondash.ui.theme.AppColors

fun channelColor(c: Channel) = AppColors.series[Channel.chartable.indexOf(c).coerceAtLeast(0) % AppColors.series.size]

private val defaultCharts = listOf(Channel.RPM, Channel.VSS, Channel.ECT, Channel.MAP, Channel.TPS, Channel.O2V, Channel.IGN, Channel.BAT)

@Composable
fun ChartsScreen(repo: TelemetryRepository, settings: AppSettings, store: SettingsStore) {
    val tick by repo.historyTick.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(defaultCharts.map { it.name }) }
    var analyses by rememberSaveable { mutableStateOf(false) }
    val units = settings.units
    val window = settings.chartWindowSec * 1000L
    val cfg = LocalConfiguration.current
    val landscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
    val columns = if (landscape || cfg.screenWidthDp >= 600) 2 else 1
    // Na horizontal, cabem duas linhas de gráficos por tela.
    val chartHeight = if (landscape) ((cfg.screenHeightDp - 48 - 40 - 90) / 2).coerceIn(70, 200).dp else 120.dp

    val history = remember(tick) { repo.historySnapshot() }
    val tEnd = history.lastOrNull()?.timestampMs ?: System.currentTimeMillis()
    val visible = history.filter { it.timestampMs >= tEnd - window }
    val available = if (history.isEmpty()) Channel.chartable else Channel.chartable.filter { c -> history.any { it[c] != null } }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (landscape) 8.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (landscape) 8.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !analyses, onClick = { analyses = false }, label = { Text("Ao vivo") })
                FilterChip(selected = analyses, onClick = { analyses = true }, label = { Text("Análises") })
                Spacer(Modifier.width(8.dp))
                listOf(30, 60, 120, 300).forEach { s ->
                    FilterChip(selected = settings.chartWindowSec == s, onClick = { store.update { it.copy(chartWindowSec = s) } },
                        label = { Text(if (s < 60) "${s}s" else "${s / 60} min") })
                }
            }
        }
        if (analyses) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(top = 4.dp)) { EngineAnalyses(visible, columns) }
            }
            return@LazyVerticalGrid
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                available.forEach { c ->
                    val on = c.name in selected
                    FilterChip(selected = on, onClick = { selected = if (on) selected - c.name else selected + c.name },
                        label = { Text(c.label) })
                }
            }
        }
        val channels = available.filter { it.name in selected }
        items(channels, key = { it.name }) { c ->
            val pts = visible.mapNotNull { s -> s[c]?.let { s.timestampMs to units.convert(c, it) } }
            val vals = pts.map { it.second }
            val rule = settings.alertRules.firstOrNull { it.channel == c && it.enabled && it.onlyWhenTpsAbove == null }
            ChartCard(
                title = c.label, unit = units.unit(c),
                current = c.format(vals.lastOrNull()),
                minText = c.format(vals.minOrNull()), maxText = c.format(vals.maxOrNull()),
                color = channelColor(c),
            ) {
                LineChart(
                    pts, tEnd - window, tEnd,
                    yMin = units.convert(c, c.min), yMax = units.convert(c, c.max),
                    color = channelColor(c), limit = rule?.let { units.convert(c, it.threshold) },
                    height = chartHeight,
                )
            }
        }
    }
}
