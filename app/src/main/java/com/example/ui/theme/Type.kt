package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.sp
import com.example.R

private val sans = FontFamily(Font(R.font.plex_sans_400), Font(R.font.plex_sans_600, FontWeight.SemiBold))
private val mono = FontFamily(Font(R.font.plex_mono_400))
val Metadata = TextStyle(fontFamily = mono, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp, fontFeatureSettings = "tnum")
val Typography = Typography(
    headlineLarge = TextStyle(fontFamily = sans, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.64).sp),
    titleLarge = TextStyle(fontFamily = sans, fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = sans, fontSize = 18.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 22.sp),
    labelLarge = Metadata, labelMedium = Metadata, labelSmall = Metadata
)
