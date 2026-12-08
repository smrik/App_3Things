package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val light = lightColorScheme(
    background = Color(0xFFF4F5F7), surface = Color.White, surfaceContainerLow = Color(0xFFEAECEF),
    surfaceVariant = Color(0xFFE2E5E9), outlineVariant = Color(0xFFCCD0D6),
    onSurface = Color(0xFF09090B), onBackground = Color(0xFF09090B), primary = Color(0xFF09090B),
    onPrimary = Color.White, onSurfaceVariant = Color(0xFF3F3F46), surfaceContainerHigh = Color.White
)
private val dark = darkColorScheme(
    background = Color(0xFF121418), surface = Color(0xFF1C1F26), surfaceContainerLow = Color(0xFF090A0C),
    surfaceVariant = Color(0xFF262A33), outlineVariant = Color(0xFF3B424D),
    onSurface = Color(0xFFF4F5F7), onBackground = Color(0xFFF4F5F7), primary = Color(0xFFF4F5F7),
    onPrimary = Color(0xFF121418), onSurfaceVariant = Color(0xFFA1A1AA), surfaceContainerHigh = Color(0xFF1C1F26)
)

@Composable
fun MyApplicationTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val corner = RoundedCornerShape(2.dp)
    MaterialTheme(
        colorScheme = if (darkTheme) dark else light,
        typography = Typography,
        shapes = Shapes(corner, corner, corner, corner, corner),
        content = content
    )
}
