package com.monitorveicular.hondash.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.UnitPrefs
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.Mono
import kotlin.math.cos
import kotlin.math.sin

/** Conta-giros em arco de 270°, com faixa vermelha a partir de [redline]. */
@Composable
fun RpmGauge(rpm: Float?, redline: Float, max: Float, modifier: Modifier = Modifier, center: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = size.minDimension * 0.07f
            val d = size.minDimension - stroke
            val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
            val start = 135f; val sweep = 270f
            drawArc(AppColors.SurfaceHigh, start, sweep, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
            val redStart = start + sweep * (redline / max)
            drawArc(AppColors.Red.copy(alpha = 0.35f), redStart, start + sweep - redStart, false, tl, Size(d, d), style = Stroke(stroke))
            val frac = ((rpm ?: 0f) / max).coerceIn(0f, 1f)
            val color = if ((rpm ?: 0f) >= redline) AppColors.Red else if (frac > 0.6f) AppColors.Amber else AppColors.Text
            drawArc(color, start, sweep * frac, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
            // Marcas a cada 1000 rpm
            val r = d / 2; val c = Offset(size.width / 2, size.height / 2)
            var k = 0f
            while (k <= max) {
                val a = Math.toRadians((start + sweep * k / max).toDouble())
                val o = Offset(c.x + (r - stroke * 1.2f) * cos(a).toFloat(), c.y + (r - stroke * 1.2f) * sin(a).toFloat())
                val i = Offset(c.x + (r - stroke * 2f) * cos(a).toFloat(), c.y + (r - stroke * 2f) * sin(a).toFloat())
                drawLine(if (k >= redline) AppColors.Red else AppColors.Muted, i, o, strokeWidth = 3f)
                k += 1000f
            }
        }
        center()
    }
}

/** Barra de luzes de troca de marcha: acende progressivamente nos últimos 1500 rpm. */
@Composable
fun ShiftLight(rpm: Float?, shiftAt: Float, modifier: Modifier = Modifier) {
    val leds = 10
    val v = rpm ?: 0f
    val start = shiftAt - 1500f
    val lit = (((v - start) / 1500f) * leds).toInt().coerceIn(0, leds)
    val flash = v >= shiftAt
    Row(modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(leds) { i ->
            val on = flash || i < lit
            val c = when { flash -> AppColors.Blue; i < 4 -> AppColors.Green; i < 7 -> AppColors.Amber; else -> AppColors.Red }
            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(if (on) c else AppColors.SurfaceHigh))
        }
    }
}

/** Bloco de valor com barra horizontal de faixa. */
@Composable
fun ValueTile(channel: Channel, value: Float?, units: UnitPrefs, modifier: Modifier = Modifier, warn: Boolean = false) {
    val frac = value?.let { ((it - channel.min) / (channel.max - channel.min)).coerceIn(0f, 1f) } ?: 0f
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(if (warn) AppColors.Red.copy(alpha = 0.18f) else AppColors.Surface).padding(12.dp),
    ) {
        Text(channel.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = AppColors.Muted, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(units.format(channel, value), fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 26.sp,
                color = if (warn) AppColors.Red else AppColors.Text)
            Text(" " + units.unit(channel), fontSize = 12.sp, color = AppColors.Muted, modifier = Modifier.padding(bottom = 4.dp))
        }
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(AppColors.SurfaceHigh)) {
            Box(Modifier.fillMaxWidth(frac).height(4.dp).background(if (warn) AppColors.Red else AppColors.Blue))
        }
    }
}

@Composable
fun FlagPill(label: String, on: Boolean, onColor: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (on) onColor.copy(alpha = 0.22f) else AppColors.Surface)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) onColor else AppColors.Muted)
    }
}
