package com.monitorveicular.hondash.ui.components

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

/** Barra de luzes de troca de marcha: acende progressivamente nos últimos [range] rpm e pisca no ponto de troca. */
@Composable
fun ShiftLight(rpm: Float?, shiftAt: Float, modifier: Modifier = Modifier, range: Float = 1500f, height: androidx.compose.ui.unit.Dp = 10.dp) {
    val leds = 10
    val (lit, atShift) = com.monitorveicular.hondash.domain.ShiftLightEngine.ledsLit(rpm, shiftAt, range, leds)
    val blink = if (atShift) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "shift")
        t.animateFloat(1f, 0.15f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(90), androidx.compose.animation.core.RepeatMode.Reverse), label = "blink").value
    } else 1f
    Row(modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(leds) { i ->
            val on = atShift || i < lit
            val c = when { atShift -> AppColors.Blue.copy(alpha = blink); i < 4 -> AppColors.Green; i < 7 -> AppColors.Amber; else -> AppColors.Red }
            Box(Modifier.weight(1f).height(height).clip(RoundedCornerShape(3.dp)).background(if (on) c else AppColors.SurfaceHigh))
        }
    }
}

/** Borda piscando em volta da tela inteira no ponto de troca de marcha. */
@Composable
fun ShiftFlashOverlay(active: Boolean, modifier: Modifier = Modifier) {
    if (!active) return
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "flash")
    val a = t.animateFloat(0.85f, 0f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(120), androidx.compose.animation.core.RepeatMode.Reverse), label = "a").value
    Box(modifier.border(10.dp, AppColors.Blue.copy(alpha = a)))
}

/** Bloco de valor com barra horizontal de faixa. */
@Composable
fun ValueTile(channel: Channel, value: Float?, units: UnitPrefs, modifier: Modifier = Modifier, warn: Boolean = false,
              valueSp: Int = 26, padDp: Int = 12, showBar: Boolean = true) {
    val frac = value?.let { ((it - channel.min) / (channel.max - channel.min)).coerceIn(0f, 1f) } ?: 0f
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(if (warn) AppColors.Red.copy(alpha = 0.18f) else AppColors.Surface).padding(padDp.dp),
    ) {
        Text(channel.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = AppColors.Muted, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(units.format(channel, value), fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = valueSp.sp,
                color = if (warn) AppColors.Red else AppColors.Text)
            Text(" " + units.unit(channel), fontSize = 12.sp, color = AppColors.Muted, modifier = Modifier.padding(bottom = 4.dp))
        }
        if (showBar) Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(AppColors.SurfaceHigh)) {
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
