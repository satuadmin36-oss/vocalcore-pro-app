package com.vocalcore.console.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.ConsolePresets
import com.vocalcore.console.ConsoleViewModel
import com.vocalcore.console.audio.RecordingFormat
import com.vocalcore.console.ui.components.BroadcastMetersPanel
import com.vocalcore.console.ui.components.FaderDbScaleRail
import com.vocalcore.console.ui.components.HardwareChassisPanel
import com.vocalcore.console.ui.components.HardwarePushButton
import com.vocalcore.console.ui.components.HardwareRockerSwitch
import com.vocalcore.console.ui.components.HardwareVerticalFader
import com.vocalcore.console.ui.components.ManualOverrideDialog
import com.vocalcore.console.ui.components.OwnerNameplateBadge
import com.vocalcore.console.ui.components.OwnerPhotoEqualizerBadge
import com.vocalcore.console.ui.components.OwnerRenameDialog
import com.vocalcore.console.ui.components.RecordingsListDialog
import com.vocalcore.console.ui.components.RotaryDspKnob
import com.vocalcore.console.ui.components.SoundboardPanel
import com.vocalcore.console.ui.components.SpectrumAnalyzerCanvas
import com.vocalcore.console.ui.theme.ConsoleColors
import kotlin.math.abs

@Composable
fun ConsoleScreen(
    viewModel: ConsoleViewModel,
    onRequestImportPadAudio: (Int) -> Unit,
    onPickOwnerPhoto: () -> Unit,
    onPickConsoleWallpaper: () -> Unit
) {
    val context = LocalContext.current
    val ownerName by viewModel.ownerName.collectAsState()
    val ownerAvatar by viewModel.ownerAvatarBitmap.collectAsState()
    val consoleWallpaper by viewModel.consoleWallpaperBitmap.collectAsState()
    val enginePowerOn by viewModel.enginePowerOn.collectAsState()
    val fxEqEnabled by viewModel.fxEqEnabled.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val actionFeed by viewModel.actionFeed.collectAsState()
    val scene by viewModel.sceneParams.collectAsState()
    val morphRatio by viewModel.morphRatio.collectAsState()
    val masterGain by viewModel.masterOutputGain.collectAsState()
    val vocalMute by viewModel.vocalMute.collectAsState()
    val controlsLocked by viewModel.controlsLocked.collectAsState()
    val sbGain by viewModel.soundboardMasterGain.collectAsState()
    val pads by viewModel.pads.collectAsState()
    val usbRoute by viewModel.usbRouteState.collectAsState()
    val batteryTemp by viewModel.batteryTempC.collectAsState()
    val recorder by viewModel.recorderState.collectAsState()
    val manualOpen by viewModel.manualDrawerOpen.collectAsState()
    val recordingsOpen by viewModel.recordingsDialogOpen.collectAsState()
    val nativeStatus by viewModel.nativeStatusMessage.collectAsState()
    var renameDialogOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ConsoleColors.ChassisBg)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // 1. TOP CHASSIS TELEMETRY BAR (Designed to fit 20:9 landscape with zero clipping)
        HardwareChassisPanel(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            cornerRadius = 7.dp,
            showScrews = true
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Live EQ Owner Photo + Brand + Editable Gold Owner Badge + Compact USB OTG Pill
                Row(
                    modifier = Modifier.weight(0.39f, fill = false),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OwnerPhotoEqualizerBadge(
                        avatarBitmap = ownerAvatar,
                        fftBands = telemetry.procFftBands,
                        outputPeakDbfs = telemetry.outputPeakDbfs,
                        onClick = onPickOwnerPhoto
                    )
                    Text(
                        text = "VOCALCORE",
                        color = ConsoleColors.TextPrimary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    OwnerNameplateBadge(
                        ownerName = ownerName,
                        onClick = { renameDialogOpen = true }
                    )

                    Row(
                        modifier = Modifier
                            .widthIn(max = 82.dp)
                            .background(
                                if (usbRoute.usbConnected) Color(0xFF0A2A22) else Color(0xFF281E0E),
                                RoundedCornerShape(4.dp)
                            )
                            .border(
                                1.dp,
                                if (usbRoute.usbConnected) ConsoleColors.EmeraldOptimal else ConsoleColors.AmberWarn,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { viewModel.reconnectUsb() }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Usb,
                            contentDescription = "USB OTG",
                            tint = if (usbRoute.usbConnected) ConsoleColors.EmeraldOptimal else ConsoleColors.AmberWarn,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = if (usbRoute.usbConnected) usbRoute.deviceName else "USB OTG",
                            color = if (usbRoute.usbConnected) ConsoleColors.EmeraldOptimal else ConsoleColors.AmberWarn,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Center: Compact Recessed Telemetry Strip
                Row(
                    modifier = Modifier
                        .background(ConsoleColors.OledGlassBg, RoundedCornerShape(4.dp))
                        .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryMetric("LAT", String.format("%.1fms", telemetry.roundTripLatencyMs), ConsoleColors.CyanBright)
                    TelemetryMetric("RATE", "${telemetry.sampleRate / 1000}k", ConsoleColors.TextPrimary)
                    TelemetryMetric("BUF", "${telemetry.bufferFrames}f", ConsoleColors.TextPrimary)
                    TelemetryMetric("CPU", String.format("%.0f%%", telemetry.cpuDspLoadPercent), ConsoleColors.EmeraldOptimal)
                    TelemetryMetric(
                        "TMP",
                        String.format("%.0f°C", batteryTemp),
                        if (batteryTemp > 41f) ConsoleColors.AmberWarn else ConsoleColors.TextSecondary
                    )
                }

                // Right: Hardware POWER & FX/EQ Rocker Switches + Autopilot, Tweak & Lock Keys
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HardwareRockerSwitch(
                        label = "PWR",
                        isOn = enginePowerOn,
                        onLedColor = ConsoleColors.EmeraldOptimal,
                        offLedColor = ConsoleColors.CrimsonClip,
                        onToggle = { viewModel.toggleEnginePower() }
                    )
                    HardwareRockerSwitch(
                        label = "FX/EQ",
                        isOn = fxEqEnabled,
                        onLedColor = ConsoleColors.CyanBright,
                        offLedColor = ConsoleColors.AmberWarn,
                        enabled = !controlsLocked,
                        onToggle = { viewModel.toggleFxEq() }
                    )
                    HardwarePushButton(
                        label = if (scene.autopilotEnabled) "AUTO" else "MANUAL",
                        active = scene.autopilotEnabled,
                        ledColor = if (scene.autopilotEnabled) ConsoleColors.EmeraldOptimal else ConsoleColors.AmberWarn,
                        enabled = !controlsLocked,
                        onClick = { viewModel.toggleAutopilot() },
                        height = 26.dp
                    )
                    HardwarePushButton(
                        label = "TWEAK",
                        active = manualOpen,
                        ledColor = ConsoleColors.CyanBright,
                        enabled = !controlsLocked,
                        onClick = { viewModel.setManualDrawerOpen(true) },
                        height = 26.dp
                    )
                    HardwarePushButton(
                        label = if (controlsLocked) "LOCKD" else "LOCK",
                        active = controlsLocked,
                        ledColor = ConsoleColors.CrimsonClip,
                        onClick = { viewModel.toggleControlsLocked() },
                        height = 26.dp
                    )
                }
            }
        }

        if (nativeStatus != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2B1317), RoundedCornerShape(5.dp))
                    .border(1.dp, ConsoleColors.CrimsonClip, RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = nativeStatus ?: "",
                    color = Color(0xFFFCA5A5),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "RETRY / DISMISS",
                    color = ConsoleColors.CyanBright,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clickable {
                        viewModel.dismissNativeStatusMessage()
                        viewModel.reconnectUsb()
                    }
                )
            }
        }

        // 2. MAIN 4-BAY PHYSICAL HARDWARE MIXER SURFACE
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // BAY 1 (Left 43%): Recessed Glass OLED FFT + 7 Rotary DSP Knobs + Scene Morph
            Column(
                modifier = Modifier
                    .weight(0.43f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SpectrumAnalyzerCanvas(
                    telemetry = telemetry,
                    actionFeed = actionFeed,
                    wallpaperBitmap = consoleWallpaper,
                    fxEqEnabled = fxEqEnabled,
                    enginePowerOn = enginePowerOn,
                    onPickWallpaper = onPickConsoleWallpaper,
                    onRemoveWallpaper = { viewModel.removeConsoleWallpaper() },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )

                // 7 Interactive Rotary DSP Knobs (live Autopilot readout + manual drag override)
                HardwareChassisPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp),
                    cornerRadius = 7.dp,
                    showScrews = false
                ) {
                    val isAuto = scene.autopilotEnabled
                    val gainNorm = ((scene.inputTrimDb + 12f) / 24f).coerceIn(0f, 1f)
                    val dispHpf = if (isAuto) telemetry.activeHpfHz else scene.manualHpfHz
                    val hpfNorm = ((dispHpf - 60f) / 80f).coerceIn(0f, 1f)
                    val dispComp = if (isAuto) (abs(telemetry.compGainReductionDb) / 14f).coerceIn(0.25f, 1f) else scene.manualCompAmount
                    val dispDeEss = if (isAuto) (abs(telemetry.deEsserGainReductionDb) / 9f).coerceIn(0.2f, 1f) else scene.manualDeEsserAmount
                    val dispRev = if (isAuto) telemetry.activeReverbMix else scene.manualReverbMix
                    val dispDel = if (isAuto) telemetry.activeDelayMix else scene.manualDelayMix
                    val dispDbl = if (!scene.vocalDoublerEnabled) 0f else if (isAuto) (0.25f + telemetry.singingConfidence * 0.55f) else scene.manualDoublerAmount

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RotaryDspKnob(
                            label = "GAIN",
                            valueNormalized = gainNorm,
                            valueText = String.format("%+.0fdB", scene.inputTrimDb),
                            ledColor = ConsoleColors.CyanBright,
                            enabled = !controlsLocked,
                            onValueChange = { n ->
                                viewModel.updateManualParams { it.copy(inputTrimDb = -12f + n * 24f) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RotaryDspKnob(
                            label = "HPF",
                            valueNormalized = hpfNorm,
                            valueText = "${dispHpf.toInt()}Hz",
                            ledColor = ConsoleColors.EmeraldOptimal,
                            enabled = !controlsLocked,
                            isAutoDriven = isAuto,
                            onValueChange = { n ->
                                viewModel.updateManualParams { it.copy(autopilotEnabled = false, manualHpfHz = 60f + n * 80f) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RotaryDspKnob(
                            label = "COMP",
                            valueNormalized = dispComp,
                            valueText = "${(dispComp * 100).toInt()}%",
                            ledColor = ConsoleColors.AmberWarn,
                            enabled = !controlsLocked,
                            isAutoDriven = isAuto,
                            onValueChange = { n ->
                                viewModel.updateManualParams { it.copy(autopilotEnabled = false, manualCompAmount = n) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RotaryDspKnob(
                            label = "DE-ESS",
                            valueNormalized = dispDeEss,
                            valueText = "${(dispDeEss * 100).toInt()}%",
                            ledColor = ConsoleColors.AmberWarn,
                            enabled = !controlsLocked,
                            isAutoDriven = isAuto,
                            onValueChange = { n ->
                                viewModel.updateManualParams { it.copy(autopilotEnabled = false, manualDeEsserAmount = n) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RotaryDspKnob(
                            label = "REVERB",
                            valueNormalized = (dispRev / 0.75f).coerceIn(0f, 1f),
                            valueText = "${(dispRev * 100).toInt()}%",
                            ledColor = ConsoleColors.CyanAccent,
                            enabled = !controlsLocked,
                            isAutoDriven = isAuto,
                            onValueChange = { n ->
                                viewModel.updateManualParams { it.copy(autopilotEnabled = false, manualReverbMix = n * 0.75f) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RotaryDspKnob(
                            label = "DELAY",
                            valueNormalized = (dispDel / 0.55f).coerceIn(0f, 1f),
                            valueText = "${(dispDel * 100).toInt()}%",
                            ledColor = ConsoleColors.CyanBright,
                            enabled = !controlsLocked,
                            isAutoDriven = isAuto,
                            onValueChange = { n ->
                                viewModel.updateManualParams { it.copy(autopilotEnabled = false, manualDelayMix = n * 0.55f) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RotaryDspKnob(
                            label = "DOUBL",
                            valueNormalized = dispDbl,
                            valueText = if (scene.vocalDoublerEnabled) "${(dispDbl * 100).toInt()}%" else "OFF",
                            ledColor = ConsoleColors.VioletDoubler,
                            enabled = !controlsLocked,
                            isAutoDriven = isAuto,
                            onTap = { viewModel.toggleVocalDoubler() },
                            onValueChange = { n ->
                                viewModel.updateManualParams {
                                    it.copy(
                                        autopilotEnabled = false,
                                        vocalDoublerEnabled = n > 0.02f,
                                        manualDoublerAmount = n
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Compact Scene Presets & A/B Morph Strip
                HardwareChassisPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    cornerRadius = 7.dp,
                    showScrews = false
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val shortNames = listOf("CRYSTAL", "BALLAD", "DANGDUT", "HOST DRY")
                            ConsolePresets.all.forEachIndexed { idx, preset ->
                                val selected = scene.name == preset.name
                                HardwarePushButton(
                                    label = shortNames[idx],
                                    active = selected,
                                    ledColor = ConsoleColors.CyanBright,
                                    enabled = !controlsLocked,
                                    onClick = { viewModel.applyPreset(preset) },
                                    height = 20.dp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            HardwarePushButton(
                                label = "SET A",
                                active = morphRatio < 0.05f,
                                ledColor = ConsoleColors.CyanBright,
                                enabled = !controlsLocked,
                                onClick = { viewModel.saveSceneA() },
                                height = 18.dp
                            )
                            Slider(
                                value = morphRatio,
                                onValueChange = { viewModel.setMorphRatio(it) },
                                enabled = !controlsLocked,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(16.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = ConsoleColors.CyanBright,
                                    activeTrackColor = ConsoleColors.CyanAccent,
                                    inactiveTrackColor = ConsoleColors.RecessedWell
                                )
                            )
                            HardwarePushButton(
                                label = "SET B",
                                active = morphRatio > 0.95f,
                                ledColor = ConsoleColors.AmberWarn,
                                enabled = !controlsLocked,
                                onClick = { viewModel.saveSceneB() },
                                height = 18.dp
                            )
                        }
                    }
                }
            }

            // BAY 2 (Center-Left 19%): 4 Physical 3D Vertical Channel Faders + dB Scale
            HardwareChassisPanel(
                modifier = Modifier
                    .weight(0.19f)
                    .fillMaxHeight(),
                cornerRadius = 8.dp,
                showScrews = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 5.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "FADERS",
                        color = ConsoleColors.TextPrimary,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        FaderDbScaleRail(modifier = Modifier.fillMaxHeight().width(18.dp))

                        val micNorm = ((scene.inputTrimDb + 24f) / 34f).coerceIn(0f, 1f)
                        HardwareVerticalFader(
                            label = "MIC",
                            valueNormalized = micNorm,
                            valueReadout = String.format("%+.0fdB", scene.inputTrimDb),
                            accentColor = ConsoleColors.CyanBright,
                            enabled = !controlsLocked,
                            onValueChange = { n ->
                                viewModel.updateManualParams { it.copy(inputTrimDb = -24f + n * 34f) }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        val revVal = if (scene.autopilotEnabled) telemetry.activeReverbMix else scene.manualReverbMix
                        HardwareVerticalFader(
                            label = "FX",
                            valueNormalized = (revVal / 0.75f).coerceIn(0f, 1f),
                            valueReadout = "${(revVal * 100).toInt()}%",
                            accentColor = ConsoleColors.VioletDoubler,
                            enabled = !controlsLocked,
                            onValueChange = { n ->
                                viewModel.updateManualParams { it.copy(autopilotEnabled = false, manualReverbMix = n * 0.75f) }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        HardwareVerticalFader(
                            label = "BGM",
                            valueNormalized = (sbGain / 1.25f).coerceIn(0f, 1f),
                            valueReadout = "${(sbGain * 100).toInt()}%",
                            accentColor = ConsoleColors.AmberWarn,
                            enabled = !controlsLocked,
                            onValueChange = { n -> viewModel.setSoundboardMasterGain(n * 1.25f) },
                            modifier = Modifier.weight(1f)
                        )

                        HardwareVerticalFader(
                            label = "MST",
                            valueNormalized = (masterGain / 1.35f).coerceIn(0f, 1f),
                            valueReadout = "${(masterGain * 100).toInt()}%",
                            accentColor = ConsoleColors.EmeraldOptimal,
                            enabled = !controlsLocked,
                            onValueChange = { n -> viewModel.setMasterOutputGain(n * 1.35f) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // BAY 3 (Center-Right 12%): Segmented LED VU Ladder Meters + LUFS
            BroadcastMetersPanel(
                telemetry = telemetry,
                modifier = Modifier
                    .weight(0.12f)
                    .fillMaxHeight()
            )

            // BAY 4 (Right 26%): 8-Pad Soundboard + Hardware Master Transport & Recorder
            Column(
                modifier = Modifier
                    .weight(0.26f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SoundboardPanel(
                    pads = pads,
                    playingMask = telemetry.soundboardPlayingMask,
                    controlsLocked = controlsLocked,
                    onTriggerPad = { viewModel.triggerOrStopPad(it) },
                    onToggleLoop = { viewModel.togglePadLoop(it) },
                    onFadeOutAll = { viewModel.fadeOutAllPads() },
                    onImportAudioClick = onRequestImportPadAudio,
                    onCustomizePad = { idx, lbl, col -> viewModel.updatePadCustomization(idx, lbl, col) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )

                // Hardware Transport & Master Pushbutton Deck
                HardwareChassisPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(94.dp),
                    cornerRadius = 8.dp,
                    showScrews = true
                ) {
                    val isHostDry = scene.name == ConsolePresets.HostTalkDry.name && !scene.autopilotEnabled
                    val mins = recorder.elapsedSeconds / 60
                    val secs = recorder.elapsedSeconds % 60
                    val timeText = String.format("%02d:%02d", mins, secs)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Row 1: HOST DRY + DOUBLER + TAP BPM
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            HardwarePushButton(
                                label = "HOST DRY",
                                active = isHostDry,
                                ledColor = ConsoleColors.EmeraldOptimal,
                                enabled = !controlsLocked,
                                onClick = { viewModel.toggleHostDryMode() },
                                modifier = Modifier.weight(1f),
                                height = 24.dp
                            )
                            HardwarePushButton(
                                label = "DOUBLER",
                                active = scene.vocalDoublerEnabled,
                                ledColor = ConsoleColors.VioletDoubler,
                                enabled = !controlsLocked,
                                onClick = { viewModel.toggleVocalDoubler() },
                                modifier = Modifier.weight(1f),
                                height = 24.dp
                            )
                            HardwarePushButton(
                                label = "TAP ${scene.delayBpm.toInt()}",
                                active = false,
                                ledColor = ConsoleColors.CyanBright,
                                enabled = !controlsLocked,
                                onClick = { viewModel.tapTempo() },
                                inactiveTextColor = ConsoleColors.CyanBright,
                                modifier = Modifier.weight(1f),
                                height = 24.dp
                            )
                        }

                        // Row 2: REC / Format + FILES + VOCAL MUTE
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1.1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (recorder.selectedFormat == RecordingFormat.WAV_24BIT) "24b WAV" else "AAC M4A",
                                        color = ConsoleColors.TextSecondary,
                                        fontSize = 8.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.clickable(enabled = !recorder.isRecording && !controlsLocked) {
                                            val next = if (recorder.selectedFormat == RecordingFormat.WAV_24BIT) {
                                                RecordingFormat.M4A_AAC
                                            } else {
                                                RecordingFormat.WAV_24BIT
                                            }
                                            viewModel.setRecordingFormat(next)
                                        }
                                    )
                                    Text(
                                        text = timeText,
                                        color = if (recorder.isRecording) ConsoleColors.CrimsonClip else ConsoleColors.TextPrimary,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                HardwarePushButton(
                                    label = if (recorder.isRecording) "STOP REC" else "REC",
                                    active = recorder.isRecording,
                                    ledColor = ConsoleColors.CrimsonClip,
                                    enabled = !controlsLocked,
                                    onClick = { viewModel.toggleRecording() },
                                    inactiveTextColor = Color(0xFFFCA5A5),
                                    height = 30.dp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            HardwarePushButton(
                                label = "FILES (${recorder.recordings.size})",
                                active = recorder.playingPath != null,
                                ledColor = ConsoleColors.CyanBright,
                                onClick = { viewModel.setRecordingsDialogOpen(true) },
                                modifier = Modifier.weight(0.95f),
                                height = 44.dp
                            )

                            HardwarePushButton(
                                label = if (vocalMute) "MUTED" else "MUTE",
                                active = vocalMute,
                                ledColor = ConsoleColors.CrimsonClip,
                                enabled = !controlsLocked,
                                onClick = { viewModel.toggleVocalMute() },
                                inactiveTextColor = ConsoleColors.CrimsonClip,
                                modifier = Modifier.weight(0.95f),
                                height = 44.dp
                            )
                        }
                    }
                }
            }
        }
    }

    if (manualOpen) {
        ManualOverrideDialog(
            scene = scene,
            ownerName = ownerName,
            onUpdate = { viewModel.updateManualParams(it) },
            onDismiss = { viewModel.setManualDrawerOpen(false) }
        )
    }

    if (renameDialogOpen) {
        OwnerRenameDialog(
            currentName = ownerName,
            onSave = { viewModel.updateOwnerName(it) },
            onDismiss = { renameDialogOpen = false }
        )
    }

    if (recordingsOpen) {
        RecordingsListDialog(
            recordings = recorder.recordings,
            playingPath = recorder.playingPath,
            playbackProgress = recorder.playbackProgress,
            lastExportStatus = recorder.lastExportStatus,
            onTogglePlay = { viewModel.togglePlayRecording(it) },
            onShare = { viewModel.shareRecording(context, it) },
            onDelete = { viewModel.deleteRecording(it) },
            onDismiss = { viewModel.setRecordingsDialogOpen(false) }
        )
    }
}

@Composable
private fun TelemetryMetric(label: String, value: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = ConsoleColors.TextMuted,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            color = color,
            style = TextStyle(
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}
