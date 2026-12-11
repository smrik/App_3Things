package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.example.ui.components.TileShape

private fun ColorScheme.withPalette(p: TonalPalette) = copy(
    primary = p.ink, onPrimary = p.elevated, primaryContainer = p.recessed, onPrimaryContainer = p.ink,
    secondary = p.secondaryInk, onSecondary = p.elevated,
    secondaryContainer = p.elevated, onSecondaryContainer = p.ink,
    tertiary = p.ink, onTertiary = p.elevated, tertiaryContainer = p.recessed, onTertiaryContainer = p.ink,
    background = p.canvas, onBackground = p.ink, surface = p.elevated, onSurface = p.ink,
    surfaceVariant = p.recessed, onSurfaceVariant = p.mutedInk, surfaceTint = p.elevated,
    surfaceContainerLowest = p.recessed, surfaceContainerLow = p.recessed,
    surfaceContainer = p.canvas, surfaceContainerHigh = p.elevated, surfaceContainerHighest = p.elevated,
    inverseSurface = p.ink, inverseOnSurface = p.canvas, inversePrimary = p.canvas,
    outline = p.mutedInk, outlineVariant = p.divider,
)

private val LightColors = lightColorScheme().withPalette(LightPalette)
private val DarkColors = darkColorScheme().withPalette(DarkPalette)

private val StarkShapes = Shapes(TileShape, TileShape, TileShape, TileShape, TileShape)

@Composable
fun MyApplicationTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        shapes = StarkShapes,
        content = content,
    )
}
