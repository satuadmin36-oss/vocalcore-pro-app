package com.vocalcore.console.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.DspSceneParams
import com.vocalcore.console.audio.RecordedSessionFile
import com.vocalcore.console.ui.theme.ConsoleColors

@Composable
fun ManualOverrideDialog(
    scene: DspSceneParams,
    ownerName: String,
    onUpdate: ((DspSceneParams) -> DspSceneParams) -> Unit,
    onDismiss: () -> Unit
) {
    val bandLabels = listOf("110Hz", "290Hz", "650Hz", "1.8kHz", "3.2kHz", "10.5kHz")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ConsoleColors.PanelBg,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (scene.autopilotEnabled) "MANUAL DSP OVERRIDE (DRAG TO ENGAGE)" else "MANUAL DSP OVERRIDE · ${ownerName.uppercase()}",
                    color = ConsoleColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = ConsoleColors.TextSecondary)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ParamSlider("Noise Gate", "${scene.manualGateThreshDb.toInt()} dB", scene.manualGateThreshDb, -68f..-24f) { v ->
                            onUpdate { it.copy(autopilotEnabled = false, manualGateThreshDb = v) }
                        }
                        ParamSlider("HPF Cutoff", "${scene.manualHpfHz.toInt()} Hz", scene.manualHpfHz, 60f..140f) { v ->
                            onUpdate { it.copy(autopilotEnabled = false, manualHpfHz = v) }
                        }
                        ParamSlider("Compressor", "${(scene.manualCompAmount * 100).toInt()}%", scene.manualCompAmount, 0f..1f) { v ->
                            onUpdate { it.copy(autopilotEnabled = false, manualCompAmount = v) }
                        }
                        ParamSlider("De-Esser", "${(scene.manualDeEsserAmount * 100).toInt()}%", scene.manualDeEsserAmount, 0f..1f) { v ->
                            onUpdate { it.copy(autopilotEnabled = false, manualDeEsserAmount = v) }
                        }
                        ParamSlider("Doubler Depth", "${(scene.manualDoublerAmount * 100).toInt()}%", scene.manualDoublerAmount, 0f..1f) { v ->
                            onUpdate { it.copy(autopilotEnabled = false, vocalDoublerEnabled = v > 0.02f, manualDoublerAmount = v) }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ParamSlider("Reverb Mix", "${(scene.manualReverbMix * 100).toInt()}%", scene.manualReverbMix, 0f..0.75f) { v ->
                            onUpdate { it.copy(autopilotEnabled = false, manualReverbMix = v) }
                        }
                        ParamSlider("Delay Mix", "${(scene.manualDelayMix * 100).toInt()}%", scene.manualDelayMix, 0f..0.55f) { v ->
                            onUpdate { it.copy(autopilotEnabled = false, manualDelayMix = v) }
                        }
                        for (idx in 0 until 6) {
                            val valDb = scene.manualEqDb[idx]
                            ParamSlider("EQ ${bandLabels[idx]}", String.format("%+.1f dB", valDb), valDb, -10f..10f) { v ->
                                onUpdate { prev ->
                                    val nextEq = prev.manualEqDb.toMutableList()
                                    nextEq[idx] = v
                                    prev.copy(autopilotEnabled = false, manualEqDb = nextEq)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = ConsoleColors.CyanBright)
            }
        }
    )
}

@Composable
private fun ParamSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = ConsoleColors.TextSecondary, fontSize = 10.sp)
            Text(valueText, color = ConsoleColors.CyanBright, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(22.dp),
            colors = SliderDefaults.colors(
                thumbColor = ConsoleColors.CyanBright,
                activeTrackColor = ConsoleColors.CyanAccent
            )
        )
    }
}

