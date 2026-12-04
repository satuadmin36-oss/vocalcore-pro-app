package com.vocalcore.console.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.audio.DspTelemetrySnapshot
import com.vocalcore.console.ui.theme.ConsoleColors
import kotlin.math.abs

/**
 * Hardware Segmented LED VU Ladder Meters & ITU-R BS.1770-4 Broadcast LUFS Panel.
 */
@Composable
fun BroadcastMetersPanel(
    telemetry: DspTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    HardwareChassisPanel(
        modifier = modifier,
        cornerRadius = 8.dp,
        showScrews = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "VU / LUFS",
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
                    .fillMaxWidth()
                    .background(ConsoleColors.RecessedWell, RoundedCornerShape(5.dp))
                    .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(5.dp))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SegmentedLedMeterBar(
                    label = "IN",
                    valueText = "${telemetry.inputPeakDbfs.toInt()}",
                    normalized = ((telemetry.inputPeakDbfs + 60f) / 60f).coerceIn(0f, 1f),
                    useAmberPalette = false,
                    modifier = Modifier.weight(1f)
                )
                SegmentedLedMeterBar(
                    label = "OUT",
                    valueText = "${telemetry.outputPeakDbfs.toInt()}",
                    normalized = ((telemetry.outputPeakDbfs + 60f) / 60f).coerceIn(0f, 1f),
                    useAmberPalette = false,
                    modifier = Modifier.weight(1f)
                )
                SegmentedLedMeterBar(
                    label = "GR",
                    valueText = "${telemetry.compGainReductionDb.toInt()}",
                    normalized = (abs(telemetry.compGainReductionDb) / 18f).coerceIn(0f, 1f),
                    useAmberPalette = true,
                    topDown = true,
                    modifier = Modifier.weight(1f)
                )
                SegmentedLufsLedBar(
                    label = "LUF",
                    shortTermLufs = telemetry.shortTermLufs,
                    integratedLufs = telemetry.integratedLufs,
                    modifier = Modifier.weight(1.05f)
                )
            }

            // Compact Numeric LUFS & De-Esser Readout
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ConsoleColors.OledGlassBg, RoundedCornerShape(4.dp))
                    .border(1.dp, Color(0xFF1A2230), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                MeterReadoutRow("SHORT", String.format("%.1f", telemetry.shortTermLufs), ConsoleColors.CyanBright)
                MeterReadoutRow("INTEG", String.format("%.1f", telemetry.integratedLufs), ConsoleColors.EmeraldOptimal)
                MeterReadoutRow("DE-ESS", String.format("%.1f", telemetry.deEsserGainReductionDb), ConsoleColors.AmberWarn)
            }
        }
    }
}

@Composable
private fun MeterReadoutRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = ConsoleColors.TextMuted,
            fontSize = 7.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            color = valueColor,
            style = TextStyle(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SegmentedLedMeterBar(
    label: String,
    valueText: String,
    normalized: Float,
    useAmberPalette: Boolean,
    topDown: Boolean = false,
    modifier: Modifier = Modifier
) {
    var peakHold by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(normalized) {
        peakHold = if (normalized >= peakHold) {
            normalized
        } else {
            (peakHold - 0.025f).coerceAtLeast(normalized)
        }
    }

    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = ConsoleColors.TextSecondary,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .width(12.dp)
        ) {
            if (size.width <= 4f || size.height <= 12f) return@Canvas
            val totalSegs = 16
            val gap = 2f
            val segH = ((size.height - gap * (totalSegs - 1)) / totalSegs).coerceAtLeast(1f)
            val litCount = (normalized * totalSegs).toInt().coerceIn(0, totalSegs)
            val peakSeg = ((peakHold * (totalSegs - 1)).toInt()).coerceIn(0, totalSegs - 1)
            val segW = (size.width - 2f).coerceAtLeast(1f)

            for (i in 0 until totalSegs) {
                val segIndexFromStart = i
                val y = if (topDown) {
                    i * (segH + gap)
                } else {
                    (totalSegs - 1 - i) * (segH + gap)
                }
                val isLit = segIndexFromStart < litCount
                val isPeak = !topDown && peakHold > 0.04f && segIndexFromStart == peakSeg

                val activeColor = when {
                    useAmberPalette -> if (i >= 12) ConsoleColors.CrimsonClip else ConsoleColors.AmberWarn
                    i >= 13 -> ConsoleColors.CrimsonClip
                    i >= 10 -> ConsoleColors.AmberWarn
                    else -> ConsoleColors.LedGreen
                }
                val dimColor = activeColor.copy(alpha = 0.14f)

                drawRoundRect(
                    color = if (isLit || isPeak) activeColor else dimColor,
                    topLeft = Offset(1f, y.coerceIn(0f, (size.height - segH).coerceAtLeast(0f))),
                    size = Size(segW, segH),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }
        }
        Text(
            text = valueText,
            color = ConsoleColors.TextPrimary,
            style = TextStyle(
                fontSize = 7.5.sp,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SegmentedLufsLedBar(
    label: String,
    shortTermLufs: Float,
    integratedLufs: Float,
    modifier: Modifier = Modifier
) {
    val normShort = ((shortTermLufs + 42f) / 42f).coerceIn(0f, 1f)
    val inSweetSpot = shortTermLufs in -16.5f..-11.5f

    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = ConsoleColors.CyanBright,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .width(13.dp)
        ) {
            if (size.width <= 4f || size.height <= 12f) return@Canvas
            val totalSegs = 16
            val gap = 2f
            val segH = ((size.height - gap * (totalSegs - 1)) / totalSegs).coerceAtLeast(1f)
            val litCount = (normShort * totalSegs).toInt().coerceIn(0, totalSegs)
            val segW = (size.width - 2f).coerceAtLeast(1f)

            for (i in 0 until totalSegs) {
                val y = (totalSegs - 1 - i) * (segH + gap)
                val isLit = i < litCount
                val segColor = when {
                    i >= 13 -> ConsoleColors.CrimsonClip
                    i in 9..11 -> if (inSweetSpot) ConsoleColors.EmeraldOptimal else ConsoleColors.CyanBright
                    else -> ConsoleColors.CyanAccent
                }
                drawRoundRect(
                    color = if (isLit) segColor else segColor.copy(alpha = 0.14f),
                    topLeft = Offset(1f, y.coerceIn(0f, (size.height - segH).coerceAtLeast(0f))),
                    size = Size(segW, segH),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }

            // -14 LUFS broadcast target hairline
            val targetY = (size.height * (1f - ((-14f + 42f) / 42f))).coerceIn(0f, size.height)
            drawLine(
                color = Color.White,
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 1.6f
            )
        }
        Text(
            text = "${integratedLufs.toInt()}",
            color = ConsoleColors.EmeraldOptimal,
            style = TextStyle(
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}
