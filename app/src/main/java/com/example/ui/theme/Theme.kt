package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = EditorialAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E293B),
    onPrimaryContainer = Color(0xFFF1F5F9),
    secondary = EditorialMuted,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF262624),
    onSecondaryContainer = Color(0xFFE5E5E2),
    tertiary = EditorialMuted,
    onTertiary = Color.White,
    background = Color(0xFF141413),
    onBackground = Color(0xFFF5F5F3),
    surface = Color(0xFF1C1C1B),
    onSurface = Color(0xFFF5F5F3),
    surfaceVariant = Color(0xFF262624),
    onSurfaceVariant = Color(0xFFA8A8A3),
    outline = Color(0xFF333330),
    outlineVariant = Color(0xFF2B2B28),
    error = EditorialError,
    onError = Color.White
  )

private val LightColorScheme =
  lightColorScheme(
    primary = EditorialAccent,
    onPrimary = Color.White,
    primaryContainer = EditorialAccentSubtle,
    onPrimaryContainer = EditorialCharcoal,
    secondary = EditorialMuted,
    onSecondary = Color.White,
    secondaryContainer = EditorialSurfaceSubtle,
    onSecondaryContainer = EditorialCharcoal,
    tertiary = EditorialMuted,
    onTertiary = Color.White,
    tertiaryContainer = EditorialSurfaceSubtle,
    onTertiaryContainer = EditorialCharcoal,
    background = EditorialBg,
    onBackground = EditorialCharcoal,
    surface = EditorialSurface,
    onSurface = EditorialCharcoal,
    surfaceVariant = EditorialSurfaceSubtle,
    onSurfaceVariant = EditorialMuted,
    surfaceContainer = EditorialSurface,
    surfaceContainerHigh = EditorialSurface,
    surfaceContainerHighest = EditorialSurfaceSubtle,
    surfaceContainerLow = EditorialBg,
    outline = EditorialBorder,
    outlineVariant = EditorialBorder,
    error = EditorialError,
    onError = Color.White
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}

