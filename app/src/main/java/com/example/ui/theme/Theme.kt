package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SheRoadLightColorScheme = lightColorScheme(
    primary = RosePrimary,
    onPrimary = Color.White,
    primaryContainer = RoseContainerLight,
    onPrimaryContainer = OnRoseContainerLight,
    secondary = SafetyTeal,
    onSecondary = Color.White,
    secondaryContainer = SafetyTealLight,
    onSecondaryContainer = OnSafetyTealLight,
    tertiary = PendingAmber,
    onTertiary = Color.White,
    tertiaryContainer = PendingAmberLight,
    onTertiaryContainer = OnPendingAmberLight,
    error = SosCrimson,
    onError = Color.White,
    errorContainer = SosCrimsonLight,
    onErrorContainer = OnSosCrimsonLight,
    background = PorcelainBackground,
    onBackground = InkPlum,
    surface = SurfaceWhite,
    onSurface = InkPlum,
    surfaceVariant = SurfaceVariantBlush,
    onSurfaceVariant = MutedPlum,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = PorcelainBackground,
    surfaceContainer = SurfaceVariantBlush,
    surfaceContainerHigh = SurfaceContainerHighLight,
    outline = OutlinePlum,
    outlineVariant = OutlineVariantPlum
)

private val SheRoadDarkColorScheme = darkColorScheme(
    primary = RosePrimaryDarkTheme,
    onPrimary = OnRosePrimaryDarkTheme,
    primaryContainer = RoseContainerDarkTheme,
    onPrimaryContainer = OnRoseContainerDarkTheme,
    secondary = SafetyTealDarkTheme,
    onSecondary = OnSafetyTealDarkTheme,
    secondaryContainer = SafetyTealContainerDark,
    onSecondaryContainer = SafetyTealLight,
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = PendingAmberLight,
    error = SosCrimsonDarkTheme,
    onError = OnSosCrimsonDarkTheme,
    errorContainer = SosCrimsonContainerDark,
    onErrorContainer = SosCrimsonLight,
    background = DarkBackground,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMutedInk,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

val SheRoadShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SheRoadTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SheRoadDarkColorScheme else SheRoadLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SheRoadTypography,
        shapes = SheRoadShapes,
        content = content
    )
}
