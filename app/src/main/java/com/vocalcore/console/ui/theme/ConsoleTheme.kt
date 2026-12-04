package com.vocalcore.console.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object ConsoleColors {
    val ChassisBg = Color(0xFF07090D)
    val PanelBg = Color(0xFF10141D)
    val SurfaceElevated = Color(0xFF161C27)
    val BezelBorder = Color(0xFF232C3C)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val CyanAccent = Color(0xFF06B6D4)
    val CyanBright = Color(0xFF22D3EE)
    val EmeraldOptimal = Color(0xFF10B981)
    val AmberWarn = Color(0xFFF59E0B)
    val CrimsonClip = Color(0xFFEF4444)
    val VioletDoubler = Color(0xFF8B5CF6)
}

private val ConsoleDarkScheme = darkColorScheme(
    primary = ConsoleColors.CyanAccent,
    secondary = ConsoleColors.EmeraldOptimal,
    tertiary = ConsoleColors.AmberWarn,
    background = ConsoleColors.ChassisBg,
    surface = ConsoleColors.PanelBg,
    surfaceVariant = ConsoleColors.SurfaceElevated,
    onPrimary = Color(0xFF041014),
    onBackground = ConsoleColors.TextPrimary,
    onSurface = ConsoleColors.TextPrimary,
    onSurfaceVariant = ConsoleColors.TextSecondary,
    error = ConsoleColors.CrimsonClip
)

@Composable
fun VocalCoreConsoleTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ConsoleDarkScheme,
        content = content
    )
}
