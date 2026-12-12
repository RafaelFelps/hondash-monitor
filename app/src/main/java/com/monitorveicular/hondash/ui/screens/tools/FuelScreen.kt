package com.monitorveicular.hondash.ui.screens.tools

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.data.ToolsData
import com.monitorveicular.hondash.domain.FuelEntry
import com.monitorveicular.hondash.domain.FuelStats
import com.monitorveicular.hondash.domain.FuelType
import com.monitorveicular.hondash.ui.screens.Section
import com.monitorveicular.hondash.ui.screens.SettingToggle
import com.monitorveicular.hondash.ui.screens.StatBox
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ptBR = Locale("pt", "BR")
fun money(v: Double) = "R$ " + String.format(ptBR, "%,.2f", v)
private fun num(v: Double, d: Int = 1) = String.format(ptBR, "%,.${d}f", v)
private fun parse(s: String) = s.trim().replace(".", "").replace(',', '.').toDoubleOrNull()
    ?: s.trim().toDoubleOrNull()

@Composable
fun FuelScreen(tools: ToolsData, repo: TelemetryRepository?, onBack: () -> Unit) {
    val entries by tools.fuel.value.collectAsStateWithLifecycle()
    val summary = remember(entries) { FuelStats.summarize(entries) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<FuelEntry?>(null) }
    val fmt = remember { SimpleDateFormat("dd/MM/yy", ptBR) }
    val sessions = repo?.sessions?.sessions?.collectAsStateWithLifecycle()?.value.orEmpty()

    Column(Modifier.fillMaxSize()) {
        ToolHeader("Combustível", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Section("Resumo") {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatBox("Média", summary.avgKmPerLiter?.let { num(it) + " km/l" } ?: "--", Modifier.weight(1f))
                        StatBox("Último tanque", summary.lastKmPerLiter?.let { num(it) + " km/l" } ?: "--", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatBox("Custo por km", summary.costPerKm?.let { money(it) } ?: "--", Modifier.weight(1f))
                        StatBox("Gasto no mês", money(summary.spentThisMonth), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatBox("Total gasto", money(summary.totalSpent), Modifier.weight(1f))
                        StatBox("Litros", num(summary.totalLiters, 0) + " L", Modifier.weight(1f))
                    }
                    if (summary.segments.isEmpty()) Text("O consumo aparece a partir do segundo abastecimento com tanque cheio.",
                        color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    Button(onClick = { adding = true }, modifier = Modifier.padding(top = 10.dp)) {
                        Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Novo abastecimento")
                    }
                }
            }
            item { EthanolCalculator(FuelStats.measuredRatio(summary)) }
            if (entries.isNotEmpty()) item { Text("ABASTECIMENTOS", fontSize = 11.sp, color = AppColors.Muted, fontWeight = FontWeight.SemiBold) }
            items(entries.sortedByDescending { it.odometerKm }, key = { it.id }) { e ->
                val seg = summary.segments.find { it.toKm == e.odometerKm }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.Surface).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${fmt.format(Date(e.timeMs))} • ${num(e.odometerKm, 0)} km", color = AppColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("${num(e.liters, 2)} L de ${e.fuel.label.lowercase()} a ${money(e.pricePerLiter)} = ${money(e.total)}" +
                            if (!e.fullTank) " (parcial)" else "", color = AppColors.Muted, fontSize = 12.sp)
                        if (e.note.isNotBlank()) Text(e.note, color = AppColors.Muted, fontSize = 12.sp)
                    }
                    seg?.let {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(num(it.kmPerLiter), fontFamily = Mono, color = AppColors.Green, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("km/l", color = AppColors.Muted, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    IconButton(onClick = { deleting = e }) { Icon(Icons.Filled.Delete, "Apagar", tint = AppColors.Muted) }
                }
            }
        }
    }

    if (adding) {
        val last = entries.maxByOrNull { it.odometerKm }
        val driven = last?.let { l -> sessions.filter { it.startMs > l.timeMs }.sumOf { it.distanceKm } } ?: 0.0
        FuelDialog(suggestedOdometer = last?.let { it.odometerKm + driven }, last = last, onDismiss = { adding = false }) { e ->
            tools.fuel.update { it + e }; adding = false
        }
    }
    deleting?.let { e ->
        AlertDialog(onDismissRequest = { deleting = null }, containerColor = AppColors.Surface,
            title = { Text("Apagar abastecimento?") },
            text = { Text("${fmt.format(Date(e.timeMs))}, ${num(e.liters, 2)} L, ${money(e.total)}") },
            confirmButton = { TextButton(onClick = { tools.fuel.update { l -> l.filterNot { it.id == e.id } }; deleting = null }) { Text("Apagar", color = AppColors.Red) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun FuelDialog(suggestedOdometer: Double?, last: FuelEntry?, onDismiss: () -> Unit, onSave: (FuelEntry) -> Unit) {
    var odo by remember { mutableStateOf(suggestedOdometer?.let { "%.0f".format(it) } ?: "") }
    var liters by remember { mutableStateOf("") }
    var price by remember { mutableStateOf(last?.pricePerLiter?.let { String.format(ptBR, "%.2f", it) } ?: "") }
    var total by remember { mutableStateOf("") }
    var fuel by remember { mutableStateOf(last?.fuel ?: FuelType.GASOLINA) }
    var full by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    val p = parse(price); val l = parse(liters); val t = parse(total)
    // Aceita litros + preço, ou valor total + preço (calcula os litros)
    val litersFinal = l ?: if (t != null && p != null && p > 0) t / p else null
    val ok = parse(odo) != null && litersFinal != null && litersFinal > 0 && p != null && p > 0
    val kb = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = AppColors.Surface,
        title = { Text("Novo abastecimento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(odo, { odo = it }, label = { Text("Hodômetro (km)") }, keyboardOptions = kb, singleLine = true)
                if (suggestedOdometer != null) Text("Sugerido pelo último abastecimento mais os trajetos gravados.", color = AppColors.Muted, fontSize = 11.sp)
                OutlinedTextField(price, { price = it }, label = { Text("Preço por litro (R$)") }, keyboardOptions = kb, singleLine = true)
                OutlinedTextField(liters, { liters = it }, label = { Text("Litros") }, keyboardOptions = kb, singleLine = true)
                OutlinedTextField(total, { total = it }, label = { Text("ou valor total (R$)") }, keyboardOptions = kb, singleLine = true,
                    enabled = liters.isBlank())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FuelType.entries.forEach { f -> FilterChip(fuel == f, { fuel = f }, { Text(f.label) }) }
                }
                SettingToggle("Tanque cheio", full) { full = it }
                OutlinedTextField(note, { note = it }, label = { Text("Posto / observação") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                val now = System.currentTimeMillis()
                onSave(FuelEntry(now, now, parse(odo)!!, litersFinal!!, p!!, fuel, full, note.trim()))
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun EthanolCalculator(measured: Double?) {
    var eth by remember { mutableStateOf("") }
    var gas by remember { mutableStateOf("") }
    Section("Etanol ou gasolina?") {
        val ratio = measured ?: 0.7
        Text(if (measured != null) "Usando o consumo medido no seu carro: etanol rende ${"%.0f".format(measured * 100)}% da gasolina."
            else "Usando a regra dos 70%. Registre tanques dos dois combustíveis para usar o consumo real do seu carro.",
            color = AppColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedTextField(eth, { eth = it }, label = { Text("Etanol R$") }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(gas, { gas = it }, label = { Text("Gasolina R$") }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        val e = parse(eth); val g = parse(gas)
        if (e != null && g != null && g > 0) {
            val pays = FuelStats.ethanolPays(e, g, ratio)
            Text((if (pays) "Abasteça com ETANOL" else "Abasteça com GASOLINA") + " (etanol custa ${"%.0f".format(e / g * 100)}% da gasolina)",
                color = if (pays) AppColors.Green else AppColors.Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
