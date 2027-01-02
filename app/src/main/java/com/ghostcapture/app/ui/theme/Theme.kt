package com.ghostcapture.app.ui.theme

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Semantic design tokens supporting both Obsidian Carbon (dark) and Porcelain Slate (light)
 * palettes with WCAG AA+ contrast ratios.
 */
@Immutable
data class GhostColorPalette(
    val bgCanvas: Color,
    val surfaceDefault: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentContainer: Color,
    val onAccent: Color,
    val onAccentContainer: Color,
    val record: Color,
    val recordSubtle: Color,
    val success: Color,
    val successSubtle: Color,
    val warning: Color,
    val warningSubtle: Color,
    val previewBackdrop: Color
)

val DarkGhostColors = GhostColorPalette(
    bgCanvas = Color(0xFF09090B),
    surfaceDefault = Color(0xFF121215),
    surfaceElevated = Color(0xFF1C1C21),
    borderSubtle = Color(0xFF27272A),
    borderStrong = Color(0xFF3F3F46),
    textPrimary = Color(0xFFFAFAFA),
    textSecondary = Color(0xFFA1A1AA),
    textMuted = Color(0xFF71717A),
    accent = Color(0xFF3B82F6),
    accentContainer = Color(0xFF172554),
    onAccent = Color(0xFFFAFAFA),
    onAccentContainer = Color(0xFFDBEAFE),
    record = Color(0xFFEF4444),
    recordSubtle = Color(0xFF2A1215),
    success = Color(0xFF22C55E),
    successSubtle = Color(0xFF0F291A),
    warning = Color(0xFFF59E0B),
    warningSubtle = Color(0xFF2B1F0B),
    previewBackdrop = Color(0xFF000000)
)

val LightGhostColors = GhostColorPalette(
    bgCanvas = Color(0xFFF8FAFC),
    surfaceDefault = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF1F5F9),
    borderSubtle = Color(0xFFE2E8F0),
    borderStrong = Color(0xFFCBD5E1),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    accent = Color(0xFF2563EB),
    accentContainer = Color(0xFFDBEAFE),
    onAccent = Color(0xFFFFFFFF),
    onAccentContainer = Color(0xFF1E3A8A),
    record = Color(0xFFDC2626),
    recordSubtle = Color(0xFFFEE2E2),
    success = Color(0xFF15803D),
    successSubtle = Color(0xFFDCFCE7),
    warning = Color(0xFFB45309),
    warningSubtle = Color(0xFFFEF3C7),
    previewBackdrop = Color(0xFF0F172A)
)

val LocalGhostColors = staticCompositionLocalOf { DarkGhostColors }

object GhostTheme {
    val colors: GhostColorPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalGhostColors.current
}

/** Strict 8pt spacing scale. */
object GhostSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Base = 16.dp
    val Lg = 24.dp
    val Xl = 32.dp
}

/** Standardized corner radii. */
object GhostRadii {
    val Control = 12.dp
    val Card = 16.dp
    val Sheet = 24.dp
    val Pill = 999.dp
}

private val GhostDarkColorScheme = darkColorScheme(
    primary = DarkGhostColors.accent,
    onPrimary = DarkGhostColors.onAccent,
    primaryContainer = DarkGhostColors.accentContainer,
    onPrimaryContainer = DarkGhostColors.onAccentContainer,
    secondary = DarkGhostColors.textPrimary,
    onSecondary = DarkGhostColors.bgCanvas,
    secondaryContainer = DarkGhostColors.surfaceElevated,
    onSecondaryContainer = DarkGhostColors.textPrimary,
    background = DarkGhostColors.bgCanvas,
    onBackground = DarkGhostColors.textPrimary,
    surface = DarkGhostColors.bgCanvas,
    onSurface = DarkGhostColors.textPrimary,
    surfaceVariant = DarkGhostColors.surfaceElevated,
    onSurfaceVariant = DarkGhostColors.textSecondary,
    surfaceContainer = DarkGhostColors.surfaceDefault,
    surfaceContainerLow = DarkGhostColors.bgCanvas,
    surfaceContainerHigh = DarkGhostColors.surfaceElevated,
    outline = DarkGhostColors.borderSubtle,
    outlineVariant = DarkGhostColors.borderSubtle,
    error = DarkGhostColors.record,
    onError = Color.White
)

private val GhostLightColorScheme = lightColorScheme(
    primary = LightGhostColors.accent,
    onPrimary = LightGhostColors.onAccent,
    primaryContainer = LightGhostColors.accentContainer,
    onPrimaryContainer = LightGhostColors.onAccentContainer,
    secondary = LightGhostColors.textPrimary,
    onSecondary = LightGhostColors.bgCanvas,
    secondaryContainer = LightGhostColors.surfaceElevated,
    onSecondaryContainer = LightGhostColors.textPrimary,
    background = LightGhostColors.bgCanvas,
    onBackground = LightGhostColors.textPrimary,
    surface = LightGhostColors.bgCanvas,
    onSurface = LightGhostColors.textPrimary,
    surfaceVariant = LightGhostColors.surfaceElevated,
    onSurfaceVariant = LightGhostColors.textSecondary,
    surfaceContainer = LightGhostColors.surfaceDefault,
    surfaceContainerLow = LightGhostColors.bgCanvas,
    surfaceContainerHigh = LightGhostColors.surfaceElevated,
    outline = LightGhostColors.borderSubtle,
    outlineVariant = LightGhostColors.borderSubtle,
    error = LightGhostColors.record,
    onError = Color.White
)

val TabularNumberStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontFeatureSettings = "tnum"
)

private val GhostTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun GhostCaptureTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkGhostColors else LightGhostColors
    val colorScheme = if (darkTheme) GhostDarkColorScheme else GhostLightColorScheme

    CompositionLocalProvider(LocalGhostColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GhostTypography,
            content = content
        )
    }
}
