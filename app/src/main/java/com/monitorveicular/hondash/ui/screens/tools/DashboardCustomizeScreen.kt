package com.monitorveicular.hondash.ui.screens.tools

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.domain.DashboardLayout
import com.monitorveicular.hondash.domain.GaugeStyle
import com.monitorveicular.hondash.domain.TileSize
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.ui.screens.Section
import com.monitorveicular.hondash.ui.screens.SettingToggle
import com.monitorveicular.hondash.ui.theme.AppColors

@Composable
fun DashboardCustomizeScreen(settings: AppSettings, store: SettingsStore, onBack: () -> Unit) {
    val l = settings.dashboard
    fun set(f: (DashboardLayout) -> DashboardLayout) = store.update { it.copy(dashboard = f(it.dashboard)) }
    val bigChoices = listOf(Channel.VSS, Channel.RPM, Channel.ECT, Channel.BAT, Channel.AFR, Channel.MAP, Channel.TPS, Channel.IAT)

    Column(Modifier.fillMaxSize()) {
        ToolHeader("Personalizar painel", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Section("Mostrador principal") {
                    ChipRow(GaugeStyle.entries, l.gaugeStyle, { it.label }) { v -> set { it.copy(gaugeStyle = v) } }
                    if (l.gaugeStyle != GaugeStyle.HIDDEN) {
                        Text("Valor grande", color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        ChipRow(bigChoices, l.mainValue, { it.label }) { v -> set { it.copy(mainValue = v) } }
                        Text("Valor de baixo", color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        ChipRow(bigChoices, l.secondaryValue, { it.label }) { v -> set { it.copy(secondaryValue = v) } }
                    }
                    if (l.gaugeStyle == GaugeStyle.ARC) {
                        Text("Escala do conta-giros: ${l.gaugeMaxRpm.toInt()} rpm", color = AppColors.Text, modifier = Modifier.padding(top = 8.dp))
                        Slider(l.gaugeMaxRpm, { v -> set { it.copy(gaugeMaxRpm = (v / 500).toInt() * 500f) } }, valueRange = 6000f..11000f)
                    }
                    SettingToggle("Indicadores (VTEC, MIL, freio, A/C)", l.showFlags) { v -> set { it.copy(showFlags = v) } }
                }
            }
            item {
                Section("Blocos de valores") {
                    Text("Colunas (no celular deitado, uma a mais)", color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    ChipRow(listOf(1, 2, 3, 4), l.columns, { "$it" }) { v -> set { it.copy(columns = v) } }
                    Text("Tamanho", color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    ChipRow(TileSize.entries, l.tileSize, { it.label }) { v -> set { it.copy(tileSize = v) } }
                    SettingToggle("Barra de faixa em cada bloco", l.showTileBar) { v -> set { it.copy(showTileBar = v) } }
                    SettingToggle("Esconder o que a ECU não informa", l.hideMissing) { v -> set { it.copy(hideMissing = v) } }
                }
            }
            item {
                Section("Quais valores e em que ordem") {
                    val ordered = l.tiles + DashboardLayout.selectable.filter { it !in l.tiles }
                    ordered.forEach { c ->
                        val on = c in l.tiles
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, { set { it.toggle(c) } })
                            Text(c.label, color = if (on) AppColors.Text else AppColors.Muted, modifier = Modifier.weight(1f))
                            if (on) {
                                IconButton(onClick = { set { it.move(c, -1) } }) { Icon(Icons.Filled.KeyboardArrowUp, "Subir", tint = AppColors.Muted) }
                                IconButton(onClick = { set { it.move(c, 1) } }) { Icon(Icons.Filled.KeyboardArrowDown, "Descer", tint = AppColors.Muted) }
                            }
                        }
                    }
                }
            }
            item {
                Section("Android Auto") {
                    Text("Valores da grade na tela do carro (até ${com.monitorveicular.hondash.auto.AutoGrid.MAX_CELLS}, na ordem em que você marcar). " +
                        "Um alarme ativo ocupa a primeira posição.", color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    DashboardLayout.selectable.forEach { c ->
                        val on = c in settings.autoTiles
                        val full = settings.autoTiles.size >= com.monitorveicular.hondash.auto.AutoGrid.MAX_CELLS
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, { store.update { s -> s.copy(autoTiles = if (on) s.autoTiles - c else s.autoTiles + c) } }, enabled = on || !full)
                            Text(c.label, color = if (on) AppColors.Text else AppColors.Muted, modifier = Modifier.weight(1f))
                            if (on) Text("${settings.autoTiles.indexOf(c) + 1}", color = AppColors.Muted)
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { set { DashboardLayout() } }) { Text("Restaurar painel padrão") }
            }
        }
    }
}

@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o -> FilterChip(o == selected, { onPick(o) }, { Text(label(o), fontSize = 12.sp) }) }
    }
}
