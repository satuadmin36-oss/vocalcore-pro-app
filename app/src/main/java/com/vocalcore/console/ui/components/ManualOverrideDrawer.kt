package com.vocalcore.console.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.DspSceneParams
import com.vocalcore.console.audio.RecordedSessionFile
import com.vocalcore.console.ui.theme.ConsoleColors

@Composable
fun ManualOverrideDialog(
    scene: DspSceneParams,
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
                    text = if (scene.autopilotEnabled) "MANUAL OVERRIDE DRAWER (SWITCH TO MANUAL TO EDIT)" else "MANUAL DSP OVERRIDE",
                    color = ConsoleColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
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
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ConsoleColors.PanelBg,
        title = {
            Text("SESSION RECORDINGS (48kHz)", color = ConsoleColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            if (recordings.isEmpty()) {
                Text("No recorded sessions yet. Tap REC in the Master bar to capture processed broadcast output.", color = ConsoleColors.TextSecondary, fontSize = 12.sp)
            } else {
                LazyColumn(
                    modifier = Modifier.height(220.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(recordings, key = { it.path }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ConsoleColors.SurfaceElevated, RoundedCornerShape(6.dp))
                                .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, color = ConsoleColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${item.formatLabel} · ${(item.sizeBytes / 1024)} KB · ${item.dateLabel}",
                                    color = ConsoleColors.TextSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            IconButton(onClick = { onDelete(item.path) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ConsoleColors.CrimsonClip)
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
