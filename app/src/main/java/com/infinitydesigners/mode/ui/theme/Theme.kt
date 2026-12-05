package com.infinitydesigners.mode.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class Palette(
    val bg: Color,
    val bg2: Color,
    val card: Color,
    val accent: Color,
    val text: Color,
    val text2: Color,
    val border: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val onAccent: Color,
    val dark: Boolean,
)

val DarkPalette = Palette(
    bg = Color(0xFF0B0E13), bg2 = Color(0xFF131820), card = Color(0xFF1C2330), accent = Color(0xFFC6A76B),
    text = Color(0xFFF1F3F5), text2 = Color(0xFF929CAB), border = Color(0xFF293241),
    success = Color(0xFF4FAE87), warning = Color(0xFFD6A04D), error = Color(0xFFD66B6B), onAccent = Color(0xFF0B0E13), dark = true,
)

val LightPalette = Palette(
    bg = Color(0xFFF6F4F0), bg2 = Color(0xFFEDEAE4), card = Color(0xFFFFFFFF), accent = Color(0xFF9C7E44),
    text = Color(0xFF12161C), text2 = Color(0xFF5C6573), border = Color(0xFFDDD8CE),
    success = Color(0xFF2F8A64), warning = Color(0xFFB07A22), error = Color(0xFFB84A4A), onAccent = Color(0xFFFFFFFF), dark = false,
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

object P {
    val c: Palette @Composable get() = LocalPalette.current
}

private val Sans = FontFamily.SansSerif
private val Serif = FontFamily.Serif

val ModeTypography = Typography(
    displaySmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = 0.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.4.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 1.2.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 1.4.sp),
)

@Composable
fun ModeTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) { "LIGHT" -> false; "SYSTEM" -> isSystemInDarkTheme(); else -> true }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, background = p.bg, onBackground = p.text,
        surface = p.bg2, onSurface = p.text, surfaceVariant = p.card, onSurfaceVariant = p.text2, outline = p.border,
        outlineVariant = p.border, error = p.error, surfaceContainer = p.card, surfaceContainerHigh = p.card,
        surfaceContainerHighest = p.card, surfaceContainerLow = p.bg2, primaryContainer = p.card, onPrimaryContainer = p.text,
        secondaryContainer = p.card, onSecondaryContainer = p.accent,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, background = p.bg, onBackground = p.text,
        surface = p.bg2, onSurface = p.text, surfaceVariant = p.card, onSurfaceVariant = p.text2, outline = p.border,
        outlineVariant = p.border, error = p.error, surfaceContainer = p.card, surfaceContainerHigh = p.card,
        surfaceContainerHighest = p.card, surfaceContainerLow = p.bg2, primaryContainer = p.bg2, onPrimaryContainer = p.text,
        secondaryContainer = p.bg2, onSecondaryContainer = p.accent,
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = ModeTypography, content = content)
    }
}
