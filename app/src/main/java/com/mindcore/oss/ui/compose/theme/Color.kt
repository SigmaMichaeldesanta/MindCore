package com.mindcore.oss.ui.compose.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Material palette generated from seed #03516B (vibrant scheme, 2025 color spec).
// Light scheme values from "recolorize App.txt".
val LightPrimary = Color(0xFF006382)
val LightOnPrimary = Color(0xFFE6F5FF)
val LightPrimaryContainer = Color(0xFF00C4FF)
val LightOnPrimaryContainer = Color(0xFF00394D)
val LightInversePrimary = Color(0xFF00C4FF)

val LightSecondary = Color(0xFF00618D)
val LightOnSecondary = Color(0xFFE9F4FF)
val LightSecondaryContainer = Color(0xFFA4D8FF)
val LightOnSecondaryContainer = Color(0xFF004C6F)

val LightTertiary = Color(0xFF4551B7)
val LightOnTertiary = Color(0xFFF3F1FF)
val LightTertiaryContainer = Color(0xFFA1AAFF)
val LightOnTertiaryContainer = Color(0xFF13208B)

val LightBackground = Color(0xFFF1F7FF)
val LightOnBackground = Color(0xFF00324B)
val LightSurface = Color(0xFFF1F7FF)
val LightOnSurface = Color(0xFF00324B)
val LightSurfaceVariant = Color(0xFFBDE1FF)
val LightOnSurfaceVariant = Color(0xFF395F7A)
val LightSurfaceTint = Color(0xFF006382)

val LightInverseSurface = Color(0xFF00101B)
val LightInverseOnSurface = Color(0xFFD6E4F0)

val LightError = Color(0xFFB31B25)
val LightOnError = Color(0xFFFFEFEE)
val LightErrorContainer = Color(0xFFFB5151)
val LightOnErrorContainer = Color(0xFF570008)

val LightOutline = Color(0xFF557B97)
val LightOutlineVariant = Color(0xFF8BB2D0)
val LightScrim = Color(0xFF000000)

val LightSurfaceBright = Color(0xFFF1F7FF)
val LightSurfaceContainer = Color(0xFFD4EBFF)
val LightSurfaceContainerHigh = Color(0xFFC9E6FF)
val LightSurfaceContainerHighest = Color(0xFFBDE1FF)
val LightSurfaceContainerLow = Color(0xFFE5F2FF)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceDim = Color(0xFFABDAFF)

val LightPrimaryFixed = Color(0xFF00C4FF)
val LightPrimaryFixedDim = Color(0xFF00B6EC)
val LightOnPrimaryFixed = Color(0xFF00212E)
val LightOnPrimaryFixedVariant = Color(0xFF004359)
val LightSecondaryFixed = Color(0xFFA4D8FF)
val LightSecondaryFixedDim = Color(0xFF82CBFF)
val LightOnSecondaryFixed = Color(0xFF003853)
val LightOnSecondaryFixedVariant = Color(0xFF00567D)
val LightTertiaryFixed = Color(0xFFA1AAFF)
val LightTertiaryFixedDim = Color(0xFF909BFF)
val LightOnTertiaryFixed = Color(0xFF00075B)
val LightOnTertiaryFixedVariant = Color(0xFF1F2B94)

// Dark scheme values from "recolorize App.txt".
val DarkPrimary = Color(0xFF66D0FF)
val DarkOnPrimary = Color(0xFF00445A)
val DarkPrimaryContainer = Color(0xFF00C4FF)
val DarkOnPrimaryContainer = Color(0xFF00394D)
val DarkInversePrimary = Color(0xFF006787)

val DarkSecondary = Color(0xFF2EB5FD)
val DarkOnSecondary = Color(0xFF003047)
val DarkSecondaryContainer = Color(0xFF006491)
val DarkOnSecondaryContainer = Color(0xFFF3F8FF)

val DarkTertiary = Color(0xFF97A1FF)
val DarkOnTertiary = Color(0xFF071685)
val DarkTertiaryContainer = Color(0xFF8692FD)
val DarkOnTertiaryContainer = Color(0xFF000A6A)

val DarkBackground = Color(0xFF00101B)
val DarkOnBackground = Color(0xFFCFE9FF)
val DarkSurface = Color(0xFF00101B)
val DarkOnSurface = Color(0xFFCFE9FF)
val DarkSurfaceVariant = Color(0xFF00293E)
val DarkOnSurfaceVariant = Color(0xFF89B0CE)
val DarkSurfaceTint = Color(0xFF66D0FF)

val DarkInverseSurface = Color(0xFFF6FAFF)
val DarkInverseOnSurface = Color(0xFF325974)

