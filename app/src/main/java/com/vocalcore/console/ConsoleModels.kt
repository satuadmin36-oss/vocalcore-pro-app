package com.vocalcore.console

import androidx.compose.ui.graphics.Color

data class DspSceneParams(
    val name: String = "Autopilot Studio Crystal",
    val autopilotEnabled: Boolean = true,
    val vocalDoublerEnabled: Boolean = true,
    val inputTrimDb: Float = 0f,
    val manualGateThreshDb: Float = -52f,
    val manualHpfHz: Float = 90f,
    val manualDeEsserAmount: Float = 0.55f,
    val manualCompAmount: Float = 0.55f,
    val manualReverbMix: Float = 0.24f,
    val manualDelayMix: Float = 0.10f,
    val manualDoublerAmount: Float = 0.55f,
    val delayBpm: Float = 120f,
    val manualEqDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f)
)

object ConsolePresets {
    val StudioCrystal = DspSceneParams(
        name = "Autopilot Studio Crystal",
        autopilotEnabled = true,
        vocalDoublerEnabled = true,
        inputTrimDb = 0f,
        manualGateThreshDb = -52f,
        manualHpfHz = 90f,
        manualDeEsserAmount = 0.55f,
        manualCompAmount = 0.55f,
        manualReverbMix = 0.26f,
        manualDelayMix = 0.10f,
        manualDoublerAmount = 0.55f,
        delayBpm = 120f,
        manualEqDb = listOf(0.5f, -2.5f, -0.5f, 0.8f, 2.2f, 2.0f)
    )

    val BalladHall = DspSceneParams(
        name = "Ballad Hall",
        autopilotEnabled = false,
        vocalDoublerEnabled = true,
        inputTrimDb = 0f,
        manualGateThreshDb = -54f,
        manualHpfHz = 85f,
        manualDeEsserAmount = 0.60f,
        manualCompAmount = 0.62f,
        manualReverbMix = 0.44f,
        manualDelayMix = 0.20f,
        manualDoublerAmount = 0.68f,
        delayBpm = 78f,
        manualEqDb = listOf(2.0f, -2.0f, 0.0f, 1.0f, 2.0f, 2.8f)
    )

    val PopDangdutBright = DspSceneParams(
        name = "Pop/Dangdut Bright",
        autopilotEnabled = false,
        vocalDoublerEnabled = true,
        inputTrimDb = 0f,
        manualGateThreshDb = -50f,
        manualHpfHz = 98f,
        manualDeEsserAmount = 0.68f,
        manualCompAmount = 0.72f,
        manualReverbMix = 0.30f,
        manualDelayMix = 0.22f,
        manualDoublerAmount = 0.62f,
        delayBpm = 132f,
        manualEqDb = listOf(-0.5f, -3.5f, 0.5f, 1.6f, 3.8f, 3.5f)
    )

    val HostTalkDry = DspSceneParams(
        name = "Host Talk Dry",
        autopilotEnabled = false,
        vocalDoublerEnabled = false,
        inputTrimDb = 0f,
        manualGateThreshDb = -48f,
        manualHpfHz = 105f,
        manualDeEsserAmount = 0.50f,
        manualCompAmount = 0.65f,
        manualReverbMix = 0.02f,
        manualDelayMix = 0.0f,
        manualDoublerAmount = 0.0f,
        delayBpm = 120f,
        manualEqDb = listOf(-1.5f, -3.0f, -1.0f, 1.0f, 2.8f, 1.2f)
    )

    val all = listOf(StudioCrystal, BalladHall, PopDangdutBright, HostTalkDry)
}

data class SoundboardPadConfig(
    val index: Int,
    val label: String,
    val colorHex: Long,
    val loopEnabled: Boolean = false,
    val gain: Float = 1.0f,
    val customFileName: String? = null
)

object DefaultSoundboardPads {
    val initial = listOf(
        SoundboardPadConfig(0, "AIRHORN", 0xFFEF4444),
        SoundboardPadConfig(1, "APPLAUSE", 0xFF10B981),
        SoundboardPadConfig(2, "RIMSHOT", 0xFFF59E0B),
        SoundboardPadConfig(3, "GIFT CHIME", 0xFF06B6D4),
        SoundboardPadConfig(4, "SUB DROP", 0xFF8B5CF6),
        SoundboardPadConfig(5, "TALK BGM", 0xFF3B82F6, loopEnabled = true, gain = 0.65f),
        SoundboardPadConfig(6, "COUNTDOWN", 0xFFEC4899),
        SoundboardPadConfig(7, "OUTRO PAD", 0xFF14B8A6)
    )

    val paletteOptions = listOf(
        Color(0xFFEF4444),
        Color(0xFF10B981),
        Color(0xFFF59E0B),
        Color(0xFF06B6D4),
        Color(0xFF3B82F6),
        Color(0xFF8B5CF6),
        Color(0xFFEC4899),
        Color(0xFF14B8A6)
    )
}
