package com.infinitydesigners.finance.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.infinitydesigners.finance.core.AlertLevel

object Brand {
    val Emerald = Color(0xFF10B981)
    val EmeraldDeep = Color(0xFF047857)
    val Yellow = Color(0xFFEAB308)
    val Amber = Color(0xFFF59E0B)
    val Orange = Color(0xFFF97316)
    val Red = Color(0xFFEF4444)
    val Navy = Color(0xFF0A192F)
    val Charcoal = Color(0xFF07090D)
    val Card = Color(0xFF111722)
    val CardHigh = Color(0xFF182131)
    val Muted = Color(0xFF8A96A8)
    val Gold = Color(0xFFD4AF37)

    fun level(l: AlertLevel): Color = when (l) {
        AlertLevel.GREEN -> Emerald
        AlertLevel.YELLOW -> Yellow
        AlertLevel.ORANGE -> Orange
        AlertLevel.RED -> Red
        AlertLevel.CRITICAL -> Color(0xFFDC2626)
    }
}

private val Dark = darkColorScheme(
    primary = Brand.Emerald, onPrimary = Color(0xFF00140D),
    primaryContainer = Color(0xFF053B2B), onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF7DA2D6), onSecondary = Color(0xFF051226),
    secondaryContainer = Color(0xFF1A2B45), onSecondaryContainer = Color(0xFFD6E4FA),
    tertiary = Brand.Amber, error = Brand.Red,
    background = Brand.Charcoal, onBackground = Color(0xFFE6EAF0),
    surface = Brand.Charcoal, onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Brand.CardHigh, onSurfaceVariant = Brand.Muted,
    surfaceContainer = Brand.Card, surfaceContainerHigh = Brand.CardHigh, surfaceContainerLow = Color(0xFF0C1119),
    surfaceContainerLowest = Color(0xFF000000), surfaceContainerHighest = Color(0xFF1F2A3D),
    outline = Color(0xFF2A3547), outlineVariant = Color(0xFF1E2736),
)

private val Light = lightColorScheme(
    primary = Brand.EmeraldDeep, onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5), onPrimaryContainer = Color(0xFF022C22),
    secondary = Color(0xFF2C4A75), secondaryContainer = Color(0xFFDCE7F7),
    tertiary = Color(0xFFB45309), error = Color(0xFFB91C1C),
    background = Color(0xFFF6F7F9), surface = Color(0xFFF6F7F9),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEEF1F5), surfaceContainerLow = Color(0xFFFBFCFD),
    surfaceVariant = Color(0xFFE8ECF2), onSurfaceVariant = Color(0xFF5B6678),
    outline = Color(0xFFCBD2DC), outlineVariant = Color(0xFFE2E7EE),
)

private val Type = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.5.sp),
)

@Composable
fun InfinityTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) { "LIGHT" -> false; "SYSTEM" -> isSystemInDarkTheme(); else -> true }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = Type,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(22.dp),
        ),
        content = content,
    )
}
