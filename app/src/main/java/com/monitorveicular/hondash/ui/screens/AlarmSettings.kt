package com.monitorveicular.hondash.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.domain.AlertRule
import com.monitorveicular.hondash.domain.formatAlertDuration
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.ui.theme.AppColors

private val durations = listOf(0L, 1000L, 2000L, 5000L, 10_000L)

@Composable
fun ShiftLightSection(settings: AppSettings, store: SettingsStore) {
    Section("Shift-Light (troca de marcha)") {
        SettingToggle("Ativar Shift-Light", settings.shiftLightEnabled) { v -> store.update { it.copy(shiftLightEnabled = v) } }
        if (!settings.shiftLightEnabled) return@Section
        Text("Ponto de troca: ${settings.shiftLightRpm.toInt()} rpm", color = AppColors.Text, modifier = Modifier.padding(top = 8.dp))
        Slider(settings.shiftLightRpm, { v -> store.update { it.copy(shiftLightRpm = (v / 100).toInt() * 100f) } }, valueRange = 3000f..9000f)
        Text("As luzes começam a acender ${settings.shiftLightRangeRpm.toInt()} rpm antes", color = AppColors.Text)
        Slider(settings.shiftLightRangeRpm, { v -> store.update { it.copy(shiftLightRangeRpm = (v / 100).toInt() * 100f) } }, valueRange = 500f..3000f)
        SettingToggle("Bipe no ponto de troca", settings.shiftLightSound) { v -> store.update { it.copy(shiftLightSound = v) } }
        SettingToggle("Piscar a borda da tela", settings.shiftLightFlash) { v -> store.update { it.copy(shiftLightFlash = v) } }
    }
}

@Composable
fun AlarmsSection(settings: AppSettings, store: SettingsStore, repo: TelemetryRepository?) {
    var editing by remember { mutableStateOf<AlertRule?>(null) }
    var creating by remember { mutableStateOf(false) }
    fun updateRule(id: String, f: (AlertRule) -> AlertRule) =
        store.update { s -> s.copy(alertRules = s.alertRules.map { if (it.id == id) f(it) else it }) }

    Section("Alarmes de parâmetros") {
        SettingToggle("Som", settings.alertSound) { v -> store.update { it.copy(alertSound = v) } }
        SettingToggle("Vibração", settings.alertVibration) { v -> store.update { it.copy(alertVibration = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { creating = true }) { Text("Novo alarme") }
            if (repo != null) OutlinedButton(onClick = { repo.emitTestAlert() }) { Text("Testar") }
        }
        Text("Toque num alarme para ajustar o limite, a duração mínima e se ele é crítico.", color = AppColors.Muted, fontSize = 12.sp,
            modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(6.dp))
        settings.alertRules.forEach { rule ->
            Row(Modifier.fillMaxWidth().clickable { editing = rule }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rule.describe(), color = if (rule.enabled) AppColors.Text else AppColors.Muted, fontSize = 14.sp)
                    Text((if (rule.isCritical) "Crítico" else "Aviso") + if (rule.custom) " • criado por você" else "",
                        color = if (rule.isCritical) AppColors.Red else AppColors.Muted, fontSize = 11.sp)
                }
                if (rule.custom) IconButton(onClick = { store.update { s -> s.copy(alertRules = s.alertRules.filterNot { it.id == rule.id }) } }) {
                    Icon(Icons.Filled.Delete, "Apagar alarme", tint = AppColors.Muted)
                }
                Switch(rule.enabled, { v -> updateRule(rule.id) { it.copy(enabled = v) } })
            }
        }
        OutlinedButton(onClick = { store.update { it.copy(alertRules = AlertRule.defaults) } }, modifier = Modifier.padding(top = 6.dp)) {
            Text("Restaurar padrões")
        }
    }

    editing?.let { r ->
        RuleDialog(r, title = "Editar alarme", onDismiss = { editing = null }) { edited -> updateRule(r.id) { edited }; editing = null }
    }
    if (creating) {
        RuleDialog(AlertRule.custom(Channel.ECT, above = true, threshold = 100f), title = "Novo alarme", allowChannelChange = true,
            onDismiss = { creating = false }) { created ->
            store.update { s -> s.copy(alertRules = s.alertRules + created) }; creating = false
        }
    }
}

@Composable
private fun RuleDialog(initial: AlertRule, title: String, allowChannelChange: Boolean = false, onDismiss: () -> Unit, onSave: (AlertRule) -> Unit) {
    var channel by remember { mutableStateOf(initial.channel) }
    var above by remember { mutableStateOf(initial.above) }
    var threshold by remember { mutableFloatStateOf(initial.threshold) }
    var duration by remember { mutableLongStateOf(initial.minDurationMs) }
    var critical by remember { mutableStateOf(initial.isCritical) }
    var onlyRunning by remember { mutableStateOf(initial.onlyWhenRpmAbove != null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Surface,
        title = { Text(title) },
        text = {
            Column {
                if (allowChannelChange) {
                    Text("Parâmetro", color = AppColors.Muted, fontSize = 12.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Channel.entries.filter { it != Channel.GEAR }.forEach { c ->
                            FilterChip(channel == c, { channel = c; threshold = threshold.coerceIn(c.min, c.max) }, { Text(c.label, fontSize = 12.sp) })
                        }
                    }
                } else Text(channel.label, color = AppColors.Text)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    FilterChip(above, { above = true }, { Text("Acima de") })
                    FilterChip(!above, { above = false }, { Text("Abaixo de") })
                }
                Text("${channel.format(threshold)} ${channel.unit}", color = AppColors.Text, fontSize = 20.sp, modifier = Modifier.padding(top = 8.dp))
                Slider(threshold, { v ->
                    val step = when (channel.decimals) { 0 -> 1f; 1 -> 0.1f; else -> 0.01f }
                    threshold = Math.round(v / step) * step
                }, valueRange = channel.min..channel.max)
                Text("Disparar só se durar", color = AppColors.Muted, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    durations.forEach { d ->
                        FilterChip(duration == d, { duration = d }, { Text(if (d == 0L) "Na hora" else formatAlertDuration(d)) })
                    }
                }
                SettingToggle("Só com o motor ligado", onlyRunning) { onlyRunning = it }
                SettingToggle("Alarme crítico (som de alarme)", critical) { critical = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(initial.copy(channel = channel, above = above, threshold = threshold, minDurationMs = duration, critical = critical,
                    onlyWhenRpmAbove = if (onlyRunning) (initial.onlyWhenRpmAbove ?: 400f) else null,
                    ignoreAfterStartMs = if (onlyRunning) AlertRule.START_GRACE_MS else 0))
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun SettingToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = AppColors.Text, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked, onChange)
    }
}
