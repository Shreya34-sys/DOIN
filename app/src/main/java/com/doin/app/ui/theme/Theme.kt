package com.doin.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val DarkColorScheme = darkColorScheme(
    primary = LimeAccent,
    onPrimary = OnLime,
    secondary = LavenderAccent,
    onSecondary = OnLime,
    tertiary = MintAccent,
    onTertiary = OnLime,
    background = CanvasBlack,
    onBackground = TextPrimary,
    surface = SurfaceStandard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceActive,
    onSurfaceVariant = TextSecondary,
    outline = DividerSubtle,
    error = CoralAccent,
    onError = OnLime
)

private val LightColorScheme = lightColorScheme(
    primary = LimeAccent,
    onPrimary = OnLime,
    secondary = LightDoinPalette.lavender,
    onSecondary = TextPrimary,
    tertiary = LightDoinPalette.mint,
    onTertiary = TextPrimary,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurfaceStandard,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceActive,
    onSurfaceVariant = LightTextSecondary,
    outline = LightDividerSubtle,
    error = LightDoinPalette.coral,
    onError = TextPrimary
)

@Composable
fun DOINTheme(
    darkTheme: Boolean = true,
    // Dynamic color intentionally disabled so system wallpaper colors never override the DOIN palette
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkDoinPalette else LightDoinPalette
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalDoinPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

object DoinTheme {
    val colors: DoinPalette
        @Composable get() = LocalDoinPalette.current
}
