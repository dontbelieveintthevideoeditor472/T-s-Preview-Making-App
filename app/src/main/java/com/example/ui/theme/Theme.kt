package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = PhosphorCyan,
    onPrimary = OnPhosphorCyan,
    primaryContainer = PhosphorCyanDim,
    onPrimaryContainer = PhosphorCyan,
    secondary = SignalAmber,
    onSecondary = OnSignalAmber,
    secondaryContainer = SignalAmberDim,
    onSecondaryContainer = SignalAmber,
    tertiary = ChromaMagenta,
    onTertiary = OnChromaMagenta,
    tertiaryContainer = ChromaMagentaDim,
    onTertiaryContainer = ChromaMagenta,
    background = ObsidianBg,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = StudioSurfaceHigh,
    error = ErrorCoral,
    onError = StudioTextPrimary,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorCoral,
)

private val LabLightColorScheme = lightColorScheme(
    primary = LabCyan,
    onPrimary = LabSurface,
    secondary = LabAmber,
    onSecondary = LabSurface,
    tertiary = LabMagenta,
    onTertiary = LabSurface,
    background = LabBg,
    onBackground = LabTextPrimary,
    surface = LabSurface,
    onSurface = LabTextPrimary,
    surfaceVariant = LabSurfaceElevated,
    onSurfaceVariant = LabTextSecondary,
    outline = LabBorder,
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PreviewMakerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else LabLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content,
    )
}
