package com.ab.editor.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AbDarkColorScheme = darkColorScheme(
    primary = AbCyan,
    onPrimary = AbBackground,
    primaryContainer = AbCyanContainer,
    onPrimaryContainer = AbCyanBright,
    secondary = AbTeal,
    onSecondary = AbBackground,
    secondaryContainer = AbSurfaceElevated,
    onSecondaryContainer = AbTextPrimary,
    tertiary = AbWarmGold,
    onTertiary = AbBackground,
    background = AbBackground,
    onBackground = AbTextPrimary,
    surface = AbSurface,
    onSurface = AbTextPrimary,
    surfaceVariant = AbSurfaceElevated,
    onSurfaceVariant = AbTextSecondary,
    surfaceContainerLowest = AbBackground,
    surfaceContainerLow = AbSurface,
    surfaceContainer = AbSurfaceElevated,
    surfaceContainerHigh = AbSurfaceHighest,
    surfaceContainerHighest = AbSurfaceHighest,
    outline = AbBorder,
    outlineVariant = AbBorderHighlight,
    error = AbError,
    onError = AbBackground
)

val AbShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ABEditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AbDarkColorScheme,
        typography = AbTypography,
        shapes = AbShapes,
        content = content
    )
}
