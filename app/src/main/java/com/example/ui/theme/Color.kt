package com.example.ui.theme

import androidx.compose.ui.graphics.Color

internal data class TonalPalette(
    val recessed: Color,
    val canvas: Color,
    val elevated: Color,
    val ink: Color,
    val secondaryInk: Color,
    val mutedInk: Color,
    val divider: Color,
)

internal val LightPalette = TonalPalette(
    recessed = Color(0xFFEAECEF), canvas = Color(0xFFF4F5F7), elevated = Color.White,
    ink = Color(0xFF09090B), secondaryInk = Color(0xFF3F3F46),
    mutedInk = Color(0xFF71717A), divider = Color(0xFFE2E5E9),
)

internal val DarkPalette = TonalPalette(
    recessed = Color(0xFF0B0C0E), canvas = Color(0xFF121418), elevated = Color(0xFF1C1F26),
    ink = Color(0xFFF4F5F7), secondaryInk = Color(0xFFA1A1AA),
    mutedInk = Color(0xFF71717A), divider = Color(0xFF272B34),
)
