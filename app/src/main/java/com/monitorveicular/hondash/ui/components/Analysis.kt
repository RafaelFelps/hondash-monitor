package com.monitorveicular.hondash.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monitorveicular.hondash.domain.downsample
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono

/** Cartão genérico de análise: título, frase com a conclusão e o gráfico. */
@Composable
fun AnalysisCard(title: String, finding: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.Surface).padding(14.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = AppColors.Text)
        Text(finding, fontSize = 12.sp, color = AppColors.Muted, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        content()
    }
}

@Composable
fun Legend(items: List<Pair<String, Color>>) {
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items.forEach { (l, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(c))
                Text("  $l", fontSize = 11.sp, color = AppColors.Muted)
            }
        }
    }
}

/** Várias séries no mesmo eixo, com linhas de referência tracejadas. */
@Composable
fun MultiLineChart(
    series: List<Pair<List<Pair<Long, Float>>, Color>>,
    tStart: Long, tEnd: Long, yMin: Float, yMax: Float,
    refs: List<Float> = emptyList(), height: Dp = 140.dp,
) {
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val w = size.width; val h = size.height
        val span = (tEnd - tStart).coerceAtLeast(1).toFloat()
        val range = (yMax - yMin).takeIf { it > 0f } ?: 1f
        fun px(t: Long) = (t - tStart) / span * w
        fun py(v: Float) = h - ((v - yMin) / range).coerceIn(0f, 1f) * h
        for (i in 0..3) drawLine(AppColors.Outline, Offset(0f, h * i / 3f), Offset(w, h * i / 3f), 1f)
        refs.forEach { r -> drawLine(AppColors.Muted, Offset(0f, py(r)), Offset(w, py(r)), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))) }
        series.forEach { (pts, color) ->
            if (pts.size < 2) return@forEach
            val p = Path()
            pts.forEachIndexed { i, (t, v) -> if (i == 0) p.moveTo(px(t), py(v)) else p.lineTo(px(t), py(v)) }
            drawPath(p, color, style = Stroke(2.2f, join = StrokeJoin.Round))
        }
    }
}

/** Dispersão X × Y (ex.: rotação × pressão do coletor = mapa de carga do motor). */
@Composable
fun ScatterChart(points: List<Pair<Float, Float>>, xMax: Float, yMax: Float, color: Color, height: Dp = 180.dp, xLabel: String, yLabel: String) {
    Column {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val w = size.width; val h = size.height
            for (i in 0..4) {
                drawLine(AppColors.Outline, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1f)
                drawLine(AppColors.Outline, Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), 1f)
            }
            points.forEach { (x, y) ->
                drawCircle(color.copy(alpha = 0.35f), 3.5f, Offset((x / xMax).coerceIn(0f, 1f) * w, h - (y / yMax).coerceIn(0f, 1f) * h))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("↑ $yLabel", fontSize = 11.sp, color = AppColors.Muted)
            Spacer(Modifier.weight(1f))
            Text("$xLabel →", fontSize = 11.sp, color = AppColors.Muted)
        }
    }
}

/** Barras horizontais com rótulo e porcentagem. */
@Composable
fun HistogramRows(rows: List<Triple<String, Float, Color>>) {
    val max = rows.maxOfOrNull { it.second }?.takeIf { it > 0f } ?: 1f
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { (label, v, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 12.sp, color = AppColors.Text, modifier = Modifier.width(86.dp), fontFamily = Mono)
                Box(Modifier.weight(1f).height(14.dp)) {
                    Box(Modifier.fillMaxWidth(v / max).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(c))
                }
                Text("%.0f%%".format(v), fontSize = 12.sp, color = AppColors.Muted, fontFamily = Mono,
                    modifier = Modifier.width(44.dp).padding(start = 6.dp))
            }
        }
    }
}

