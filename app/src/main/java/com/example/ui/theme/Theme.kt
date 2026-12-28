package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = GcIndigo,
    onPrimary = GcTextPrimary,
    primaryContainer = GcIndigoContainer,
    onPrimaryContainer = GcOnIndigoContainer,
    secondary = GcCyan,
    onSecondary = GcObsidian,
    secondaryContainer = GcCyanContainer,
    onSecondaryContainer = GcOnCyanContainer,
    tertiary = GcSuccess,
    onTertiary = GcObsidian,
    tertiaryContainer = GcSuccessContainer,
    onTertiaryContainer = GcSuccess,
    background = GcObsidian,
    onBackground = GcTextPrimary,
    surface = GcSurfaceDark,
    onSurface = GcTextPrimary,
    surfaceVariant = GcPanel,
    onSurfaceVariant = GcTextSecondary,
    surfaceContainerLowest = GcObsidian,
    surfaceContainerLow = GcSurfaceDark,
    surfaceContainer = GcPanel,
    surfaceContainerHigh = GcPanelElevated,
    surfaceContainerHighest = GcPanelHigh,
    outline = GcOutline,
    outlineVariant = GcOutlineSubtle,
    error = GcError,
    onError = GcObsidian,
    errorContainer = GcErrorContainer,
    onErrorContainer = GcError
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun GameCubeModStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
