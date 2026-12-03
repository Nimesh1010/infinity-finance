package com.infinitydesigners.finance.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.infinitydesigners.finance.core.AlertLevel

object Brand {
    val Emerald = Color(0xFF0E9F6E)
    val EmeraldDeep = Color(0xFF047857)
    val Yellow = Color(0xFFCA8A04)
    val Amber = Color(0xFFF59E0B)
    val Orange = Color(0xFFF97316)
    val Red = Color(0xFFEF4444)
    val Navy = Color(0xFF0A192F)
    val Charcoal = Color(0xFF07090D)
    val Card = Color(0xFF111722)
    val CardHigh = Color(0xFF182131)
    val Muted = Color(0xFF8A96A8)
    val Gold = Color(0xFFD4AF37)
    val HeroTop = Color(0xFF0F2A4A)
    val HeroBottom = Color(0xFF1B4373)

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
    primary = Color(0xFF0F2A4A), onPrimary = Color.White,
    primaryContainer = Color(0xFFE3EAF4), onPrimaryContainer = Color(0xFF0A1C33),
    secondary = Color(0xFF0E9F6E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF5EC), onSecondaryContainer = Color(0xFF053B2B),
    tertiary = Color(0xFFB7791F), error = Color(0xFFC62828),
    background = Color(0xFFF3F5F9), onBackground = Color(0xFF0F1B2D),
    surface = Color(0xFFF3F5F9), onSurface = Color(0xFF0F1B2D),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF1F4F8), surfaceContainerLow = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerHighest = Color(0xFFE6EBF2),
    surfaceVariant = Color(0xFFE9EEF5), onSurfaceVariant = Color(0xFF5A6678),
    outline = Color(0xFFCBD3DE), outlineVariant = Color(0xFFE6EBF2),
    inversePrimary = Color(0xFF9DB8DA),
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
    val dark = when (mode) { "DARK" -> true; "SYSTEM" -> isSystemInDarkTheme(); else -> false }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = Type,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(22.dp),
        ),
        content = content,
    )
}
