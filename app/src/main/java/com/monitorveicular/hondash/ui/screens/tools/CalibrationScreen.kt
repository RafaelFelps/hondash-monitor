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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.domain.Calibration
import com.monitorveicular.hondash.domain.ChannelCalibration
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.ui.screens.Section
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono

@Composable
fun CalibrationScreen(repo: TelemetryRepository, settings: AppSettings, store: SettingsStore, onBack: () -> Unit) {
    val raw by repo.latestRaw.collectAsStateWithLifecycle()
    var channel by remember { mutableStateOf(Channel.VSS) }
    val cal = settings.calibrations.find { it.channel == channel } ?: ChannelCalibration(channel)
    fun save(c: ChannelCalibration) = store.update { s ->
        s.copy(calibrations = s.calibrations.filterNot { it.channel == c.channel } + c)
    }
    val offsetRange = (channel.max - channel.min) * 0.15f

    Column(Modifier.fillMaxSize()) {
        ToolHeader("Calibração", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Corrige leituras que saem diferentes do real (velocímetro com pneu trocado, sensor de temperatura " +
                    "com desvio, queda de tensão no chicote). Vale para o painel, gráficos, alarmes e gravações.",
                    color = AppColors.Muted, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Calibration.channels.forEach { c ->
                        val changed = settings.calibrations.any { it.channel == c && !it.isIdentity }
                        FilterChip(channel == c, { channel = c }, { Text(c.label + if (changed) " *" else "", fontSize = 12.sp) })
                    }
                }
            }
            item {
                Section(channel.label) {
                    val r = raw?.get(channel)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Lido da ECU", color = AppColors.Muted, fontSize = 11.sp)
                            Text("${channel.format(r)} ${channel.unit}", fontFamily = Mono, fontSize = 22.sp, color = AppColors.Text)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Corrigido", color = AppColors.Muted, fontSize = 11.sp)
                            Text("${channel.format(r?.let(cal::apply))} ${channel.unit}", fontFamily = Mono, fontSize = 22.sp,
                                color = AppColors.Green, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("Multiplicador: ${"%.3f".format(cal.gain)}  (${"%+.1f".format((cal.gain - 1f) * 100f)}%)", color = AppColors.Text,
                        modifier = Modifier.padding(top = 10.dp))
                    Slider(cal.gain, { save(cal.copy(gain = Math.round(it * 1000f) / 1000f)) }, valueRange = 0.8f..1.2f)
                    Text("Deslocamento: ${"%+.2f".format(cal.offset)} ${channel.unit}", color = AppColors.Text)
                    Slider(cal.offset, { v ->
                        val step = if (channel.decimals == 0) 1f else 0.05f
                        save(cal.copy(offset = Math.round(v / step) * step))
                    }, valueRange = -offsetRange..offsetRange)
                    OutlinedButton(onClick = { save(ChannelCalibration(channel)) }) { Text("Zerar calibração") }
                }
            }
            if (channel == Channel.VSS) {
                item { SpeedReferenceCard(raw?.get(Channel.VSS)?.let(cal::apply), cal) { save(it) } }
                item { TireCard(cal) { save(it) } }
            }
        }
    }
}

@Composable
private fun SpeedReferenceCard(appSpeed: Float?, cal: ChannelCalibration, onSave: (ChannelCalibration) -> Unit) {
    var real by remember { mutableStateOf("") }
    Section("Comparar com o GPS") {
        Text("Mantenha uma velocidade constante, veja a velocidade real no GPS (Waze, Maps) e digite abaixo.",
            color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Text("App agora: ${Channel.VSS.format(appSpeed)} km/h", color = AppColors.Text, modifier = Modifier.padding(top = 6.dp))
        OutlinedTextField(real, { real = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, label = { Text("Velocidade real (km/h)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
        val target = real.replace(',', '.').toFloatOrNull()
        val newGain = if (appSpeed != null && target != null) Calibration.speedGain(appSpeed - cal.offset, target - cal.offset, cal.gain) else null
        OutlinedButton(onClick = { newGain?.let { onSave(cal.copy(gain = it)) } }, enabled = newGain != null) {
            Text(newGain?.let { "Aplicar multiplicador %.3f".format(it) } ?: "Aplicar")
        }
    }
}

@Composable
private fun TireCard(cal: ChannelCalibration, onSave: (ChannelCalibration) -> Unit) {
    var original by remember { mutableStateOf("185/60 R14") }
    var current by remember { mutableStateOf("") }
    Section("Troquei o pneu / aro") {
        Text("O velocímetro da ECU conta o giro da roda. Com pneu maior ou menor que o original, a velocidade e a distância mudam.",
            color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        OutlinedTextField(original, { original = it }, label = { Text("Pneu original (ex.: 185/60 R14)") }, singleLine = true)
        OutlinedTextField(current, { current = it }, label = { Text("Pneu atual (ex.: 195/50 R15)") }, singleLine = true)
        val o = Calibration.Tire.parse(original); val c = Calibration.Tire.parse(current)
        val gain = if (o != null && c != null) Calibration.tireGain(o, c) else null
        gain?.let { Text("Diferença: ${"%+.1f".format((it - 1f) * 100f)}% (a 100 km/h no painel você está a ${"%.0f".format(100 * it)} km/h)",
            color = AppColors.Text, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
        OutlinedButton(onClick = { gain?.let { onSave(cal.copy(gain = it)) } }, enabled = gain != null) {
            Text(gain?.let { "Aplicar multiplicador %.3f".format(it) } ?: "Aplicar")
        }
    }
}