val DarkError = Color(0xFFFF716C)
val DarkOnError = Color(0xFF490006)
val DarkErrorContainer = Color(0xFF9F0519)
val DarkOnErrorContainer = Color(0xFFFFA8A3)

val DarkOutline = Color(0xFF537A96)
val DarkOutlineVariant = Color(0xFF234C66)
val DarkScrim = Color(0xFF000000)

val DarkSurfaceBright = Color(0xFF002F47)
val DarkSurfaceContainer = Color(0xFF001C2C)
val DarkSurfaceContainerHigh = Color(0xFF002235)
val DarkSurfaceContainerHighest = Color(0xFF00293E)
val DarkSurfaceContainerLow = Color(0xFF001523)
val DarkSurfaceContainerLowest = Color(0xFF000000)
val DarkSurfaceDim = Color(0xFF00101B)

val DarkPrimaryFixed = Color(0xFF00C4FF)
val DarkPrimaryFixedDim = Color(0xFF00B6EC)
val DarkOnPrimaryFixed = Color(0xFF00212E)
val DarkOnPrimaryFixedVariant = Color(0xFF004359)
val DarkSecondaryFixed = Color(0xFFA4D8FF)
val DarkSecondaryFixedDim = Color(0xFF82CBFF)
val DarkOnSecondaryFixed = Color(0xFF003853)
val DarkOnSecondaryFixedVariant = Color(0xFF00567D)
val DarkTertiaryFixed = Color(0xFFA1AAFF)
val DarkTertiaryFixedDim = Color(0xFF909BFF)
val DarkOnTertiaryFixed = Color(0xFF00075B)
val DarkOnTertiaryFixedVariant = Color(0xFF1F2B94)

// Rotating RGBY gradient border colors for newly analyzed / opened Memory Card Summary box
val RgbyBorderColors: List<Color> = listOf(
    Color(0xFFEA4335), // Red
    Color(0xFFFBBC05), // Yellow
    Color(0xFF34A853), // Green
    Color(0xFF4285F4), // Blue
    Color(0xFFEA4335)  // Wrap cleanly back to Red
)

val LightBlueColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    inversePrimary = LightInversePrimary,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceTint = LightSurfaceTint,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    scrim = LightScrim,
    surfaceBright = LightSurfaceBright,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceDim = LightSurfaceDim,
    primaryFixed = LightPrimaryFixed,
    primaryFixedDim = LightPrimaryFixedDim,
    onPrimaryFixed = LightOnPrimaryFixed,
    onPrimaryFixedVariant = LightOnPrimaryFixedVariant,
    secondaryFixed = LightSecondaryFixed,
    secondaryFixedDim = LightSecondaryFixedDim,
    onSecondaryFixed = LightOnSecondaryFixed,
    onSecondaryFixedVariant = LightOnSecondaryFixedVariant,
    tertiaryFixed = LightTertiaryFixed,
    tertiaryFixedDim = LightTertiaryFixedDim,
    onTertiaryFixed = LightOnTertiaryFixed,
    onTertiaryFixedVariant = LightOnTertiaryFixedVariant
)

val DarkBlueColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    inversePrimary = DarkInversePrimary,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceTint = DarkSurfaceTint,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    scrim = DarkScrim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceDim = DarkSurfaceDim,
    primaryFixed = DarkPrimaryFixed,
    primaryFixedDim = DarkPrimaryFixedDim,
    onPrimaryFixed = DarkOnPrimaryFixed,
    onPrimaryFixedVariant = DarkOnPrimaryFixedVariant,
    secondaryFixed = DarkSecondaryFixed,
    secondaryFixedDim = DarkSecondaryFixedDim,
    onSecondaryFixed = DarkOnSecondaryFixed,
    onSecondaryFixedVariant = DarkOnSecondaryFixedVariant,
    tertiaryFixed = DarkTertiaryFixed,
    tertiaryFixedDim = DarkTertiaryFixedDim,
    onTertiaryFixed = DarkOnTertiaryFixed,
    onTertiaryFixedVariant = DarkOnTertiaryFixedVariant
)

/**
 * Converts any dark [ColorScheme] (including Material You dynamic palettes) to an OLED black
 * variant by overriding only surface/background/container tones while keeping all accent colors.
 */
fun ColorScheme.toOledBlack(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF06080A),
    surfaceContainer = Color(0xFF0B0E11),
    surfaceContainerHigh = Color(0xFF111519),
    surfaceContainerHighest = Color(0xFF171C21),
    surfaceBright = Color(0xFF1D2228),
    surfaceVariant = Color(0xFF13171C)
)
