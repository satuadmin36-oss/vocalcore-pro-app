package com.vocalcore.console.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.ConsolePresets
import com.vocalcore.console.ConsoleViewModel
import com.vocalcore.console.audio.HealthStatus
import com.vocalcore.console.audio.RecordingFormat
import com.vocalcore.console.ui.components.BroadcastMetersPanel
import com.vocalcore.console.ui.components.ManualOverrideDialog
import com.vocalcore.console.ui.components.RecordingsListDialog
import com.vocalcore.console.ui.components.SoundboardPanel
import com.vocalcore.console.ui.components.SpectrumAnalyzerCanvas
import com.vocalcore.console.ui.theme.ConsoleColors

@Composable
fun ConsoleScreen(
    viewModel: ConsoleViewModel,
    onRequestImportPadAudio: (Int) -> Unit
) {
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ConsoleColors.ChassisBg)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. TOP TELEMETRY & HARDWARE STATUS BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(ConsoleColors.PanelBg, RoundedCornerShape(8.dp))
                .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Brand + USB OTG Connection Badge
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VOCALCORE PRO",
                    color = ConsoleColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )

                Row(
                    modifier = Modifier
                        .background(
                            if (usbRoute.usbConnected) Color(0xFF0A2A22) else Color(0xFF2B2010),
                            RoundedCornerShape(5.dp)
                        )
                        .border(
                            1.dp,
                            if (usbRoute.usbConnected) ConsoleColors.EmeraldOptimal else ConsoleColors.AmberWarn,
                            RoundedCornerShape(5.dp)
                        )
                        .clickable { viewModel.reconnectUsb() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Usb,
                        contentDescription = "USB OTG",
                        tint = if (usbRoute.usbConnected) ConsoleColors.EmeraldOptimal else ConsoleColors.AmberWarn,
                        modifier = Modifier.height(14.dp)
                    )
                    Text(
                        text = if (usbRoute.usbConnected) "USB OTG: ${usbRoute.deviceName}" else "USB OTG: ${usbRoute.deviceName}",
                        color = if (usbRoute.usbConnected) ConsoleColors.EmeraldOptimal else ConsoleColors.AmberWarn,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Center: Hardware Telemetry Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryMetric("LATENCY", String.format("%.1fms", telemetry.roundTripLatencyMs), ConsoleColors.CyanBright)
                TelemetryMetric("RATE", "${telemetry.sampleRate / 1000}kHz", ConsoleColors.TextPrimary)
                TelemetryMetric("BUF", "${telemetry.bufferFrames}f", ConsoleColors.TextPrimary)
                TelemetryMetric("CPU DSP", String.format("%.1f%%", telemetry.cpuDspLoadPercent), ConsoleColors.EmeraldOptimal)
                TelemetryMetric("TEMP", String.format("%.1f°C", batteryTemp), if (batteryTemp > 41f) ConsoleColors.AmberWarn else ConsoleColors.TextSecondary)
            }

            // Right: Autopilot Toggle + Manual Drawer + Lock Controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { viewModel.toggleAutopilot() },
                    enabled = !controlsLocked,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (scene.autopilotEnabled) Color(0xFF0A2E25) else Color(0xFF282012)
                    ),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text(
                        text = if (scene.autopilotEnabled) "AUTOPILOT: ACTIVE" else "MANUAL OVERRIDE",
                        color = if (scene.autopilotEnabled) ConsoleColors.EmeraldOptimal else ConsoleColors.AmberWarn,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = { viewModel.setManualDrawerOpen(true) },
                    enabled = !controlsLocked,
                    colors = ButtonDefaults.buttonColors(containerColor = ConsoleColors.SurfaceElevated),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = "Manual", tint = ConsoleColors.CyanBright, modifier = Modifier.height(14.dp))
                    Text(" TWEAK", color = ConsoleColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { viewModel.toggleControlsLocked() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (controlsLocked) ConsoleColors.CrimsonClip else ConsoleColors.SurfaceElevated
                    ),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(
                        imageVector = if (controlsLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = "Lock Controls",
                        tint = if (controlsLocked) Color.White else ConsoleColors.TextSecondary,
                        modifier = Modifier.height(13.dp)
                    )
                    Text(
                        text = if (controlsLocked) " LOCKED" else " LOCK",
                        color = if (controlsLocked) Color.White else ConsoleColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2. LIVE HEALTH BANNER & REAL-TIME ACTION TICKER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .background(ConsoleColors.PanelBg, RoundedCornerShape(6.dp))
                .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val healthColor = when (telemetry.healthStatus) {
                HealthStatus.CRYSTAL_CLEAR -> ConsoleColors.EmeraldOptimal
                HealthStatus.INPUT_CLIPPING -> ConsoleColors.CrimsonClip
                HealthStatus.FEEDBACK_SUPPRESSED -> ConsoleColors.AmberWarn
            }
            Box(
                modifier = Modifier
                    .background(healthColor.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                    .border(1.dp, healthColor.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = telemetry.healthStatus.label,
                    color = healthColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )
            }

            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(actionFeed, key = { it.id }) { item ->
                    Text(
                        text = "[${item.timestamp}] ${item.message}",
                        color = ConsoleColors.TextSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        if (nativeStatus != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2B1317), RoundedCornerShape(6.dp))
                    .border(1.dp, ConsoleColors.CrimsonClip, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = nativeStatus ?: "",
                    color = Color(0xFFFCA5A5),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "RETRY / DISMISS",
                    color = ConsoleColors.CyanBright,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        viewModel.dismissNativeStatusMessage()
                        viewModel.reconnectUsb()
                    }
                )
            }
        }

        // 3. MAIN WORKSPACE: LEFT ANALYZER + CENTER METERS + RIGHT SOUNDBOARD & MASTER
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left Column: 60fps Dual FFT + A/B Scene Morph & Presets
            Column(
                modifier = Modifier
                    .weight(0.47f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpectrumAnalyzerCanvas(
                    telemetry = telemetry,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                // A/B Instant Scene Morph & Presets Strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ConsoleColors.PanelBg, RoundedCornerShape(10.dp))
                        .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ConsolePresets.all.forEach { preset ->
                            val selected = scene.name == preset.name
                            Button(
                                onClick = { viewModel.applyPreset(preset) },
                                enabled = !controlsLocked,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) ConsoleColors.CyanAccent else ConsoleColors.SurfaceElevated
                                ),
                                shape = RoundedCornerShape(5.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(26.dp)
                            ) {
                                Text(
                                    text = preset.name.uppercase(),
                                    color = if (selected) Color(0xFF041014) else ConsoleColors.TextSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.saveSceneA() },
                            enabled = !controlsLocked,
                            colors = ButtonDefaults.buttonColors(containerColor = ConsoleColors.SurfaceElevated),
                            shape = RoundedCornerShape(4.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text("SET A", color = ConsoleColors.CyanBright, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = morphRatio,
                            onValueChange = { viewModel.setMorphRatio(it) },
                            enabled = !controlsLocked,
                            modifier = Modifier.weight(1f).height(22.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = ConsoleColors.CyanBright,
                                activeTrackColor = ConsoleColors.CyanAccent
                            )
                        )
                        Button(
                            onClick = { viewModel.saveSceneB() },
                            enabled = !controlsLocked,
                            colors = ButtonDefaults.buttonColors(containerColor = ConsoleColors.SurfaceElevated),
                            shape = RoundedCornerShape(4.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text("SET B", color = ConsoleColors.AmberWarn, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Center Column: Broadcast LUFS & Peak Meters
            BroadcastMetersPanel(
                telemetry = telemetry,
                modifier = Modifier
                    .weight(0.16f)
                    .fillMaxHeight()
            )

            // Right Column: 8-Pad Soundboard + Session Recorder + Master Section
            Column(
                modifier = Modifier
                    .weight(0.37f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SoundboardPanel(
                    pads = pads,
                    playingMask = telemetry.soundboardPlayingMask,
                    soundboardMasterGain = sbGain,
                    controlsLocked = controlsLocked,
                    onTriggerPad = { viewModel.triggerOrStopPad(it) },
                    onToggleLoop = { viewModel.togglePadLoop(it) },
                    onFadeOutAll = { viewModel.fadeOutAllPads() },
                    onMasterGainChange = { viewModel.setSoundboardMasterGain(it) },
                    onImportAudioClick = onRequestImportPadAudio,
                    onCustomizePad = { idx, lbl, col -> viewModel.updatePadCustomization(idx, lbl, col) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                // Master & Session Recorder Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp)
                        .background(ConsoleColors.PanelBg, RoundedCornerShape(10.dp))
                        .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left half: Master Fader + Doubler + Tap Tempo
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MASTER OUT ${(masterGain * 100).toInt()}%",
                                color = ConsoleColors.TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "${scene.delayBpm.toInt()} BPM",
                                color = ConsoleColors.CyanBright,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Slider(
                            value = masterGain,
                            onValueChange = { viewModel.setMasterOutputGain(it) },
                            valueRange = 0f..1.35f,
                            enabled = !controlsLocked,
                            modifier = Modifier.height(22.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = ConsoleColors.EmeraldOptimal,
                                activeTrackColor = ConsoleColors.EmeraldOptimal
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { viewModel.toggleVocalDoubler() },
                                enabled = !controlsLocked,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (scene.vocalDoublerEnabled) ConsoleColors.VioletDoubler else ConsoleColors.SurfaceElevated
                                ),
                                shape = RoundedCornerShape(5.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(26.dp)
                            ) {
                                Text("DOUBLER", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { viewModel.tapTempo() },
                                enabled = !controlsLocked,
                                colors = ButtonDefaults.buttonColors(containerColor = ConsoleColors.SurfaceElevated),
                                shape = RoundedCornerShape(5.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(26.dp)
                            ) {
                                Text("TAP TEMPO", color = ConsoleColors.CyanBright, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Middle: 24-bit WAV / M4A Session Recorder
                    Column(
                        modifier = Modifier.width(126.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val mins = recorder.elapsedSeconds / 60
                        val secs = recorder.elapsedSeconds % 60
                        val timeText = String.format("%02d:%02d", mins, secs)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = recorder.selectedFormat.label,
                                color = ConsoleColors.TextSecondary,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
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
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Button(
                            onClick = { viewModel.toggleRecording() },
                            enabled = !controlsLocked,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (recorder.isRecording) ConsoleColors.CrimsonClip else Color(0xFF231318)
                            ),
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.fillMaxWidth().height(30.dp)
                        ) {
                            Icon(Icons.Default.FiberManualRecord, contentDescription = "Rec", tint = Color.White, modifier = Modifier.height(12.dp))
                            Text(
                                text = if (recorder.isRecording) " STOP REC" else " REC SESSION",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = { viewModel.setRecordingsDialogOpen(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = ConsoleColors.SurfaceElevated),
                            shape = RoundedCornerShape(5.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.fillMaxWidth().height(24.dp)
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = "Files", tint = ConsoleColors.TextSecondary, modifier = Modifier.height(11.dp))
                            Text(" FILES (${recorder.recordings.size})", color = ConsoleColors.TextSecondary, fontSize = 9.sp)
                        }
                    }

                    // Right: Large Master Vocal Mute Switch
                    Button(
                        onClick = { viewModel.toggleVocalMute() },
                        enabled = !controlsLocked,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (vocalMute) ConsoleColors.CrimsonClip else Color(0xFF1A2230)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(4.dp),
                        modifier = Modifier.width(78.dp).fillMaxHeight()
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.MicOff,
                                contentDescription = "Vocal Mute",
                                tint = if (vocalMute) Color.White else ConsoleColors.CrimsonClip,
                                modifier = Modifier.height(22.dp)
                            )
                            Text(
                                text = if (vocalMute) "MUTED" else "VOCAL\nMUTE",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 12.sp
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
            onUpdate = { viewModel.updateManualParams(it) },
            onDismiss = { viewModel.setManualDrawerOpen(false) }
        )
    }

    if (recordingsOpen) {
        RecordingsListDialog(
            recordings = recorder.recordings,
            onDelete = { viewModel.deleteRecording(it) },
            onDismiss = { viewModel.setRecordingsDialogOpen(false) }
        )
    }
}

@Composable
private fun TelemetryMetric(label: String, value: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = ConsoleColors.TextMuted,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = value,
            color = color,
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            )
        )
    }
}
