package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Editorial Minimal Palette (Things 3 / Linear / Notion inspired)
val EditorialBg = Color(0xFFFBFBFA)           // Warm off-white canvas
val EditorialSurface = Color(0xFFFFFFFF)      // Pure clean white card surface
val EditorialSurfaceSubtle = Color(0xFFF4F4F2)// Slightly tinted surface for headers/chips
val EditorialCharcoal = Color(0xFF1A1A1A)     // Primary text charcoal
val EditorialMuted = Color(0xFF474744)        // Secondary text high-contrast (>7:1 contrast on #FFFFFF/#FBFBFA)
val EditorialLightMuted = Color(0xFF5C5C57)   // Tertiary / placeholder (>5:1 contrast on #FFFFFF/#FBFBFA)
val EditorialBorder = Color(0xFFE5E5E0)       // Ultra-light hairline divider
val EditorialAccent = Color(0xFF2563EB)       // Single restrained accent (clean editorial blue)
val EditorialAccentSubtle = Color(0xFFEFF6FF) // Subtle accent tint
val EditorialSuccess = Color(0xFF10B981)      // Crisp emerald completion
val EditorialError = Color(0xFFEF4444)        // Muted crimson delete

// Backward compatibility aliases
val AccentPrimary = EditorialAccent
val AccentPrimaryContainer = EditorialAccentSubtle
val AccentSecondary = EditorialMuted
val AccentTertiary = EditorialMuted
val PriorityAccent = EditorialAccent
val Priority1Accent = EditorialAccent
val Priority2Accent = EditorialAccent
val Priority3Accent = EditorialAccent
val SuccessGreen = EditorialSuccess
val DangerRed = EditorialError
val Slate950 = EditorialCharcoal
val Slate900 = EditorialCharcoal
val Slate850 = EditorialCharcoal
val Slate800 = EditorialMuted
val Slate700 = EditorialMuted
val Slate600 = EditorialMuted
val Slate400 = EditorialMuted
val Slate200 = EditorialBorder
val Slate50 = EditorialBg

