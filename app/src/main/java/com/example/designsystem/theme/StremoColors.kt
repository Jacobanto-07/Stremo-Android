package com.example.designsystem.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object StremoColors {
  // Deep navy & obsidian cinema backgrounds
  val Obsidian = Color(0xFF050814)
  val MidnightNavy = Color(0xFF0A1022)
  val SurfaceNavy = Color(0xFF101832)
  val ElevatedNavy = Color(0xFF172244)
  val HighestNavy = Color(0xFF1F2D57)
  val GlassSurface = Color(0xD9101832)

  // Brand accents: Violet & Electric Blue
  val Violet = Color(0xFF8B5CF6)
  val VioletBright = Color(0xFFA78BFA)
  val VioletDeep = Color(0xFF5B21B6)

  val ElectricBlue = Color(0xFF38BDF8)
  val ElectricBlueDeep = Color(0xFF0284C7)
  val CyanGlow = Color(0xFF67E8F9)

  // Text hierarchy
  val TextPrimary = Color(0xFFF8FAFC)
  val TextSecondary = Color(0xFFB8C4DF)
  val TextMuted = Color(0xFF7D8CAE)

  // Outlines & Dividers
  val BorderSubtle = Color(0xFF23325B)
  val BorderBright = Color(0xFF3B4F87)

  // Status semantics
  val StatusActive = Color(0xFF34D399)
  val StatusActiveContainer = Color(0xFF0B3B2E)
  val StatusWarning = Color(0xFFFBBF24)
  val StatusWarningContainer = Color(0xFF3E2C0B)
  val StatusError = Color(0xFFF87171)
  val StatusErrorContainer = Color(0xFF42171A)

  // Reusable cinematic brushes
  val BrandGradient =
    Brush.linearGradient(
      colors = listOf(ElectricBlue, Violet),
    )

  val FocusRingGradient =
    Brush.linearGradient(
      colors = listOf(CyanGlow, ElectricBlue, VioletBright),
    )

  val AtmosphereBackgroundBrush =
    Brush.verticalGradient(
      colors = listOf(Color(0xFF0D1530), MidnightNavy, Obsidian),
    )

  val HeroScrimVertical =
    Brush.verticalGradient(
      colors = listOf(
        Color.Transparent,
        Color(0x66060916),
        Color(0xE6050814),
        Obsidian,
      ),
    )

  val HeroScrimHorizontal =
    Brush.horizontalGradient(
      colors = listOf(
        Color(0xF2050814),
        Color(0xB3070C1D),
        Color(0x33070C1D),
        Color.Transparent,
      ),
    )
}
