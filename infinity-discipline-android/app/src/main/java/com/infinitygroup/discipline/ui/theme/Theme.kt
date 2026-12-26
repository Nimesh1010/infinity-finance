package com.infinitygroup.discipline.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.infinitygroup.discipline.R
import com.infinitygroup.discipline.data.ThemeMode

@Immutable
data class Palette(
    val background: Color,
    val surface: Color,
    val card: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    val text: Color,
    val muted: Color,
    val success: Color,
    val warning: Color,
    val negative: Color,
    /** Eight quiet tones that tell habits apart. */
    val tones: List<Color>,
)

val DarkPalette = Palette(
    background = Color(0xFF101114), surface = Color(0xFF1E2027), card = Color(0xFF242630), line = Color(0xFF343744),
    accent = Color(0xFFC4A882), onAccent = Color(0xFF17140F), text = Color(0xFFE8E4DF), muted = Color(0xFF989BA5),
    success = Color(0xFF58C695), warning = Color(0xFFE5AE56), negative = Color(0xFFE87575),
    tones = listOf(0xFFC4A882, 0xFF8FA6D6, 0xFF7DBFA0, 0xFFA99BD1, 0xFFD69A7E, 0xFF7FB8C4, 0xFFCFBE72, 0xFFC993AC).map { Color(it) },
)

val LightPalette = Palette(
    background = Color(0xFFF5F4F2), surface = Color(0xFFECEAE6), card = Color(0xFFFFFFFF), line = Color(0xFFDAD7D1),
    accent = Color(0xFF7F6236), onAccent = Color(0xFFFFFFFF), text = Color(0xFF1B1C21), muted = Color(0xFF5C606B),
    success = Color(0xFF1C7A50), warning = Color(0xFF8A5A08), negative = Color(0xFFB23A3A),
    tones = listOf(0xFF7F6236, 0xFF46609B, 0xFF2F7A58, 0xFF66559A, 0xFF9C5433, 0xFF2D7180, 0xFF7A6A1B, 0xFF92506D).map { Color(it) },
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

val Display = FontFamily(
    Font(R.font.outfit_light, FontWeight.Light),
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_medium, FontWeight.Medium),
)
val Body = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
)

private fun display(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Display, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Body, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val InfinityType = Typography(
    displayLarge = display(56, 60, FontWeight.Light),
    displayMedium = display(44, 48, FontWeight.Light),
    displaySmall = display(34, 40, FontWeight.Light),
    headlineLarge = display(30, 36),
    headlineMedium = display(26, 32),
    headlineSmall = display(22, 28),
    titleLarge = display(20, 26, FontWeight.Medium),
    titleMedium = body(16, 22, FontWeight.SemiBold),
    titleSmall = body(14, 20, FontWeight.SemiBold),
    bodyLarge = body(16, 24),
    bodyMedium = body(14, 21),
    bodySmall = body(13, 18),
    labelLarge = body(15, 20, FontWeight.SemiBold),
    labelMedium = body(13, 18, FontWeight.Medium),
    labelSmall = body(12, 16, FontWeight.Medium),
)

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun InfinityTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    val p = if (dark) DarkPalette else LightPalette
    val base = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(
            colorScheme = base.copy(
                primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accent, onPrimaryContainer = p.onAccent,
                secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.line, onSecondaryContainer = p.text,
                tertiary = p.accent, onTertiary = p.onAccent, tertiaryContainer = p.line, onTertiaryContainer = p.text,
                background = p.background, onBackground = p.text, surface = p.background, onSurface = p.text,
                surfaceVariant = p.card, onSurfaceVariant = p.muted, surfaceTint = Color.Transparent,
                surfaceContainerLowest = p.background, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
                surfaceContainerHigh = p.card, surfaceContainerHighest = p.card,
                outline = p.muted, outlineVariant = p.line, error = p.negative, onError = p.background,
            ),
            typography = InfinityType,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(24.dp),
            ),
            content = content,
        )
    }
}
