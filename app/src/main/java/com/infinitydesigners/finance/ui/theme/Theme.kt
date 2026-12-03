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

/** Obsidian & Emerald palette. */
object Brand {
    // Surfaces
    val Obsidian = Color(0xFF090E14)      // main background
    val Card = Color(0xFF111B28)          // card background
    val Surface2 = Color(0xFF1C2938)      // secondary surface / secondary button
    val Border = Color(0xFF263445)        // borders & dividers
    val NavBg = Color(0xFF0D141E)

    // Brand & accents
    val Emerald = Color(0xFF10B981)       // primary, income, positive balance, safe
    val Gold = Color(0xFFD4B478)          // champagne gold accent, fixed deposits
    val Blue = Color(0xFF60A5FA)          // investments, money market
    val Savings = Color(0xFF34D399)
    val Expense = Color(0xFFEF4444)
    val Orange = Color(0xFFF97316)        // emergency expenses

    // Budget status
    val Yellow = Color(0xFFEAB308)        // caution 50–74%
    val Amber = Color(0xFFF59E0B)         // warning 75–89%
    val Red = Color(0xFFEF4444)           // danger 90–99%
    val Critical = Color(0xFFDC2626)      // 100%+ and destructive

    // Alert backgrounds
    val SuccessBg = Color(0xFF052E24)
    val WarningBg = Color(0xFF352510)
    val CriticalBg = Color(0xFF450A0A)

    // Text
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val Muted = Color(0xFF64748B)

    // Premium gradient
    val HeroTop = Color(0xFF090E14)
    val HeroBottom = Color(0xFF142638)

    fun level(l: AlertLevel): Color = when (l) {
        AlertLevel.GREEN -> Emerald
        AlertLevel.YELLOW -> Yellow
        AlertLevel.ORANGE -> Amber
        AlertLevel.RED -> Red
        AlertLevel.CRITICAL -> Critical
    }

    fun levelBg(l: AlertLevel): Color = when (l) {
        AlertLevel.GREEN -> SuccessBg
        AlertLevel.YELLOW, AlertLevel.ORANGE -> WarningBg
        else -> CriticalBg
    }
}

private val Dark = darkColorScheme(
    primary = Brand.Emerald, onPrimary = Color(0xFF03251C),
    primaryContainer = Brand.SuccessBg, onPrimaryContainer = Brand.Savings,
    secondary = Brand.Gold, onSecondary = Color(0xFF2A2110),
    secondaryContainer = Brand.Surface2, onSecondaryContainer = Brand.TextPrimary,
    tertiary = Brand.Blue, onTertiary = Color(0xFF0B1B33),
    error = Brand.Critical, onError = Color.White, errorContainer = Brand.CriticalBg, onErrorContainer = Color(0xFFFECACA),
    background = Brand.Obsidian, onBackground = Brand.TextPrimary,
    surface = Brand.Obsidian, onSurface = Brand.TextPrimary,
    surfaceVariant = Brand.Surface2, onSurfaceVariant = Brand.TextSecondary,
    surfaceContainer = Brand.Card, surfaceContainerHigh = Brand.Surface2, surfaceContainerLow = Brand.NavBg,
    surfaceContainerLowest = Brand.Obsidian, surfaceContainerHighest = Brand.Border,
    outline = Brand.Border, outlineVariant = Brand.Border,
    inverseSurface = Brand.TextPrimary, inverseOnSurface = Brand.Obsidian, inversePrimary = Color(0xFF047857),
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
    val dark = when (mode) { "LIGHT" -> false; "SYSTEM" -> isSystemInDarkTheme(); else -> true }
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
