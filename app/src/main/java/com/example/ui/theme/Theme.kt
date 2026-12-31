package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioAmber,
    onPrimary = StudioBg,
    primaryContainer = StudioAmberSoft,
    onPrimaryContainer = StudioAmber,
    secondary = StudioEmerald,
    onSecondary = StudioBg,
    secondaryContainer = StudioEmeraldSoft,
    onSecondaryContainer = StudioEmerald,
    tertiary = StudioCyan,
    onTertiary = StudioBg,
    tertiaryContainer = StudioCyanSoft,
    onTertiaryContainer = StudioCyan,
    error = StudioCrimson,
    onError = TextPrimary,
    errorContainer = StudioCrimsonSoft,
    onErrorContainer = StudioCrimson,
    background = StudioBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = AppTypography,
        shapes = StudioShapes,
        content = content
    )
}
