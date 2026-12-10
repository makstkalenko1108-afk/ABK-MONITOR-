package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val SkyRadarColorScheme = darkColorScheme(
    primary = RadarCyan,
    onPrimary = RadarDeepBg,
    primaryContainer = RadarCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = RadarTeal,
    onSecondary = RadarDeepBg,
    secondaryContainer = RadarSurfaceHighlight,
    onSecondaryContainer = TextPrimary,
    tertiary = ThreatUavAmber,
    onTertiary = RadarDeepBg,
    background = RadarDeepBg,
    onBackground = TextPrimary,
    surface = RadarSurface,
    onSurface = TextPrimary,
    surfaceVariant = RadarSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = RadarBorderSubtle,
    outlineVariant = RadarBorderBright,
    error = ThreatBallisticRed,
    onError = TextPrimary
)

val SkyRadarShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SkyRadarTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SkyRadarColorScheme,
        typography = SkyRadarTypography,
        shapes = SkyRadarShapes,
        content = content
    )
}