@Composable
fun RecordingsListDialog(
    recordings: List<RecordedSessionFile>,
    playingPath: String?,
    playbackProgress: Float,
    lastExportStatus: String?,
    onTogglePlay: (String) -> Unit,
    onShare: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ConsoleColors.PanelBg,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "SESSION RECORDINGS (48kHz)",
                    color = ConsoleColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )
                if (playingPath != null) {
                    Text(
                        "PLAYBACK ACTIVE · LIVE MIC MONITORING MUTED",
                        color = ConsoleColors.AmberWarn,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                } else if (lastExportStatus != null) {
                    Text(
                        lastExportStatus,
                        color = ConsoleColors.EmeraldOptimal,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            if (recordings.isEmpty()) {
                Text(
                    "No recorded sessions yet. Tap REC on the console to capture 24-bit WAV (auto-exported to Music/VocalCore/) or AAC M4A.",
                    color = ConsoleColors.TextSecondary,
                    fontSize = 12.sp
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .height(230.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(recordings, key = { it.path }) { item ->
                        val isPlaying = playingPath == item.path
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isPlaying) Color(0xFF0E232B) else ConsoleColors.SurfaceElevated,
                                    RoundedCornerShape(6.dp)
                                )
                                .border(
                                    1.dp,
                                    if (isPlaying) ConsoleColors.CyanBright else ConsoleColors.BezelBorder,
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Play / Stop Button
                                IconButton(
                                    onClick = { onTogglePlay(item.path) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlaying) "Stop" else "Play",
                                        tint = if (isPlaying) ConsoleColors.AmberWarn else ConsoleColors.EmeraldOptimal
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = item.name,
                                        color = ConsoleColors.TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val musicTag = if (item.name.endsWith(".wav", ignoreCase = true)) {
                                        " · Music/VocalCore"
                                    } else ""
                                    Text(
                                        text = "${item.formatLabel} · ${(item.sizeBytes / 1024)} KB · ${item.dateLabel}$musicTag",
                                        color = ConsoleColors.TextSecondary,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Share Button (FileProvider + Intent.ACTION_SEND)
                                IconButton(
                                    onClick = { onShare(item.path) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "Share Recording",
                                        tint = ConsoleColors.CyanBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                // Delete Button
                                IconButton(
                                    onClick = { onDelete(item.path) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Recording",
                                        tint = ConsoleColors.CrimsonClip,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (isPlaying) {
                                LinearProgressIndicator(
                                    progress = { playbackProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp),
                                    color = ConsoleColors.CyanBright,
                                    trackColor = ConsoleColors.ChassisBg
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = ConsoleColors.CyanBright)
            }
        }
    )
}

@Composable
fun OwnerRenameDialog(
    currentName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(currentName) { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ConsoleColors.PanelBg,
        title = {
            Text(
                text = "CUSTOMIZE OWNER / STUDIO NAME",
                color = ConsoleColors.GoldHighlight,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Displayed on the brushed-gold console nameplate and saved across restarts.",
                    color = ConsoleColors.TextSecondary,
                    fontSize = 11.sp
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 24) draft = it },
                    singleLine = true,
                    label = { Text("Owner / Studio Name", fontSize = 11.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ConsoleColors.TextPrimary,
                        unfocusedTextColor = ConsoleColors.TextPrimary,
                        focusedBorderColor = ConsoleColors.GoldHighlight,
                        unfocusedBorderColor = ConsoleColors.BezelHighlight,
                        focusedLabelColor = ConsoleColors.GoldHighlight,
                        unfocusedLabelColor = ConsoleColors.TextSecondary,
                        cursorColor = ConsoleColors.CyanBright
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    onSave("Iis Ndu")
                    onDismiss()
                }) {
                    Text("Reset (Iis Ndu)", color = ConsoleColors.TextSecondary, fontSize = 11.sp)
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = ConsoleColors.TextMuted, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(draft)
                onDismiss()
            }) {
                Text("Save Name", color = ConsoleColors.GoldHighlight, fontWeight = FontWeight.Bold)
            }
        }
    )
}
