package com.ghostcapture.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val GhostIndigo = Color(0xFF7C83FF)
val GhostCyan = Color(0xFF38BDF8)
val GhostSurface = Color(0xFF0B0F19)
val GhostSurfaceVariant = Color(0xFF151C2C)
val GhostCard = Color(0xFF1B2438)
val GhostRed = Color(0xFFEF4444)
val GhostGreen = Color(0xFF22C55E)

private val GhostDarkColorScheme = darkColorScheme(
    primary = GhostIndigo,
    onPrimary = Color(0xFF0A0D18),
    primaryContainer = Color(0xFF262D5A),
    onPrimaryContainer = Color(0xFFE0E3FF),
    secondary = GhostCyan,
    onSecondary = Color(0xFF051923),
    secondaryContainer = Color(0xFF103144),
    onSecondaryContainer = Color(0xFFC8EEFF),
    background = GhostSurface,
    onBackground = Color(0xFFF1F5F9),
    surface = GhostSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = GhostSurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainer = GhostCard,
    outline = Color(0xFF334155),
    error = GhostRed,
    onError = Color.White
)

private val GhostTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun GhostCaptureTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GhostDarkColorScheme,
        typography = GhostTypography,
        content = content
    )
}
