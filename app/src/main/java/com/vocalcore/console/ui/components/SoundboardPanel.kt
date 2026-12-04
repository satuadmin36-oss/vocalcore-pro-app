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
import androidx.compose.ui.graphics.Brush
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

/**
 * Hardware Backlit 8-Pad Soundboard Deck (2x4 silicone pads for crisp 20:9 readability).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SoundboardPanel(
    pads: List<SoundboardPadConfig>,
    playingMask: Int,
    controlsLocked: Boolean,
    onTriggerPad: (Int) -> Unit,
    onToggleLoop: (Int) -> Unit,
    onFadeOutAll: () -> Unit,
    onImportAudioClick: (Int) -> Unit,
    onCustomizePad: (Int, String, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingPad by remember { mutableStateOf<SoundboardPadConfig?>(null) }

    HardwareChassisPanel(
        modifier = modifier,
        cornerRadius = 8.dp,
        showScrews = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "8-PAD SFX DECK",
                    color = ConsoleColors.TextPrimary,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    softWrap = false
                )

                HardwarePushButton(
                    label = "FADE OUT",
                    active = playingMask != 0,
                    ledColor = ConsoleColors.AmberWarn,
                    enabled = !controlsLocked,
                    onClick = onFadeOutAll,
                    height = 22.dp
                )
            }

            // 4 rows x 2 columns so every pad has wide readable label & zero clipping
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (col in 0 until 2) {
                            val idx = row * 2 + col
                            val pad = pads[idx]
                            val isPlaying = (playingMask and (1 shl idx)) != 0
                            val padColor = Color(pad.colorHex)
                            val padShape = RoundedCornerShape(5.dp)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(padShape)
                                    .background(
                                        if (isPlaying) {
                                            Brush.verticalGradient(
                                                listOf(padColor.copy(alpha = 0.45f), padColor.copy(alpha = 0.22f))
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF232A38), Color(0xFF151A24))
                                            )
                                        }
                                    )
                                    .border(
                                        width = if (isPlaying) 1.5.dp else 1.dp,
                                        color = if (isPlaying) padColor else padColor.copy(alpha = 0.48f),
                                        shape = padShape
                                    )
                                    .combinedClickable(
                                        enabled = !controlsLocked,
                                        onClick = { onTriggerPad(idx) },
                                        onLongClick = { editingPad = pad }
                                    )
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(10.dp)
                                                    .height(2.5.dp)
                                                    .clip(RoundedCornerShape(1.dp))
                                                    .background(if (isPlaying) padColor else padColor.copy(alpha = 0.55f))
                                            )
                                            Text(
                                                text = "P${idx + 1}",
                                                color = padColor,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                            IconButton(
                                                onClick = { onToggleLoop(idx) },
                                                enabled = !controlsLocked,
                                                modifier = Modifier.height(16.dp).width(16.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Repeat,
                                                    contentDescription = "Loop",
                                                    tint = if (pad.loopEnabled) ConsoleColors.CyanBright else ConsoleColors.TextMuted,
                                                    modifier = Modifier.height(11.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { editingPad = pad },
                                                enabled = !controlsLocked,
                                                modifier = Modifier.height(16.dp).width(16.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = "Edit Pad",
                                                    tint = ConsoleColors.TextMuted,
                                                    modifier = Modifier.height(10.dp)
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = pad.label,
                                        color = if (isPlaying) Color.White else ConsoleColors.TextPrimary,
                                        fontSize = 9.5.sp,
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
    }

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
