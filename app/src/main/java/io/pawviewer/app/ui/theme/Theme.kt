package io.pawviewer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
fun PawViewerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PawLightColors,
        typography = PawTypography,
        content = content,
    )
}
