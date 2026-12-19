package com.example.yourhour.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CozyDarkColorScheme = darkColorScheme(
    primary = TerracottaPrimary,
    onPrimary = CozyBackground,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = WarmCream,
    secondary = WarmSand,
    onSecondary = CozyBackground,
    secondaryContainer = WarmSandContainer,
    onSecondaryContainer = WarmCream,
    tertiary = CalmSage,
    onTertiary = CozyBackground,
    tertiaryContainer = CalmSageContainer,
    onTertiaryContainer = WarmCream,
    background = CozyBackground,
    onBackground = WarmCream,
    surface = CozySurface,
    onSurface = WarmCream,
    surfaceVariant = CozySurfaceHigh,
    onSurfaceVariant = WarmTaupe,
    surfaceContainerLow = CozySurfaceLow,
    surfaceContainer = CozySurface,
    surfaceContainerHigh = CozySurfaceHigh,
    surfaceContainerHighest = CozySurfaceHighest,
    outlineVariant = CozyOutlineVariant,
    error = CozyDanger,
    onError = CozyBackground
)

@Composable
fun YourHourTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CozyDarkColorScheme,
        typography = Typography,
        content = content
    )
}
