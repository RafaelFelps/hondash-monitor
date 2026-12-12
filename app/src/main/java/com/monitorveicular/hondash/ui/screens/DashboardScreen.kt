package com.monitorveicular.hondash.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.ui.components.FlagPill
import com.monitorveicular.hondash.ui.components.RpmGauge
import com.monitorveicular.hondash.ui.components.ShiftLight
import com.monitorveicular.hondash.ui.components.ValueTile
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono

@Composable
fun DashboardScreen(repo: TelemetryRepository, settings: AppSettings) {
    val sample by repo.latest.collectAsStateWithLifecycle()
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        DashboardContent(repo, settings)
        val rpm = sample?.get(Channel.RPM)
        com.monitorveicular.hondash.ui.components.ShiftFlashOverlay(
            settings.shiftLightEnabled && settings.shiftLightFlash && rpm != null && rpm >= settings.shiftLightRpm,
            Modifier.matchParentSize())
    }
}

@Composable
private fun DashboardContent(repo: TelemetryRepository, settings: AppSettings) {
    val sample by repo.latest.collectAsStateWithLifecycle()
    val alerts by repo.alerts.collectAsStateWithLifecycle()
    val units = settings.units
    val alertChannels = alerts.mapNotNull { a -> settings.alertRules.find { it.id == a.id }?.channel }.toSet()

    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val layout = settings.dashboard
    val tiles = layout.tiles.filter { !layout.hideMissing || sample == null || sample!![it] != null }

    val alertBanner: @Composable () -> Unit = {
        alerts.firstOrNull()?.let { a ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (a.critical) AppColors.Red.copy(alpha = 0.2f) else AppColors.Amber.copy(alpha = 0.18f))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Warning, null, tint = if (a.critical) AppColors.Red else AppColors.Amber)
                Text("  " + a.message + if (alerts.size > 1) "  (+${alerts.size - 1})" else "",
                    color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    val center: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val main = layout.mainValue; val sec = layout.secondaryValue
            Text(units.format(main, sample?.get(main)), fontFamily = Mono, fontWeight = FontWeight.Bold,
                fontSize = if (landscape) 48.sp else 64.sp, color = AppColors.Text)
            Text(units.unit(main).ifEmpty { main.label }, color = AppColors.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text("${units.format(sec, sample?.get(sec))} ${units.unit(sec)}", fontFamily = Mono, fontSize = 18.sp, color = AppColors.Muted)
        }
    }
    val gauge: @Composable (Modifier) -> Unit = { mod ->
        when (layout.gaugeStyle) {
            com.monitorveicular.hondash.domain.GaugeStyle.ARC ->
                RpmGauge(sample?.get(Channel.RPM), redline = settings.shiftLightRpm + 800f, max = layout.gaugeMaxRpm, modifier = mod) { center() }
            com.monitorveicular.hondash.domain.GaugeStyle.DIGITAL ->
                androidx.compose.foundation.layout.Box(mod.clip(RoundedCornerShape(16.dp)).background(AppColors.Surface).padding(12.dp),
                    contentAlignment = Alignment.Center) { center() }
            com.monitorveicular.hondash.domain.GaugeStyle.HIDDEN -> {}
        }
    }
    val flags: @Composable () -> Unit = {
        if (layout.showFlags) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            FlagPill("VTEC", sample?.has(Flag.VTEC) == true, AppColors.Green)
            FlagPill("MIL", sample?.has(Flag.MIL) == true, AppColors.Amber)
            FlagPill("FREIO", sample?.has(Flag.BRAKE) == true, AppColors.Red)
            FlagPill("A/C", sample?.has(Flag.AC) == true, AppColors.Blue)
        }
    }
    val tileGrid: @Composable (Int) -> Unit = { cols ->
        tiles.chunked(cols).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { ch ->
                    ValueTile(ch, sample?.get(ch), units, Modifier.weight(1f), warn = ch in alertChannels,
                        valueSp = layout.tileSize.valueSp, padDp = layout.tileSize.padDp, showBar = layout.showTileBar)
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    val hidden = layout.gaugeStyle == com.monitorveicular.hondash.domain.GaugeStyle.HIDDEN
    val cols = layout.columns.coerceIn(1, 4)
    if (landscape && !hidden) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(0.42f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (settings.shiftLightEnabled) ShiftLight(sample?.get(Channel.RPM), settings.shiftLightRpm, range = settings.shiftLightRangeRpm)
                gauge(Modifier.weight(1f).fillMaxWidth())
                flags()
            }
            Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                alertBanner()
                tileGrid(cols + 1)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        alertBanner()
        if (settings.shiftLightEnabled) ShiftLight(sample?.get(Channel.RPM), settings.shiftLightRpm, range = settings.shiftLightRangeRpm)
        Spacer(Modifier.height(8.dp))
        if (!hidden) gauge(Modifier.fillMaxWidth().aspectRatio(if (layout.gaugeStyle == com.monitorveicular.hondash.domain.GaugeStyle.DIGITAL) 2.2f else 1.25f))
        else Spacer(Modifier.height(6.dp))
        flags()
        Spacer(Modifier.height(14.dp))
        tileGrid(if (landscape) cols + 1 else cols)
    }
}
