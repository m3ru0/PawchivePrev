package io.pawviewer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val ForestGreen = Color(0xFF20483A)
val ForestGreenLight = Color(0xFF2E6A55)
val Terracotta = Color(0xFFA8432F)
val WarmSand = Color(0xFFE6D3A3)
val CharcoalBg = Color(0xFF1B1B1B)
val CharcoalSurface = Color(0xFF262626)
val CharcoalElevated = Color(0xFF2F2F2F)
val BorderInk = Color(0xFF101010)
val BorderSubtle = Color(0xFF3E3E3E)
val TextPrimary = Color(0xFFF3EFE6)
val TextSecondary = Color(0xFFB7B0A0)
val MegaBlue = Color(0xFFD9272E)
val MediaFireBlue = Color(0xFF0070F0)

private val PawDarkColors = darkColorScheme(
    primary = ForestGreenLight,
    onPrimary = TextPrimary,
    primaryContainer = ForestGreen,
    onPrimaryContainer = WarmSand,
    secondary = Terracotta,
    onSecondary = TextPrimary,
    secondaryContainer = Color(0xFF4C221A),
    onSecondaryContainer = WarmSand,
    tertiary = WarmSand,
    onTertiary = Color(0xFF1C1912),
    background = CharcoalBg,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    outlineVariant = BorderInk,
)

private val PawTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
)

@Composable
fun PawViewerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PawDarkColors,
        typography = PawTypography,
        content = content,
    )
}
