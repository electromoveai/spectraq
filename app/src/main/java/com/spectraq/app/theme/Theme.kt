package com.spectraq.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightModernColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = WhiteSurface,
    onPrimaryContainer = BrandBlue,
    secondary = ElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = CardBgMuted,
    onSecondaryContainer = BrandBlue,
    tertiary = AmberWarning,
    onTertiary = Color.White,
    background = WhiteCanvas,
    onBackground = TextPrimary,
    surface = WhiteSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardBgMuted,
    onSurfaceVariant = TextSecondary,
    outline = CardBorder,
    error = CrimsonAlert,
    onError = Color.White
)

@Composable
fun SpectraQTheme(
    darkTheme: Boolean = false, // Defaults to clean whitish modern automotive interface
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightModernColorScheme,
        typography = Typography,
        content = content
    )
}
