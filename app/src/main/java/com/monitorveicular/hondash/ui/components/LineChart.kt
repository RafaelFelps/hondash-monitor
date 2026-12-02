package com.monitorveicular.hondash.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono

/**
 * Gráfico de linha leve desenhado direto no Canvas (sem bibliotecas), com área preenchida,
 * linhas de grade e linha tracejada opcional de limite (ex.: alerta).
 * [points] = (tempo ms, valor). O eixo X vai de [tStart] a [tEnd].
 */
@Composable
fun LineChart(
    points: List<Pair<Long, Float>>,
    tStart: Long,
    tEnd: Long,
    yMin: Float,
    yMax: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    limit: Float? = null,
) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val w = size.width; val h = size.height
        for (i in 0..3) {
            val y = h * i / 3f
            drawLine(AppColors.Outline, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        val span = (tEnd - tStart).coerceAtLeast(1).toFloat()
        val range = (yMax - yMin).takeIf { it > 0f } ?: 1f
        fun px(t: Long) = (t - tStart) / span * w
        fun py(v: Float) = h - ((v - yMin) / range).coerceIn(0f, 1f) * h
        limit?.let {
            drawLine(AppColors.Red.copy(alpha = 0.7f), Offset(0f, py(it)), Offset(w, py(it)), strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        if (points.size < 2) return@Canvas
        val line = Path(); val area = Path()
        points.forEachIndexed { i, (t, v) ->
            val x = px(t); val y = py(v)
            if (i == 0) { line.moveTo(x, y); area.moveTo(x, h); area.lineTo(x, y) } else { line.lineTo(x, y); area.lineTo(x, y) }
        }
        area.lineTo(px(points.last().first), h); area.close()
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(line, color, style = Stroke(width = 2.5f, join = StrokeJoin.Round))
        val (lt, lv) = points.last()
        drawCircle(color, 5f, Offset(px(lt), py(lv)))
    }
}

/** Cartão com título, valor atual, mín/máx e o gráfico. */
@Composable
fun ChartCard(
    title: String,
    unit: String,
    current: String,
    minText: String,
    maxText: String,
    color: Color,
    modifier: Modifier = Modifier,
    chart: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.Surface).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(color))
            Spacer(Modifier.width(8.dp))
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = AppColors.Text)
            Spacer(Modifier.weight(1f))
            Text(current, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = color)
            Text(" $unit", fontSize = 11.sp, color = AppColors.Muted)
        }
        Spacer(Modifier.height(8.dp))
        chart()
        Row(Modifier.padding(top = 6.dp)) {
            Text("mín $minText", fontSize = 11.sp, color = AppColors.Muted, fontFamily = Mono)
            Spacer(Modifier.weight(1f))
            Text("máx $maxText", fontSize = 11.sp, color = AppColors.Muted, fontFamily = Mono)
        }
    }
}
