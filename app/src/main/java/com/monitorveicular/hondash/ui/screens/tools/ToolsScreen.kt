package com.monitorveicular.hondash.ui.screens.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monitorveicular.hondash.ui.theme.AppColors

/** Ferramentas acessadas pela aba Ferramentas. */
enum class Tool(val label: String, val description: String, val icon: ImageVector) {
    COMBUSTIVEL("Combustível", "Abastecimentos, consumo (km/l), gastos e etanol x gasolina", Icons.Filled.LocalGasStation),
    ESTACIONAMENTO("Onde estacionei", "Local salvo quando o carro desliga, com rota até ele", Icons.Filled.LocalParking),
    MEDICOES("Medições", "0-100, retomadas, 402 m, frenagem e medidor de trajeto", Icons.Filled.Timer),
    PAINEL("Personalizar painel", "Mostrador, valores, ordem, colunas e tamanho dos blocos", Icons.Filled.Dashboard),
    CALIBRACAO("Calibração", "Ajuste fino de velocidade, temperatura, bateria e outros sensores", Icons.Filled.Tune),
    BACKUP("Backup e dados", "Exportar e importar configurações, registros e gravações", Icons.Filled.Backup),
}

@Composable
fun ToolsScreen(onOpen: (Tool) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(Tool.entries) { t ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.Surface).clickable { onOpen(t) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(t.icon, null, tint = AppColors.Red, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.label, color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(t.description, color = AppColors.Muted, fontSize = 12.sp)
                }
                Icon(Icons.Filled.ChevronRight, null, tint = AppColors.Muted)
            }
        }
    }
}

/** Cabeçalho com botão voltar usado pelas telas de ferramentas. */
@Composable
fun ToolHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = AppColors.Text) }
        Text(title, color = AppColors.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}
