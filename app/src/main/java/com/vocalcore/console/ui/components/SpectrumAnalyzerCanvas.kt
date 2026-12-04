package com.vocalcore.console.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.audio.DspTelemetrySnapshot
import com.vocalcore.console.ui.theme.ConsoleColors
import kotlin.math.log10

@Composable
fun SpectrumAnalyzerCanvas(
    telemetry: DspTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(ConsoleColors.PanelBg, RoundedCornerShape(10.dp))
            .border(1.dp, ConsoleColors.BezelBorder, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        // Header row: Legend + Classifier Mode + Gate/HPF Telemetry
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DUAL FFT 20Hz–20kHz",
                    color = ConsoleColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                LegendChip(color = ConsoleColors.TextMuted, label = "RAW MIC")
                LegendChip(color = ConsoleColors.CyanBright, label = "PROCESSED")
                LegendChip(color = ConsoleColors.AmberWarn, label = "6-BAND EQ")
            }

            val isSinging = telemetry.singingConfidence >= 0.52f
            val modeLabel = if (isSinging) {
                "SINGING · STUDIO REVERB (${(telemetry.activeReverbMix * 100).toInt()}%)"
            } else {
                "HOST SPEECH · AUTO-DRY 90%"
            }
            val modeColor = if (isSinging) ConsoleColors.CyanBright else ConsoleColors.EmeraldOptimal

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (telemetry.isFemaleTimbre) "TIMBRE: HIGH" else "TIMBRE: WARM",
                    color = ConsoleColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "GATE ${telemetry.activeGateThreshDb.toInt()}dB · HPF ${telemetry.activeHpfHz.toInt()}Hz",
                    color = if (telemetry.gateOpen) ConsoleColors.EmeraldOptimal else ConsoleColors.TextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = modeLabel,
                    color = modeColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // 60fps FFT & EQ Graph
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ConsoleColors.ChassisBg, RoundedCornerShape(6.dp))
                .border(1.dp, Color(0xFF1A2230), RoundedCornerShape(6.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp)) {
                val w = size.width
                val h = size.height
                if (w <= 16f || h <= 16f) return@Canvas
                val minDb = -84f
                val maxDb = 6f
                val dbRange = maxDb - minDb

                fun dbToY(db: Float): Float {
                    val norm = ((db - minDb) / dbRange).coerceIn(0f, 1f)
                    return h * (1f - norm)
                }

                fun freqToX(freqHz: Float): Float {
                    val minLog = log10(20f)
                    val maxLog = log10(20000f)
                    val t = ((log10(freqHz.coerceIn(20f, 20000f)) - minLog) / (maxLog - minLog))
                    return t * w
                }

                // Horizontal dB Grid (-72, -48, -24, 0 dB)
                val gridDbs = listOf(-72f, -48f, -24f, 0f)
                for (db in gridDbs) {
                    val y = dbToY(db)
                    drawLine(
                        color = Color(0xFF1A2230),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (db == 0f) 1.5f else 1f
                    )
                }

                // Vertical Log Frequency Grid (50, 100, 250, 500, 1k, 2.5k, 5k, 10k)
                val gridFreqs = listOf(50f, 100f, 250f, 500f, 1000f, 2500f, 5000f, 10000f)
                for (f in gridFreqs) {
                    val x = freqToX(f)
                    drawLine(
                        color = Color(0xFF151C28),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1f
                    )
                }

                val bands = telemetry.rawFftBands.size
                if (bands >= 2) {
                    val stepX = w / (bands - 1).toFloat()

                    // 1. Raw Mic Input Path (dashed slate)
                    val rawPath = Path()
                    for (i in 0 until bands) {
                        val x = i * stepX
                        val y = dbToY(telemetry.rawFftBands[i])
                        if (i == 0) rawPath.moveTo(x, y) else rawPath.lineTo(x, y)
                    }
                    drawPath(
                        path = rawPath,
                        color = Color(0xFF64748B),
                        style = Stroke(
                            width = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        )
                    )

                    // 2. Processed Output Fill & Line (cyan phosphor)
                    val procStroke = Path()
                    val procFill = Path()
                    for (i in 0 until bands) {
                        val x = i * stepX
                        val y = dbToY(telemetry.procFftBands[i])
                        if (i == 0) {
                            procStroke.moveTo(x, y)
                            procFill.moveTo(x, h)
                            procFill.lineTo(x, y)
                        } else {
                            procStroke.lineTo(x, y)
                            procFill.lineTo(x, y)
                        }
                    }
                    procFill.lineTo(w, h)
                    procFill.close()

                    drawPath(
                        path = procFill,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ConsoleColors.CyanBright.copy(alpha = 0.28f),
                                ConsoleColors.CyanAccent.copy(alpha = 0.02f)
                            )
                        )
                    )
                    drawPath(
                        path = procStroke,
                        color = ConsoleColors.CyanBright,
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // 3. Active 6-Band EQ + HPF + Notch Overlay Curve (centered around 0dB -> mid height)
                    val eqZeroY = h * 0.42f
                    val eqScalePx = h * 0.016f
                    val maxEqY = (h - 4f).coerceAtLeast(4f)
                    val eqPath = Path()
                    for (i in 0 until bands) {
                        val x = i * stepX
                        val y = (eqZeroY - telemetry.eqCurveBands[i] * eqScalePx).coerceIn(4f, maxEqY)
                        if (i == 0) eqPath.moveTo(x, y) else eqPath.lineTo(x, y)
                    }
                    drawLine(
                        color = ConsoleColors.AmberWarn.copy(alpha = 0.22f),
                        start = Offset(0f, eqZeroY),
                        end = Offset(w, eqZeroY),
                        strokeWidth = 1f
                    )
                    drawPath(
                        path = eqPath,
                        color = ConsoleColors.AmberWarn,
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // Active Anti-Feedback Notch Markers
                for (freq in telemetry.activeNotchFreqs) {
                    val nx = freqToX(freq)
                    drawLine(
                        color = ConsoleColors.CrimsonClip,
                        start = Offset(nx, 0f),
                        end = Offset(nx, h),
                        strokeWidth = 2f
                    )
                }
            }

            // Frequency axis labels bottom overlay
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("20", "60", "125", "290", "650", "1.8k", "3.2k", "6.8k", "12k", "20k").forEach { lbl ->
                    Text(
                        text = lbl,
                        color = ConsoleColors.TextMuted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendChip(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Canvas(modifier = Modifier.size(6.dp)) {
            drawCircle(color = color, radius = 3.dp.toPx())
        }
        Text(
            text = label,
            color = ConsoleColors.TextSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
