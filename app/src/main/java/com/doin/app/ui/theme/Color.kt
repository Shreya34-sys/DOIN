package com.doin.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val CanvasBlack = Color(0xFF0A0A0A)
val SurfaceStandard = Color(0xFF1B1B1B)
val SurfaceActive = Color(0xFF242424)
val DividerSubtle = Color(0xFF2C2C2C)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFAAAAAA)
val TextMuted = Color(0xFF7D7D7D)

val LimeAccent = Color(0xFFC7F431)
val OnLime = Color(0xFF0A0A0A)

val LavenderAccent = Color(0xFFB5A2FF)
val MintAccent = Color(0xFF83E8BC)
val SkyAccent = Color(0xFF83C9FF)
val OrangeAccent = Color(0xFFFFAC69)
val CoralAccent = Color(0xFFFF6868)

// Light fallback tokens preserving DOIN visual identity when Dark Mode is toggled off
val LightCanvas = Color(0xFFF4F5F2)
val LightSurfaceStandard = Color(0xFFFFFFFF)
val LightSurfaceActive = Color(0xFFEBECE7)
val LightDividerSubtle = Color(0xFFDADBD4)
val LightTextPrimary = Color(0xFF0E0E0E)
val LightTextSecondary = Color(0xFF52544E)
val LightTextMuted = Color(0xFF757770)
val LightLimeText = Color(0xFF4C6800)

@Immutable
data class DoinPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surfaceStandard: Color,
    val surfaceActive: Color,
    val dividerSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val lime: Color,
    val limeTextOnSurface: Color,
    val onLime: Color,
    val lavender: Color,
    val mint: Color,
    val sky: Color,
    val orange: Color,
    val coral: Color
)

val DarkDoinPalette = DoinPalette(
    isDark = true,
    canvas = CanvasBlack,
    surfaceStandard = SurfaceStandard,
    surfaceActive = SurfaceActive,
    dividerSubtle = DividerSubtle,
    textPrimary = TextPrimary,
    textSecondary = TextSecondary,
    textMuted = TextMuted,
    lime = LimeAccent,
    limeTextOnSurface = LimeAccent,
    onLime = OnLime,
    lavender = LavenderAccent,
    mint = MintAccent,
    sky = SkyAccent,
    orange = OrangeAccent,
    coral = CoralAccent
)

val LightDoinPalette = DoinPalette(
    isDark = false,
    canvas = LightCanvas,
    surfaceStandard = LightSurfaceStandard,
    surfaceActive = LightSurfaceActive,
    dividerSubtle = LightDividerSubtle,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textMuted = LightTextMuted,
    lime = LimeAccent,
    limeTextOnSurface = LightLimeText,
    onLime = OnLime,
    lavender = Color(0xFF6B53D6),
    mint = Color(0xFF0E8859),
    sky = Color(0xFF1576BD),
    orange = Color(0xFFC26417),
    coral = Color(0xFFD63B3B)
)

val LocalDoinPalette = staticCompositionLocalOf { DarkDoinPalette }
