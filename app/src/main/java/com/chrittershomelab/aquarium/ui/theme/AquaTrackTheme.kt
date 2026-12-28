package com.chrittershomelab.aquarium.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class StatusPalette(
    val container: Color,
    val accent: Color,
    val content: Color
)

@Immutable
data class AquaTrackStatusColors(
    val optimal: StatusPalette = StatusPalette(
        container = StatusOptimalBg,
        accent = StatusOptimalAccent,
        content = StatusOptimalText
    ),
    val moderate: StatusPalette = StatusPalette(
        container = StatusModerateBg,
        accent = StatusModerateAccent,
        content = StatusModerateText
    ),
    val caution: StatusPalette = StatusPalette(
        container = StatusCautionBg,
        accent = StatusCautionAccent,
        content = StatusCautionText
    ),
    val danger: StatusPalette = StatusPalette(
        container = StatusDangerBg,
        accent = StatusDangerAccent,
        content = StatusDangerText
    ),
    val neutral: StatusPalette = StatusPalette(
        container = StatusNeutralBg,
        accent = StatusNeutralAccent,
        content = StatusNeutralText
    )
)

private val LocalAquaTrackStatusColors = staticCompositionLocalOf { AquaTrackStatusColors() }

val LocalVolumeUnit = staticCompositionLocalOf {
    com.chrittershomelab.aquarium.domain.VolumeUnit.GALLONS
}

val LocalTemperatureUnit = staticCompositionLocalOf {
    com.chrittershomelab.aquarium.domain.TemperatureUnit.FAHRENHEIT
}

private val OceanTealDarkColorScheme = darkColorScheme(
    primary = AquaPrimary,
    onPrimary = OnAquaPrimary,
    primaryContainer = AquaPrimaryContainer,
    onPrimaryContainer = OnAquaPrimaryContainer,
    secondary = SeafoamSecondary,
    onSecondary = OnSeafoamSecondary,
    secondaryContainer = SeafoamSecondaryContainer,
    onSecondaryContainer = OnSeafoamSecondaryContainer,
    tertiary = KelpTertiary,
    onTertiary = OnKelpTertiary,
    tertiaryContainer = KelpTertiaryContainer,
    onTertiaryContainer = OnKelpTertiaryContainer,
    background = OceanAbyss,
    onBackground = FoamWhite,
    surface = OceanDeep,
    onSurface = FoamWhite,
    surfaceVariant = OceanShelf,
    onSurfaceVariant = MistTeal,
    surfaceContainerLowest = OceanAbyss,
    surfaceContainerLow = OceanDeep,
    surfaceContainer = OceanSlate,
    surfaceContainerHigh = OceanShelf,
    surfaceContainerHighest = OceanRidge,
    outline = DeepOutline,
    outlineVariant = SubtleOutline,
    error = CoralError,
    onError = OnCoralError,
    errorContainer = CoralErrorContainer,
    onErrorContainer = OnCoralErrorContainer
)

object AquaTrackThemeTokens {
    val statusColors: AquaTrackStatusColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAquaTrackStatusColors.current
}

/**
 * Dark ocean-teal Material 3 theme designed for high legibility on deep slate/teal surfaces.
 */
@Composable
fun AquaTrackTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalAquaTrackStatusColors provides AquaTrackStatusColors()) {
        MaterialTheme(
            colorScheme = OceanTealDarkColorScheme,
            typography = Typography,
            content = content
        )
    }
}
