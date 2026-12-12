package com.monitorveicular.hondash.ui.screens.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.monitorveicular.hondash.ParkingTracker
import com.monitorveicular.hondash.data.AppSettings
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.ToolsData
import com.monitorveicular.hondash.domain.Parking
import com.monitorveicular.hondash.domain.ParkingSpot
import com.monitorveicular.hondash.ui.screens.Section
import com.monitorveicular.hondash.ui.screens.SettingToggle
import com.monitorveicular.hondash.ui.theme.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@SuppressLint("MissingPermission")
@Composable
fun ParkingScreen(tools: ToolsData, settings: AppSettings, store: SettingsStore, tracker: ParkingTracker?, onBack: () -> Unit) {
    val context = LocalContext.current
    val spots by tools.parking.value.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var hasPerm by remember { mutableStateOf(ParkingTracker.hasPermission(context)) }
    var hasBg by remember { mutableStateOf(ParkingTracker.hasBackgroundPermission(context)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasBg = it }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPerm = ParkingTracker.hasPermission(context)
    }
    val me = remember(hasPerm, now) {
        if (!hasPerm) null else runCatching {
            val lm = context.getSystemService(LocationManager::class.java)
            lm?.getProviders(true)?.mapNotNull { lm.getLastKnownLocation(it) }?.maxByOrNull { it.time }
        }.getOrNull()
    }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")) }

    fun open(uri: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    fun share(s: ParkingSpot) = runCatching {
        val text = "Meu carro está aqui: https://maps.google.com/?q=${s.latLon}" + (s.address?.let { "\n$it" } ?: "")
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Compartilhar local")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    Column(Modifier.fillMaxSize()) {
        ToolHeader("Onde estacionei", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!hasPerm) item {
                Section("Permissão de localização") {
                    Text("Para salvar onde o carro ficou, o app precisa da sua localização.", color = AppColors.Muted, fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 6.dp))
                    Button(onClick = { permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) {
                        Text("Permitir localização")
                    }
                }
            }
            val last = spots.firstOrNull()
            item {
                Section("Último local") {
                    if (last == null) Text("Nenhum local salvo ainda.", color = AppColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    else {
                        Text(last.address ?: last.latLon, color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                            modifier = Modifier.padding(top = 6.dp))
                        Text("${Parking.formatElapsed(now - last.timeMs)} (${fmt.format(Date(last.timeMs))})" +
                            (if (last.auto) " • salvo ao desligar o carro" else "") +
                            (last.accuracyM?.let { " • precisão ${it.toInt()} m" } ?: ""), color = AppColors.Muted, fontSize = 12.sp)
                        me?.let { m ->
                            Text("Você está a ${Parking.formatDistance(Parking.distanceM(m.latitude, m.longitude, last.lat, last.lon))} do carro",
                                color = AppColors.Green, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { open("google.navigation:q=${last.latLon}&mode=w").onFailure { open("geo:${last.latLon}?q=${last.latLon}(Carro)") } }) {
                                Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null); Spacer(Modifier.width(6.dp)); Text("Ir até o carro")
                            }
                            OutlinedButton(onClick = { open("geo:${last.latLon}?q=${last.latLon}(Carro)") }) { Icon(Icons.Filled.Map, "Mapa") }
                            OutlinedButton(onClick = { share(last) }) { Icon(Icons.Filled.Share, "Compartilhar") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(enabled = hasPerm && tracker != null && !busy, onClick = {
                            scope.launch {
                                busy = true; msg = null
                                msg = if (tracker?.saveNow() != null) "Local salvo." else "Não foi possível obter a localização. Ative o GPS."
                                busy = false
                            }
                        }) { Icon(Icons.Filled.MyLocation, null); Spacer(Modifier.width(6.dp)); Text("Salvar local agora") }
                        if (busy) CircularProgressIndicator(Modifier.padding(start = 10.dp).width(22.dp).height(22.dp), strokeWidth = 2.dp)
                    }
                    msg?.let { Text(it, color = AppColors.Muted, fontSize = 12.sp) }
                }
            }
            item {
                Section("Automático") {
                    SettingToggle("Salvar quando o carro desligar", settings.parkingAuto) { v -> store.update { it.copy(parkingAuto = v) } }
                    if (settings.parkingAuto && hasPerm && !hasBg && Build.VERSION.SDK_INT >= 29) {
                        Text("Com o app fechado, o Android só entrega a localização se ela estiver em \"Permitir o tempo todo\". " +
                            "Sem isso, o app usa a última posição de quando estava aberto.", color = AppColors.Amber, fontSize = 12.sp)
                        TextButton(onClick = { bgLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }) { Text("Permitir o tempo todo") }
                    }
                }
            }
            if (spots.size > 1) item { Text("HISTÓRICO", fontSize = 11.sp, color = AppColors.Muted, fontWeight = FontWeight.SemiBold) }
            items(spots.drop(1)) { s ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.Surface)
                    .clickable { open("geo:${s.latLon}?q=${s.latLon}(Carro)") }.padding(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(s.address ?: s.latLon, color = AppColors.Text, fontSize = 14.sp)
                        Text(fmt.format(Date(s.timeMs)) + if (s.auto) " • automático" else "", color = AppColors.Muted, fontSize = 12.sp)
                    }
                }
            }
            if (spots.isNotEmpty()) item {
                TextButton(onClick = { tools.parking.set(emptyList()) }) { Text("Limpar histórico", color = AppColors.Muted) }
            }
        }
    }
}