/** Conjunto de análises úteis a partir de uma série de amostras (ao vivo ou de uma sessão gravada). */
@Composable
fun EngineAnalyses(samples: List<TelemetrySample>, columns: Int = 1) {
    if (samples.size < 20) {
        Text("Ainda há poucos dados. As análises aparecem depois de alguns segundos conectado ao carro.",
            color = AppColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
        return
    }
    val t0 = samples.first().timestampMs; val t1 = samples.last().timestampMs
    fun series(c: Channel) = downsample(samples.mapNotNull { s -> s[c]?.let { s.timestampMs to it } }, 400)
    val running = samples.filter { (it[Channel.RPM] ?: 0f) > 500f }

    val cards = mutableListOf<@Composable () -> Unit>()

    // 1. Correções de combustível
    // Gravações antigas trazem LTFT = -100% em ECUs sem correção longa: trata como ausente.
    fun ltftOf(s: com.monitorveicular.hondash.model.TelemetrySample) = s[Channel.LTFT]?.takeIf { it > -99f }
    val stft = series(Channel.STFT)
    val ltft = downsample(samples.mapNotNull { s -> ltftOf(s)?.let { s.timestampMs to it } }, 400)
    if (stft.isNotEmpty() || ltft.isNotEmpty()) cards += {
        val avgL = running.mapNotNull { ltftOf(it) }.average().takeIf { !it.isNaN() }
        val avgS = running.mapNotNull { it[Channel.STFT] }.average().takeIf { !it.isNaN() }
        val total = (avgL ?: 0.0) + (avgS ?: 0.0)
        val verdict = when {
            avgL == null && avgS == null -> "Sem dados de correção."
            total > 10 -> "A ECU está adicionando %.0f%% de combustível em média: sinal de mistura pobre (entrada falsa de ar, bomba ou bicos).".format(total)
            total < -10 -> "A ECU está tirando %.0f%% de combustível em média: sinal de mistura rica (bicos pingando, pressão alta).".format(-total)
            else -> "Correção total média de %+.1f%%: mistura dentro do normal (±10%%).".format(total)
        }
        AnalysisCard("Correções de combustível", verdict) {
            val lines = buildList { if (stft.isNotEmpty()) add(stft to AppColors.Blue); if (ltft.isNotEmpty()) add(ltft to AppColors.Amber) }
            MultiLineChart(lines, t0, t1, -30f, 30f, refs = listOf(-10f, 0f, 10f))
            Legend(buildList {
                if (stft.isNotEmpty()) add("Curta (STFT)" to AppColors.Blue)
                if (ltft.isNotEmpty()) add("Longa (LTFT)" to AppColors.Amber) else add("Longa: esta ECU não informa" to AppColors.Muted)
            })
        }
    }

    // 2. Sonda O2
    val o2 = running.mapNotNull { it[Channel.O2V] }
    if (o2.size > 20) cards += {
        val rich = o2.count { it > 0.45f } * 100f / o2.size
        var switches = 0
        for (i in 1 until o2.size) if ((o2[i - 1] > 0.45f) != (o2[i] > 0.45f)) switches++
        val secs = ((running.last().timestampMs - running.first().timestampMs) / 1000f).coerceAtLeast(1f)
        val hz = switches / secs
        val verdict = when {
            hz < 0.1f -> "A sonda quase não oscila (%.2f trocas/s). Em malha fechada ela deveria alternar rica/pobre: pode estar fraca ou o motor está frio.".format(hz)
            else -> "Oscilando %.1f vezes/s, %.0f%% do tempo rica. Sonda respondendo.".format(hz, rich)
        }
        AnalysisCard("Sonda lambda (O2)", verdict) {
            MultiLineChart(listOf(series(Channel.O2V) to AppColors.Teal), t0, t1, 0f, 1.1f, refs = listOf(0.45f))
            Legend(listOf("Tensão (V), linha = 0,45 V" to AppColors.Teal))
        }
    }

    // 3. Mapa de carga RPM × MAP
    val load = running.mapNotNull { s -> val r = s[Channel.RPM]; val m = s[Channel.MAP]; if (r != null && m != null) r to m * 100f else null }
    if (load.size > 20) cards += {
        val pts = if (load.size > 1500) load.filterIndexed { i, _ -> i % (load.size / 1500 + 1) == 0 } else load
        val high = load.count { it.second > 80f } * 100f / load.size
        AnalysisCard("Mapa de carga (rotação × MAP)", "Cada ponto é um instante. %.0f%% do tempo com carga alta (MAP acima de 80 kPa).".format(high)) {
            ScatterChart(pts, xMax = 9000f, yMax = 110f, color = AppColors.Red, xLabel = "rotação até 9000 rpm", yLabel = "MAP até 110 kPa")
        }
    }

    // 4. Tempo por faixa de rotação
    val rpms = running.mapNotNull { it[Channel.RPM] }
    if (rpms.size > 20) cards += {
        val bands = listOf(0 to 1500, 1500 to 3000, 3000 to 4500, 4500 to 6000, 6000 to 7500, 7500 to 10000)
        val rows = bands.map { (a, b) ->
            val pct = rpms.count { it >= a && it < b } * 100f / rpms.size
            val color = when { a >= 6000 -> AppColors.Red; a >= 4500 -> AppColors.Amber; else -> AppColors.Blue }
            Triple(if (b >= 10000) "${a / 1000f}k+" else "${a / 1000f}-${b / 1000f}k", pct, color)
        }
        val vtecPct = running.count { it.has(Flag.VTEC) } * 100f / running.size
        AnalysisCard("Tempo por faixa de rotação", "VTEC acionado em %.1f%% do tempo com motor ligado.".format(vtecPct)) { HistogramRows(rows) }
    }

    // 5. Temperaturas
    val ect = series(Channel.ECT); val iat = series(Channel.IAT)
    if (ect.isNotEmpty()) cards += {
        val maxE = ect.maxOf { it.second }; val lastE = ect.last().second
        val verdict = when {
            maxE > 100f -> "Motor chegou a %.0f °C. Acima de 100 °C vale conferir ventoinha, radiador e líquido.".format(maxE)
            lastE < 75f -> "Motor ainda frio (%.0f °C). As correções e a sonda só ficam estáveis acima de ~80 °C.".format(lastE)
            else -> "Temperatura estável, máxima de %.0f °C.".format(maxE)
        }
        AnalysisCard("Temperaturas", verdict) {
            MultiLineChart(listOf(ect to AppColors.Red, iat to AppColors.Blue), t0, t1, 0f, 120f, refs = listOf(90f))
            Legend(listOf("Motor (ECT)" to AppColors.Red, "Ar de admissão (IAT)" to AppColors.Blue))
        }
    }

    // 6. Bateria e alternador
    val bat = running.mapNotNull { it[Channel.BAT] }
    if (bat.size > 20) cards += {
        val avg = bat.average().toFloat(); val mn = bat.min()
        val verdict = when {
            avg < 13.2f -> "Média de %.1f V com motor ligado: alternador carregando pouco.".format(avg)
            avg > 14.9f -> "Média de %.1f V: carga alta, confira o regulador.".format(avg)
            else -> "Carga normal: média de %.1f V, mínima de %.1f V.".format(avg, mn)
        }
        AnalysisCard("Bateria com motor ligado", verdict) {
            MultiLineChart(listOf(series(Channel.BAT) to AppColors.Green), t0, t1, 11f, 15.5f, refs = listOf(13.5f))
        }
    }

    // 7. Avanço de ignição e borboleta
    val ign = series(Channel.IGN)
    if (ign.isNotEmpty()) cards += {
        AnalysisCard("Avanço de ignição × acelerador", "Avanço cai quando o acelerador abre; quedas bruscas sem acelerar podem indicar detonação.") {
            MultiLineChart(listOf(ign to AppColors.Purple, series(Channel.TPS).map { it.first to it.second / 2f } to AppColors.Amber), t0, t1, -5f, 50f)
            Legend(listOf("Avanço (°)" to AppColors.Purple, "Acelerador (÷2, %)" to AppColors.Amber))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        cards.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { Box(Modifier.weight(1f)) { it() } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
