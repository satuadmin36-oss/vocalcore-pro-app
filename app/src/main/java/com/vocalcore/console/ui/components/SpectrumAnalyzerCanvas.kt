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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.audio.DspActionTickerItem
import com.vocalcore.console.audio.DspTelemetrySnapshot
import com.vocalcore.console.audio.HealthStatus
import com.vocalcore.console.ui.theme.ConsoleColors
import kotlin.math.log10

/**
 * Recessed Glass OLED/TFT Display Screen hosting the 60fps Dual FFT Spectrum,
 * 6-Band EQ Overlay, Classifier HUD, and Live Action Ticker.
 */
@Composable
fun SpectrumAnalyzerCanvas(
    telemetry: DspTelemetrySnapshot,
    actionFeed: List<DspActionTickerItem>,
    modifier: Modifier = Modifier
) {
    val bezelShape = RoundedCornerShape(7.dp)
    Column(
        modifier = modifier
            .clip(bezelShape)
            .background(ConsoleColors.OledGlassBg)
            .border(
                width = 1.5.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ConsoleColors.BezelShadow,
                        Color(0xFF1A2230),
                        ConsoleColors.BezelHighlight.copy(alpha = 0.7f)
                    )
                ),
                shape = bezelShape
            )
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Tier 1 Header: Screen Title + Legend + Live Singing/Speech Classifier (never clips on 20:9 phone)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = "OLED FFT",
                    color = ConsoleColors.TextPrimary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false
                )
                LegendChip(color = ConsoleColors.TextMuted, label = "RAW")
                LegendChip(color = ConsoleColors.CyanBright, label = "DSP")
                LegendChip(color = ConsoleColors.AmberWarn, label = "EQ")
            }

            val isSinging = telemetry.singingConfidence >= 0.52f
            val modeLabel = if (isSinging) {
                "SING · REV ${(telemetry.activeReverbMix * 100).toInt()}%"
            } else {
                "HOST SPEECH · DRY"
            }
            val modeColor = if (isSinging) ConsoleColors.CyanBright else ConsoleColors.EmeraldOptimal

            Text(
                text = modeLabel,
                color = modeColor,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Main 60fps FFT & EQ Graph inside OLED glass
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF070C14), Color(0xFF030508))
                    )
                )
                .border(1.dp, Color(0xFF151E2C), RoundedCornerShape(4.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 4.dp)) {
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
                        color = Color(0xFF172233),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (db == 0f) 1.5f else 1f
                    )
                }

                // Vertical Log Frequency Grid
                val gridFreqs = listOf(50f, 100f, 250f, 500f, 1000f, 2500f, 5000f, 10000f)
                for (f in gridFreqs) {
                    val x = freqToX(f)
                    drawLine(
                        color = Color(0xFF121B28),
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
                            width = 1.8f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f), 0f)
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
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // 3. Active 6-Band EQ + HPF + Notch Overlay Curve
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
                        style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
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

            // Compact top-left & top-right corner HUD inside OLED screen
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (telemetry.isFemaleTimbre) "VOICE: HIGH" else "VOICE: WARM",
                    color = ConsoleColors.TextSecondary.copy(alpha = 0.85f),
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "GATE ${telemetry.activeGateThreshDb.toInt()}dB · HPF ${telemetry.activeHpfHz.toInt()}Hz · NOTCH ${telemetry.activeNotchCount}",
                    color = if (telemetry.gateOpen) ConsoleColors.EmeraldOptimal else ConsoleColors.TextMuted,
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Frequency axis labels bottom overlay
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("20", "80", "250", "650", "1.8k", "3.2k", "6.8k", "20k").forEach { lbl ->
                    Text(
                        text = lbl,
                        color = ConsoleColors.TextMuted,
                        fontSize = 7.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Embedded OLED Footer Strip: Health Status + Live Scrolling Action Ticker
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0F18), RoundedCornerShape(3.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val healthColor = when (telemetry.healthStatus) {
                HealthStatus.CRYSTAL_CLEAR -> ConsoleColors.EmeraldOptimal
                HealthStatus.INPUT_CLIPPING -> ConsoleColors.CrimsonClip
                HealthStatus.FEEDBACK_SUPPRESSED -> ConsoleColors.AmberWarn
            }
            val shortHealth = when (telemetry.healthStatus) {
                HealthStatus.CRYSTAL_CLEAR -> "OPTIMAL"
                HealthStatus.INPUT_CLIPPING -> "CLIP WARN"
                HealthStatus.FEEDBACK_SUPPRESSED -> "NOTCH ON"
            }
            Text(
                text = shortHealth,
                color = healthColor,
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false
            )
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(actionFeed, key = { it.id }) { item ->
                    Text(
                        text = "[${item.timestamp}] ${item.message}",
                        color = ConsoleColors.TextSecondary,
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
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
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Canvas(modifier = Modifier.size(5.dp)) {
            if (size.width > 1f) {
                drawCircle(color = color, radius = (size.minDimension * 0.45f))
            }
        }
        Text(
            text = label,
            color = ConsoleColors.TextSecondary,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
    }
}
