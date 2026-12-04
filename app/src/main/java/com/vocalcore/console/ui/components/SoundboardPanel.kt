package com.vocalcore.console.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.DefaultSoundboardPads
import com.vocalcore.console.SoundboardPadConfig
import com.vocalcore.console.ui.theme.ConsoleColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SoundboardPanel(
    pads: List<SoundboardPadConfig>,
    playingMask: Int,
    soundboardMasterGain: Float,
    controlsLocked: Boolean,
    onTriggerPad: (Int) -> Unit,
    onToggleLoop: (Int) -> Unit,
    onFadeOutAll: () -> Unit,
    onMasterGainChange: (Float) -> Unit,
    onImportAudioClick: (Int) -> Unit,
    onCustomizePad: (Int, String, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingPad by remember { mutableStateOf<SoundboardPadConfig?>(null) }

    Column(
        modifier = modifier
            .background(ConsoleColors.PanelBg, RoundedCornerShape(10.dp))
            .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header + Fade-Out + Master Fader
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "8-PAD SOUNDBOARD & BGM DECK",
                color = ConsoleColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "BGM ${(soundboardMasterGain * 100).toInt()}%",
                    color = ConsoleColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Slider(
                    value = soundboardMasterGain,
                    onValueChange = { if (!controlsLocked) onMasterGainChange(it) },
                    valueRange = 0f..1.25f,
                    enabled = !controlsLocked,
                    modifier = Modifier.width(100.dp).height(24.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = ConsoleColors.CyanBright,
                        activeTrackColor = ConsoleColors.CyanAccent
                    )
                )
                Button(
                    onClick = onFadeOutAll,
                    enabled = !controlsLocked,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28191D)),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.height(28.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text("FADE OUT", color = ConsoleColors.AmberWarn, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2x4 Grid of Touch Pads (Hold/Long-press opens import & label customization)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (row in 0 until 2) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in 0 until 4) {
                        val idx = row * 4 + col
                        val pad = pads[idx]
                        val isPlaying = (playingMask and (1 shl idx)) != 0
                        val padColor = Color(pad.colorHex)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isPlaying) padColor.copy(alpha = 0.34f)
                                    else ConsoleColors.SurfaceElevated
                                )
                                .border(
                                    width = if (isPlaying) 2.dp else 1.dp,
                                    color = if (isPlaying) padColor else padColor.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .combinedClickable(
                                    enabled = !controlsLocked,
                                    onClick = { onTriggerPad(idx) },
                                    onLongClick = { editingPad = pad }
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "P${idx + 1}",
                                        color = padColor,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        IconButton(
                                            onClick = { onToggleLoop(idx) },
                                            enabled = !controlsLocked,
                                            modifier = Modifier.height(20.dp).width(20.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Repeat,
                                                contentDescription = "Loop",
                                                tint = if (pad.loopEnabled) ConsoleColors.CyanBright else ConsoleColors.TextMuted,
                                                modifier = Modifier.height(13.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { editingPad = pad },
                                            enabled = !controlsLocked,
                                            modifier = Modifier.height(20.dp).width(20.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Edit Pad",
                                                tint = ConsoleColors.TextMuted,
                                                modifier = Modifier.height(12.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = pad.label,
                                    color = ConsoleColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Pad customization + local MP3/WAV import dialog
    editingPad?.let { pad ->
        var labelText by remember(pad.index) { mutableStateOf(pad.label) }
        var selectedColorHex by remember(pad.index) { mutableStateOf(pad.colorHex) }

        AlertDialog(
            onDismissRequest = { editingPad = null },
            containerColor = ConsoleColors.PanelBg,
            title = {
                Text(
                    "Customize Pad ${pad.index + 1}",
                    color = ConsoleColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = labelText,
                        onValueChange = { labelText = it },
                        label = { Text("Pad Label") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DefaultSoundboardPads.paletteOptions.forEach { c ->
                            val hex = c.toArgb().toLong() and 0xFFFFFFFFL
                            Box(
                                modifier = Modifier
                                    .height(26.dp)
                                    .weight(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(c)
                                    .border(
                                        width = if (selectedColorHex == hex) 2.dp else 0.dp,
                                        color = Color.White,
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .combinedClickable(onClick = { selectedColorHex = hex })
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onImportAudioClick(pad.index)
                            editingPad = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ConsoleColors.SurfaceElevated),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = ConsoleColors.CyanBright)
                        Text(
                            " Import MP3 / WAV from Device",
                            color = ConsoleColors.TextPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCustomizePad(pad.index, labelText.ifBlank { "PAD ${pad.index + 1}" }, selectedColorHex)
                    editingPad = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPad = null }) {
                    Text("Cancel", color = ConsoleColors.TextSecondary)
                }
            }
        )
    }
}
