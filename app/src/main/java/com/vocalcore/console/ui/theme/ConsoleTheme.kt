package com.vocalcore.console.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object ConsoleColors {
    // Brushed Gunmetal Chassis & Recessed Hardware Surfaces
    val ChassisBg = Color(0xFF0A0C10)
    val PanelBg = Color(0xFF141820)
    val GunmetalMid = Color(0xFF1A1F29)
    val SurfaceElevated = Color(0xFF212734)
    val RecessedWell = Color(0xFF080A0E)
    val OledGlassBg = Color(0xFF05080D)

    // 3D Bevel & Screw Hardware Accents
    val BezelHighlight = Color(0xFF333D4F)
    val BezelBorder = Color(0xFF273040)
    val BezelShadow = Color(0xFF05070A)
    val ScrewMetal = Color(0xFF475569)
    val ScrewSlot = Color(0xFF11151C)

    // Brushed Gold Engraved Owner Nameplate ("IIS NDU")
    val GoldHighlight = Color(0xFFF6D983)
    val GoldMid = Color(0xFFD4A74A)
    val GoldDark = Color(0xFF8C6621)
    val GoldEngravedText = Color(0xFF1C1404)

    // Fader Metallic Cap & Scale
    val FaderCapTop = Color(0xFF9CA8BA)
    val FaderCapMid = Color(0xFF5D687A)
    val FaderCapBottom = Color(0xFF343C4A)

    // Typography
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF9AA7B8)
    val TextMuted = Color(0xFF64748B)

    // Backlit LED & Telemetry Accents
    val CyanAccent = Color(0xFF06B6D4)
    val CyanBright = Color(0xFF22D3EE)
    val EmeraldOptimal = Color(0xFF10B981)
    val LedGreen = Color(0xFF22C55E)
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
