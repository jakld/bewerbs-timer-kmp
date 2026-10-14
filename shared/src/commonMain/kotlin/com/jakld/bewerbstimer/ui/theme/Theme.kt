package com.jakld.bewerbstimer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.jakld.bewerbstimer.settings.ThemeMode

/** Brand colours, identical in both themes. */
object Brand {
    val red = Color(0xFFCC0606)
    val redDark = Color(0xFF990000)
    val green = Color(0xFF1E9E4A)
    val white = Color(0xFFFFFFFF)
}

/** Pure white (light) / pure black (dark) palette with the red brand accent. */
@Immutable
data class AppColors(
    val dark: Boolean,
    val bg: Color,
    /** Text, timer readout and the "running" button. */
    val ink: Color,
    /** Text on an [ink]-coloured button. */
    val onInk: Color,
    val surface: Color,
    val muted: Color,
    val border: Color,
    val connectedPill: Color,
    val disconnectedPill: Color,
)

val LightColors = AppColors(
    dark = false,
    bg = Color(0xFFFFFFFF),
    ink = Color(0xFF141414),
    onInk = Color(0xFFFFFFFF),
    surface = Color(0xFFF6F6F6),
    muted = Color(0xFF7A7A7A),
    border = Color(0xFFE4E4E4),
    connectedPill = Color(0xFFEAF7EF),
    disconnectedPill = Color(0xFFFFF3F3),
)

val DarkColors = AppColors(
    dark = true,
    bg = Color(0xFF000000),
    ink = Color(0xFFFFFFFF),
    onInk = Color(0xFF000000),
    surface = Color(0xFF161616),
    muted = Color(0xFF8E8E8E),
    border = Color(0xFF3A3A3A),
    connectedPill = Color(0xFF0F2A18),
    disconnectedPill = Color(0xFF2A0A0A),
)

val LocalAppColors = staticCompositionLocalOf { LightColors }

/** Resolves [mode] against the system setting. */
@Composable
fun isDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

@Composable
fun BewerbsTimerTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(primary = Brand.red, onPrimary = Brand.white, background = colors.bg, surface = colors.surface, onSurface = colors.ink)
    } else {
        lightColorScheme(primary = Brand.red, onPrimary = Brand.white, background = colors.bg, surface = colors.surface, onSurface = colors.ink)
    }
    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
