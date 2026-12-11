package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.R

private val PlexSans = FontFamily(
  Font(R.font.plex_sans_400, FontWeight.Normal),
  Font(R.font.plex_sans_600, FontWeight.SemiBold),
)
private val PlexMono = FontFamily(Font(R.font.plex_mono_400))

val Typography =
  Typography(
    displayLarge = TextStyle(
      fontFamily = PlexSans,
      fontWeight = FontWeight.Bold,
      fontSize = 28.sp,
      lineHeight = 34.sp,
      letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
      fontFamily = PlexSans,
      fontWeight = FontWeight.SemiBold,
      fontSize = 22.sp,
      lineHeight = 28.sp,
      letterSpacing = (-0.02).em
    ),
    titleMedium = TextStyle(
      fontFamily = PlexSans,
      fontWeight = FontWeight.Medium,
      fontSize = 16.sp,
      lineHeight = 22.sp,
      letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
      fontFamily = PlexSans,
      fontWeight = FontWeight.SemiBold,
      fontSize = 14.sp,
      lineHeight = 18.sp,
      letterSpacing = 0.2.sp
    ),
    bodyLarge = TextStyle(
      fontFamily = PlexSans,
      fontWeight = FontWeight.Normal,
      fontSize = 15.sp,
      lineHeight = 22.sp,
      letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
      fontFamily = PlexSans,
      fontWeight = FontWeight.Normal,
      fontSize = 14.sp,
      lineHeight = 20.sp,
      letterSpacing = 0.1.sp
    ),
    bodySmall = TextStyle(
      fontFamily = PlexSans,
      fontWeight = FontWeight.Normal,
      fontSize = 12.sp,
      lineHeight = 16.sp,
      letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
      fontFamily = PlexSans,
      fontWeight = FontWeight.SemiBold,
      fontSize = 13.sp,
      lineHeight = 18.sp,
      letterSpacing = 0.3.sp
    ),
    labelMedium = TextStyle(
      fontFamily = PlexMono, fontWeight = FontWeight.Normal,
      fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.06.em,
      fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
      fontFamily = PlexMono, fontWeight = FontWeight.Normal,
      fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.06.em,
      fontFeatureSettings = "tnum",
    )
  )
