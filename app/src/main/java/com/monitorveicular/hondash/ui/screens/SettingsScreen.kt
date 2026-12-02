package com.monitorveicular.hondash.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.ui.theme.AppColors

@Composable
fun SettingsScreen(settings: AppSettings, store: SettingsStore, repo: com.monitorveicular.hondash.data.TelemetryRepository? = null) {
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Section("Scanner Hondash (Bluetooth)") {
                BtDevicePicker(settings.scannerAddress,
                    "Pareie o scanner nas configurações de Bluetooth do Android: nome \"OBD\", PIN 1234. Ele precisa estar livre (feche o app oficial da Hondash).") { a, n ->
                    store.update { it.copy(scannerAddress = a, scannerName = n) }
                }
                Text("Tipo de ECU", color = AppColors.Text, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        com.monitorveicular.hondash.source.HondaDlcProtocol.EcuKind.UNKNOWN to "Automático",
                        com.monitorveicular.hondash.source.HondaDlcProtocol.EcuKind.OBD1 to "OBD1 (92-95)",
                        com.monitorveicular.hondash.source.HondaDlcProtocol.EcuKind.OBD2 to "OBD2A/2B (96-01)",
                    ).forEach { (k, label) ->
                        androidx.compose.material3.FilterChip(selected = settings.ecuKind == k,
                            onClick = { store.update { it.copy(ecuKind = k) } }, label = { Text(label, fontSize = 12.sp) })
                    }
                }
            }
        }
        item {
            Section("Segundo plano") {
                ToggleRow("Monitorar sempre em segundo plano", settings.backgroundMode) { v ->
                    store.update { it.copy(backgroundMode = v) }
                    if (v) com.monitorveicular.hondash.TelemetryService.start(context) else com.monitorveicular.hondash.TelemetryService.stop(context)
                }
                Text("Conecta sozinho quando você liga o carro, grava o trajeto e avisa com notificação mesmo com o app fechado. " +
                    "Uma notificação fixa mostra que o monitoramento está ativo.", color = AppColors.Muted, fontSize = 12.sp)
                fun checkBattery() = runCatching {
                    context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
                }.getOrDefault(false)
                var unrestricted by remember { mutableStateOf(checkBattery()) }
                androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { unrestricted = checkBattery(); onPauseOrDispose { } }
                if (!unrestricted) {
                    Text("A Samsung pode fechar o app para economizar bateria. Libere o uso sem restrição:",
                        color = AppColors.Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    OutlinedButton(onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                android.net.Uri.parse("package:" + context.packageName)))
                        }
                    }) { Text("Liberar bateria sem restrição") }
                } else Text("Bateria sem restrição: ok", color = AppColors.Green, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                ToggleRow("Gravar automaticamente ao ligar o carro", settings.autoRecord) { v -> store.update { it.copy(autoRecord = v) } }
            }
        }
        item {
            Section("Unidades") {
                ToggleRow("Temperatura em °F", settings.units.fahrenheit) { v -> store.update { it.copy(units = it.units.copy(fahrenheit = v)) } }
                ToggleRow("Velocidade em mph", settings.units.mph) { v -> store.update { it.copy(units = it.units.copy(mph = v)) } }
                ToggleRow("Pressão em psi", settings.units.psi) { v -> store.update { it.copy(units = it.units.copy(psi = v)) } }
            }
        }
        item {
            Section("Painel") {
                ToggleRow("Manter tela ligada", settings.keepScreenOn) { v -> store.update { it.copy(keepScreenOn = v) } }
                Text("Luz de troca de marcha: ${settings.shiftLightRpm.toInt()} rpm", color = AppColors.Text, modifier = Modifier.padding(top = 8.dp))
                Slider(settings.shiftLightRpm, { v -> store.update { it.copy(shiftLightRpm = (v / 100).toInt() * 100f) } }, valueRange = 4000f..8800f)
            }
        }
        item {
            Section("Alertas") {
                ToggleRow("Som", settings.alertSound) { v -> store.update { it.copy(alertSound = v) } }
                ToggleRow("Vibração", settings.alertVibration) { v -> store.update { it.copy(alertVibration = v) } }
                if (repo != null) OutlinedButton(onClick = { repo.emitTestAlert() }) { Text("Testar alerta") }
                Spacer(Modifier.height(6.dp))
                settings.alertRules.forEach { rule ->
                    Column(Modifier.padding(vertical = 4.dp)) {
                        ToggleRow(rule.describe(), rule.enabled) { v ->
                            store.update { s -> s.copy(alertRules = s.alertRules.map { if (it.id == rule.id) it.copy(enabled = v) else it }) }
                        }
                        if (rule.enabled) {
                            val c = rule.channel
                            Slider(
                                value = rule.threshold,
                                onValueChange = { v ->
                                    val step = if (c.decimals == 0) 1f else 0.1f
                                    val rounded = Math.round(v / step) * step
                                    store.update { s -> s.copy(alertRules = s.alertRules.map { if (it.id == rule.id) it.copy(threshold = rounded) else it }) }
                                },
                                valueRange = c.min..c.max,
                            )
                        }
                    }
                }
                OutlinedButton(onClick = { store.update { it.copy(alertRules = com.monitorveicular.hondash.domain.AlertRule.defaults) } }) {
                    Text("Restaurar padrões")
                }
            }
        }
        item {
            Text("Monitor Hondash ${com.monitorveicular.hondash.BuildConfig.VERSION_NAME}  •  Scanner Hondash (hondash.net) em ECUs Honda OBD1/OBD2A 1992-2001.",
                color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = AppColors.Text, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked, onChange)
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun BtDevicePicker(selected: String, hint: String, onPick: (String, String) -> Unit) {
    val context = LocalContext.current
    fun granted() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    var hasPerm by remember { mutableStateOf(granted()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPerm = it }

    Spacer(Modifier.height(6.dp))
    if (!hasPerm) {
        Text("O app precisa da permissão \"Dispositivos próximos\" para usar o Bluetooth.", color = AppColors.Muted, fontSize = 12.sp)
        OutlinedButton(onClick = { launcher.launch(Manifest.permission.BLUETOOTH_CONNECT) }) { Text("Permitir Bluetooth") }
        return
    }
    val bonded = remember(hasPerm) { runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices?.toList() }.getOrNull().orEmpty()
        .sortedByDescending { d -> d.name?.uppercase()?.let { it == "OBD" || it.contains("HONDASH") } == true } }
    Text(hint, color = AppColors.Muted, fontSize = 12.sp)
    if (bonded.isEmpty()) Text("Nenhum dispositivo pareado.", color = AppColors.Amber, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    bonded.forEach { d ->
        val name = d.name ?: d.address
        Row(Modifier.fillMaxWidth().clickable { onPick(d.address, name) }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected == d.address, onClick = { onPick(d.address, name) })
            Spacer(Modifier.width(4.dp))
            Column { Text(d.name ?: "Sem nome", color = AppColors.Text); Text(d.address, color = AppColors.Muted, fontSize = 11.sp) }
        }
    }
    if (selected.isBlank() && bonded.isNotEmpty()) Text("Se não escolher, o app usa o dispositivo \"OBD\" automaticamente.", color = AppColors.Muted, fontSize = 12.sp)
}
