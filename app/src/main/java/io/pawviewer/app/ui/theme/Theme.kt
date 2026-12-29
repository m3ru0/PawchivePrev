package io.pawviewer.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Paleta principal (Terracotta / Charcoal / Linen)
val Terracotta = Color(0xFFA54E46)
val TerracottaDark = Color(0xFF823932)
val TerracottaSoft = Color(0xFFDEC1BC)

val Charcoal = Color(0xFF28282A)
val CharcoalSurface = Color(0xFF313134)
val CharcoalElevated = Color(0xFF3D3D41)

val Linen = Color(0xFFF4EDDE)
val LinenSurface = Color(0xFFEDE4D1)
val LinenCard = Color(0xFFE7DCC6)
val LinenElevated = Color(0xFFDDD0B6)
val LinenStroke = Color(0xFFCFC0A2)

// Textos semanticos de alto contraste
val TextOnLinen = Charcoal
val TextMutedOnLinen = Color(0xFF635B51)
val TextOnCharcoal = Linen
val TextMutedOnCharcoal = Color(0xFFC9C0AE)

// Tokens de compatibilidad para pantallas oscuras (reproductor/visor) y referencias previas
val ForestGreen = Charcoal
val ForestGreenLight = Terracotta
val WarmSand = Linen
val CharcoalBg = Charcoal
val BorderInk = Charcoal
val BorderSubtle = LinenStroke
val TextPrimary = Linen
val TextSecondary = TextMutedOnCharcoal
val MegaBlue = TerracottaDark
val MediaFireBlue = Terracotta

@Immutable
data class PawColorPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val elevated: Color,
    val stroke: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentDark: Color,
    val accentSoft: Color,
    val accentText: Color,
    val onAccent: Color,
    val pillActive: Color,
    val onPillActive: Color,
    val pillInactive: Color,
    val success: Color,
    val playerBg: Color,
)

private val LightPawPalette = PawColorPalette(
    isDark = false,
    background = Linen,
    surface = LinenSurface,
    card = LinenCard,
    elevated = LinenElevated,
    stroke = LinenStroke,
    textPrimary = Charcoal,
    textSecondary = Color(0xFF433E38),
    textMuted = TextMutedOnLinen,
    accent = Terracotta,
    accentDark = TerracottaDark,
    accentSoft = TerracottaSoft,
    accentText = Terracotta,
    onAccent = Linen,
    pillActive = Charcoal,
    onPillActive = Linen,
    pillInactive = LinenElevated,
    success = Color(0xFF2F6F4E),
    playerBg = Color(0xFF141416),
)

private val DarkPawPalette = PawColorPalette(
    isDark = true,
    background = Color(0xFF161618),
    surface = Color(0xFF1D1D20),
    card = Color(0xFF232327),
    elevated = Color(0xFF2D2D32),
    stroke = Color(0xFF3A3A40),
    textPrimary = Color(0xFFF0E9DB),
    textSecondary = Color(0xFFD8D0C0),
    textMuted = Color(0xFFB3AA9A),
    accent = Color(0xFFB5564D),
    accentDark = Color(0xFF8C3E37),
    accentSoft = Color(0xFF4C2B27),
    accentText = Color(0xFFE07F75),
    onAccent = Color(0xFFF8F1E4),
    pillActive = Color(0xFFF0E9DB),
    onPillActive = Color(0xFF1D1D20),
    pillInactive = Color(0xFF2D2D32),
    success = Color(0xFF6CC088),
    playerBg = Color(0xFF0E0E10),
)

private val LocalPawColors = staticCompositionLocalOf { LightPawPalette }

object PawColors {
    val isDark: Boolean @Composable @ReadOnlyComposable get() = LocalPawColors.current.isDark
    val background: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.background
    val surface: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.surface
    val card: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.card
    val elevated: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.elevated
    val stroke: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.stroke
    val textPrimary: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.textPrimary
    val textSecondary: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.textSecondary
    val textMuted: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.textMuted
    val accent: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.accent
    val accentDark: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.accentDark
    val accentSoft: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.accentSoft
    val accentText: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.accentText
    val onAccent: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.onAccent
    val pillActive: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.pillActive
    val onPillActive: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.onPillActive
    val pillInactive: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.pillInactive
    val success: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.success
    val playerBg: Color @Composable @ReadOnlyComposable get() = LocalPawColors.current.playerBg
}

private val PawLightColors = lightColorScheme(
    primary = Charcoal,
    onPrimary = Linen,
    primaryContainer = LinenCard,
    onPrimaryContainer = Charcoal,
    secondary = Terracotta,
    onSecondary = Linen,
    secondaryContainer = TerracottaSoft,
    onSecondaryContainer = Charcoal,
    tertiary = TerracottaDark,
    onTertiary = Linen,
    background = Linen,
    onBackground = Charcoal,
    surface = Linen,
    onSurface = Charcoal,
    surfaceVariant = LinenCard,
    onSurfaceVariant = TextMutedOnLinen,
    outline = LinenStroke,
    outlineVariant = LinenElevated,
)

private val PawDarkColors = darkColorScheme(
    primary = DarkPawPalette.pillActive,
    onPrimary = DarkPawPalette.onPillActive,
    primaryContainer = DarkPawPalette.card,
    onPrimaryContainer = DarkPawPalette.textPrimary,
    secondary = DarkPawPalette.accent,
    onSecondary = DarkPawPalette.onAccent,
    secondaryContainer = DarkPawPalette.accentSoft,
    onSecondaryContainer = DarkPawPalette.textPrimary,
    tertiary = DarkPawPalette.accentDark,
    onTertiary = DarkPawPalette.onAccent,
    background = DarkPawPalette.background,
    onBackground = DarkPawPalette.textPrimary,
    surface = DarkPawPalette.surface,
    onSurface = DarkPawPalette.textPrimary,
    surfaceVariant = DarkPawPalette.card,
    onSurfaceVariant = DarkPawPalette.textMuted,
    outline = DarkPawPalette.stroke,
    outlineVariant = DarkPawPalette.elevated,
)

private val PawTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 23.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.6.sp,
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.1.sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.2.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.3.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.5.sp,
    ),
)

@Composable
fun PawViewerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPawPalette else LightPawPalette
    val colorScheme = if (darkTheme) PawDarkColors else PawLightColors

    CompositionLocalProvider(LocalPawColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PawTypography,
            content = content,
        )
    }
}
