package com.monitorveicular.hondash.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AppColors {
    val Background = Color(0xFF0E0F12)
    val Surface = Color(0xFF17191E)
    val SurfaceHigh = Color(0xFF20232A)
    val Outline = Color(0xFF2C3038)
    val Text = Color(0xFFECEDEF)
    val Muted = Color(0xFF8D929C)
    val Red = Color(0xFFE5322D)
    val Amber = Color(0xFFF2A93B)
    val Green = Color(0xFF3CCB7F)
    val Blue = Color(0xFF4EA3FF)
    val Purple = Color(0xFFA97BFF)
    val Teal = Color(0xFF2EC4B6)

    /** Cor fixa por canal, igual em todas as telas. */
    val series = listOf(Red, Blue, Amber, Teal, Green, Purple, Color(0xFFFF7AA8), Color(0xFFB5C34A))
}

private val scheme = darkColorScheme(
    primary = AppColors.Red,
    onPrimary = Color.White,
    secondary = AppColors.Blue,
    background = AppColors.Background,
    onBackground = AppColors.Text,
    surface = AppColors.Surface,
    onSurface = AppColors.Text,
    surfaceVariant = AppColors.SurfaceHigh,
    onSurfaceVariant = AppColors.Muted,
    surfaceContainer = AppColors.Surface,
    surfaceContainerHigh = AppColors.SurfaceHigh,
    outline = AppColors.Outline,
    error = AppColors.Red,
)

val Mono = FontFamily.Monospace

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 56.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.6.sp),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
