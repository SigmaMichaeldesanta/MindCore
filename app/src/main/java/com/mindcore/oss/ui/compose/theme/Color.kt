package com.mindcore.oss.ui.compose.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Light Scheme (Fallback: Green) — Stitch mindcore_home_light_mode palette
val LightPrimary = Color(0xFF1E6B43)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFB8F3CC)
val LightOnPrimaryContainer = Color(0xFF002110)

val LightSecondary = Color(0xFF4A6353)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFD6E8DB)
val LightOnSecondaryContainer = Color(0xFF0E2015)

val LightTertiary = Color(0xFF396573)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFC2E8FF)
val LightOnTertiaryContainer = Color(0xFF001E2C)

val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF5F7F5)
val LightSurfaceContainer = Color(0xFFEEF1EE)
val LightSurfaceContainerHigh = Color(0xFFE5EAE6)
val LightSurfaceContainerHighest = Color(0xFFDCE2DD)

val LightOnSurface = Color(0xFF181C19)
val LightOnSurfaceVariant = Color(0xFF424943)
val LightOutline = Color(0xFF6E7770)
val LightOutlineVariant = Color(0xFFC2C9C3)

val LightInverseSurface = Color(0xFF2D322E)
val LightInverseOnSurface = Color(0xFFF0F2EF)
val LightInversePrimary = Color(0xFF96D5A7)

val LightError = Color(0xFFBA1A1A)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFFDAD6)
val LightOnErrorContainer = Color(0xFF410002)

// Dark Scheme (Fallback: Green) — Stitch mindcore_home palette
val DarkPrimary = Color(0xFF96D5A7)
val DarkOnPrimary = Color(0xFF00391D)
val DarkPrimaryContainer = Color(0xFF2E6A45)
val DarkOnPrimaryContainer = Color(0xFFB1F1C2)

val DarkSecondary = Color(0xFFB3CDB7)
val DarkOnSecondary = Color(0xFF1F3526)
val DarkSecondaryContainer = Color(0xFF354C3B)
val DarkOnSecondaryContainer = Color(0xFFCFE9D3)

val DarkTertiary = Color(0xFFA0CFDA)
val DarkOnTertiary = Color(0xFF00363E)
val DarkTertiaryContainer = Color(0xFF004D67)
val DarkOnTertiaryContainer = Color(0xFFC2E8FF)

val DarkSurface = Color(0xFF111411)
val DarkSurfaceContainerLowest = Color(0xFF0C0F0C)
val DarkSurfaceContainerLow = Color(0xFF191C19)
val DarkSurfaceContainer = Color(0xFF1D201D)
val DarkSurfaceContainerHigh = Color(0xFF272B27)
val DarkSurfaceContainerHighest = Color(0xFF323632)

val DarkOnSurface = Color(0xFFE1E3DE)
val DarkOnSurfaceVariant = Color(0xFFC0C9BF)
val DarkOutline = Color(0xFF8A938A)
val DarkOutlineVariant = Color(0xFF404941)

val DarkInverseSurface = Color(0xFFE1E3DE)
val DarkInverseOnSurface = Color(0xFF2E312E)
val DarkInversePrimary = Color(0xFF2E6A45)

val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF690005)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

// Rotating RGBY gradient border colors for newly analyzed / opened Memory Card Summary box
val RgbyBorderColors: List<Color> = listOf(
    Color(0xFFEA4335), // Red
    Color(0xFFFBBC05), // Yellow
    Color(0xFF34A853), // Green
    Color(0xFF4285F4), // Blue
    Color(0xFFEA4335)  // Wrap cleanly back to Red
)

val LightGreenColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightSurface,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainerHighest,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceDim = LightSurfaceContainerHighest,
    surfaceBright = LightSurface,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    inversePrimary = LightInversePrimary,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

val DarkGreenColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkSurface,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainerHighest,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceDim = DarkSurface,
    surfaceBright = DarkSurfaceContainerHighest,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    inversePrimary = DarkInversePrimary,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)
