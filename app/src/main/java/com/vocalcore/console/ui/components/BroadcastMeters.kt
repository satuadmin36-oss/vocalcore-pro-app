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

@Composable
fun BroadcastMetersPanel(
    telemetry: DspTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(ConsoleColors.PanelBg, RoundedCornerShape(10.dp))
            .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "BROADCAST METERS",
            color = ConsoleColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            VerticalMeterBar(
                label = "IN",
                valueText = "${telemetry.inputPeakDbfs.toInt()}",
                normalized = ((telemetry.inputPeakDbfs + 60f) / 60f).coerceIn(0f, 1f),
                barColor = if (telemetry.inputPeakDbfs > -1.5f) ConsoleColors.CrimsonClip else ConsoleColors.CyanAccent,
                modifier = Modifier.weight(1f)
            )
            VerticalMeterBar(
                label = "OUT",
                valueText = "${telemetry.outputPeakDbfs.toInt()}",
                normalized = ((telemetry.outputPeakDbfs + 60f) / 60f).coerceIn(0f, 1f),
                barColor = if (telemetry.outputPeakDbfs > -0.6f) ConsoleColors.AmberWarn else ConsoleColors.EmeraldOptimal,
                modifier = Modifier.weight(1f)
            )
            VerticalMeterBar(
                label = "GR",
                valueText = "${telemetry.compGainReductionDb.toInt()}",
                normalized = (abs(telemetry.compGainReductionDb) / 18f).coerceIn(0f, 1f),
                barColor = ConsoleColors.AmberWarn,
                topDown = true,
                modifier = Modifier.weight(1f)
            )
            VerticalLufsMeterBar(
                label = "LUFS",
                shortTermLufs = telemetry.shortTermLufs,
                integratedLufs = telemetry.integratedLufs,
                modifier = Modifier.weight(1.15f)
            )
        }

        // Numeric LUFS & De-Esser Summary Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ConsoleColors.ChassisBg, RoundedCornerShape(6.dp))
                .border(1.dp, Color(0xFF1A2230), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            MeterReadoutRow("SHORT LUFS", String.format("%.1f", telemetry.shortTermLufs), ConsoleColors.CyanBright)
            MeterReadoutRow("INTEG LUFS", String.format("%.1f", telemetry.integratedLufs), ConsoleColors.EmeraldOptimal)
            MeterReadoutRow("DE-ESSER", String.format("%.1fdB", telemetry.deEsserGainReductionDb), ConsoleColors.AmberWarn)
            MeterReadoutRow("AGC GAIN", String.format("%+.1fdB", telemetry.agcGainDb), ConsoleColors.TextSecondary)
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
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = value,
            color = valueColor,
            style = TextStyle(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun VerticalMeterBar(
    label: String,
    valueText: String,
    normalized: Float,
    barColor: Color,
    topDown: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = ConsoleColors.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .width(14.dp)
        ) {
            drawRoundRect(
                color = ConsoleColors.ChassisBg,
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            val fillH = size.height * normalized
            val topY = if (topDown) 0f else (size.height - fillH)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(1.dp.toPx(), topY),
                size = Size(size.width - 2.dp.toPx(), fillH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }
        Text(
            text = valueText,
            color = ConsoleColors.TextPrimary,
            style = TextStyle(
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun VerticalLufsMeterBar(
    label: String,
    shortTermLufs: Float,
    integratedLufs: Float,
    modifier: Modifier = Modifier
) {
    val normShort = ((shortTermLufs + 42f) / 42f).coerceIn(0f, 1f)
    val normTargetLow = ((-16f + 42f) / 42f)
    val normTargetHigh = ((-12f + 42f) / 42f)
    val inSweetSpot = shortTermLufs in -16.5f..-11.5f

    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = ConsoleColors.CyanBright,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .width(18.dp)
        ) {
            drawRoundRect(
                color = ConsoleColors.ChassisBg,
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            // Highlight -14 LUFS sweet spot zone (-16 to -12)
            val sweetTop = size.height * (1f - normTargetHigh)
            val sweetBot = size.height * (1f - normTargetLow)
            drawRect(
                color = ConsoleColors.EmeraldOptimal.copy(alpha = 0.25f),
                topLeft = Offset(0f, sweetTop),
                size = Size(size.width, sweetBot - sweetTop)
            )
            val fillH = size.height * normShort
            drawRoundRect(
                color = if (inSweetSpot) ConsoleColors.EmeraldOptimal else ConsoleColors.CyanBright,
                topLeft = Offset(2.dp.toPx(), size.height - fillH),
                size = Size(size.width - 4.dp.toPx(), fillH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            // -14 LUFS target hairline
            val targetY = size.height * (1f - ((-14f + 42f) / 42f))
            drawLine(
                color = Color.White,
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 2f
            )
        }
        Text(
            text = "${integratedLufs.toInt()}",
            color = ConsoleColors.EmeraldOptimal,
            style = TextStyle(
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            )
        )
    }
}
