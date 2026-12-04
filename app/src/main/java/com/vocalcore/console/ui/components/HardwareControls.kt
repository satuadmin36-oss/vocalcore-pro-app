package com.vocalcore.console.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocalcore.console.ui.theme.ConsoleColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Brushed-gunmetal hardware bay enclosure with subtle 3D top/bottom bevel and corner rack screws.
 */
@Composable
fun HardwareChassisPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    showScrews: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ConsoleColors.GunmetalMid,
                        ConsoleColors.PanelBg,
                        Color(0xFF10131A)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ConsoleColors.BezelHighlight,
                        ConsoleColors.BezelBorder,
                        ConsoleColors.BezelShadow
                    )
                ),
                shape = shape
            )
    ) {
        content()
        if (showScrews) {
            RackScrew(Modifier.align(Alignment.TopStart).padding(3.dp))
            RackScrew(Modifier.align(Alignment.TopEnd).padding(3.dp))
            RackScrew(Modifier.align(Alignment.BottomStart).padding(3.dp))
            RackScrew(Modifier.align(Alignment.BottomEnd).padding(3.dp))
        }
    }
}

@Composable
private fun RackScrew(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(5.dp)) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val r = size.minDimension * 0.45f
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(color = ConsoleColors.BezelShadow, radius = r + 0.5f, center = c)
        drawCircle(color = ConsoleColors.ScrewMetal, radius = r, center = c)
        drawLine(
            color = ConsoleColors.ScrewSlot,
            start = Offset(c.x - r * 0.6f, c.y - r * 0.6f),
            end = Offset(c.x + r * 0.6f, c.y + r * 0.6f),
            strokeWidth = 1f
        )
    }
}

/**
 * Classy brushed-gold engraved owner nameplate ("Iis Ndu") with tap-to-edit action.
 */
@Composable
fun OwnerNameplateBadge(
    ownerName: String = "Iis Ndu",
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = modifier
            .widthIn(max = 112.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        ConsoleColors.GoldDark,
                        ConsoleColors.GoldHighlight,
                        ConsoleColors.GoldMid,
                        ConsoleColors.GoldHighlight,
                        ConsoleColors.GoldDark
                    )
                )
            )
            .border(1.dp, Color(0xFFFFEBA8).copy(alpha = 0.65f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Canvas(modifier = Modifier.size(3.5.dp)) {
            if (size.width > 1f) drawCircle(color = ConsoleColors.GoldEngravedText.copy(alpha = 0.6f))
        }
        Text(
            text = ownerName.uppercase(),
            color = ConsoleColors.GoldEngravedText,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.9.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (onClick != null) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit Owner Name",
                tint = ConsoleColors.GoldEngravedText.copy(alpha = 0.8f),
                modifier = Modifier.size(9.dp)
            )
        } else {
            Canvas(modifier = Modifier.size(3.5.dp)) {
                if (size.width > 1f) drawCircle(color = ConsoleColors.GoldEngravedText.copy(alpha = 0.6f))
            }
        }
    }
}

/**
 * Tactile 3D hardware ON/OFF rocker switch with glowing LED indicator and physical toggle tilt.
 */
@Composable
fun HardwareRockerSwitch(
    label: String,
    isOn: Boolean,
    onLedColor: Color = ConsoleColors.EmeraldOptimal,
    offLedColor: Color = ConsoleColors.CrimsonClip,
    enabled: Boolean = true,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(5.dp)
    val activeColor = if (isOn) onLedColor else offLedColor
    Row(
        modifier = modifier
            .height(26.dp)
            .clip(shape)
            .background(ConsoleColors.RecessedWell)
            .border(1.dp, activeColor.copy(alpha = 0.65f), shape)
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // LED status indicator dot
        Canvas(modifier = Modifier.size(6.dp)) {
            if (size.width > 1f) {
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                drawCircle(
                    color = activeColor.copy(alpha = 0.35f),
                    radius = size.minDimension * 0.5f,
                    center = c
                )
                drawCircle(
                    color = activeColor,
                    radius = size.minDimension * 0.34f,
                    center = c
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                color = ConsoleColors.TextSecondary,
                fontSize = 6.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                lineHeight = 7.sp,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = if (isOn) "ON" else "OFF",
                color = activeColor,
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                lineHeight = 9.sp,
                maxLines = 1,
                softWrap = false
            )
        }

        // Physical 3D rocker paddle
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF0A0D13))
                .border(1.dp, Color(0xFF2B3548), RoundedCornerShape(3.dp))
                .padding(1.5.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(if (isOn) Alignment.CenterEnd else Alignment.CenterStart)
                    .width(9.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            if (isOn) {
                                listOf(Color(0xFF6B7B93), Color(0xFF394456))
                            } else {
                                listOf(Color(0xFF475264), Color(0xFF222834))
                            }
                        )
                    )
                    .border(
                        0.7.dp,
                        if (isOn) activeColor.copy(alpha = 0.7f) else Color(0xFF526078),
                        RoundedCornerShape(2.dp)
                    )
            )
        }
    }
}

/**
 * Tappable circular Owner Portrait ("IIS NDU") surrounded by a 60fps 24-bar audio-reactive
 * Equalizer spectrum ring driven by C++ Oboe FFT bands and output peak level.
 */
@Composable
fun OwnerPhotoEqualizerBadge(
    avatarBitmap: ImageBitmap?,
    fftBands: FloatArray,
    outputPeakDbfs: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val levelNorm = ((outputPeakDbfs + 54f) / 54f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // 60fps Audio-Reactive Radial Equalizer Ring + Ambient Output Halo
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 8f || size.height <= 8f) return@Canvas
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val maxR = size.minDimension * 0.5f
            val innerR = (maxR * 0.68f).coerceAtLeast(4f)
            val maxBarLen = (maxR - innerR - 1f).coerceAtLeast(1f)

            if (levelNorm > 0.04f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ConsoleColors.CyanBright.copy(alpha = (0.38f * levelNorm).coerceIn(0f, 0.45f)),
                            ConsoleColors.GoldHighlight.copy(alpha = (0.18f * levelNorm).coerceIn(0f, 0.25f)),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = maxR
                    ),
                    radius = maxR,
                    center = Offset(cx, cy)
                )
            }

            val barCount = 24
            val bandsSize = fftBands.size
            for (i in 0 until barCount) {
                val bandIdx = if (bandsSize > 0) ((i * bandsSize) / barCount).coerceIn(0, bandsSize - 1) else 0
                val db = if (bandsSize > 0) fftBands[bandIdx] else -84f
                val bandEnergy = ((db + 74f) / 68f).coerceIn(0.08f, 1f)
                val barLen = (maxBarLen * (0.18f + 0.82f * bandEnergy)).coerceIn(1f, maxBarLen)

                val angleRad = (i.toDouble() / barCount.toDouble()) * (2.0 * PI) - (PI / 2.0)
                val startPt = Offset(
                    cx + (innerR * cos(angleRad)).toFloat(),
                    cy + (innerR * sin(angleRad)).toFloat()
                )
                val endPt = Offset(
                    cx + ((innerR + barLen) * cos(angleRad)).toFloat(),
                    cy + ((innerR + barLen) * sin(angleRad)).toFloat()
                )

                val ledColor = when (i % 3) {
                    0 -> ConsoleColors.CyanBright
                    1 -> ConsoleColors.EmeraldOptimal
                    else -> ConsoleColors.GoldHighlight
                }
                drawLine(
                    color = ledColor.copy(alpha = (0.45f + 0.55f * bandEnergy).coerceIn(0.35f, 1f)),
                    start = startPt,
                    end = endPt,
                    strokeWidth = 2.0f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Crisp Center Owner Portrait / Camera Placeholder
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF283142), Color(0xFF121620))
                    )
                )
                .border(
                    width = 1.dp,
                    color = if (levelNorm > 0.25f) ConsoleColors.GoldHighlight else ConsoleColors.BezelHighlight,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap,
                    contentDescription = "Iis Ndu Owner Photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AddAPhoto,
                    contentDescription = "Set Owner Photo",
                    tint = ConsoleColors.GoldHighlight,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

/**
 * Backlit hardware pushbutton with 3D cap bevel and LED glow indicator strip.
 */
@Composable
fun HardwarePushButton(
    label: String,
    active: Boolean,
    ledColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inactiveTextColor: Color = ConsoleColors.TextSecondary,
    height: Dp = 26.dp
) {
    val shape = RoundedCornerShape(5.dp)
    val bgBrush = if (active) {
        Brush.verticalGradient(
            colors = listOf(
                ledColor.copy(alpha = 0.36f),
                ledColor.copy(alpha = 0.18f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF283040),
                Color(0xFF171C26)
            )
        )
    }
    val borderCol = if (active) ledColor.copy(alpha = 0.9f) else ConsoleColors.BezelHighlight

    Column(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderCol, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (active) ledColor else Color(0xFF333D4F))
        )
        Text(
            text = label,
            color = if (active) Color.White else inactiveTextColor,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Interactive hardware rotary knob with glowing 270-degree LED collar ring and knurled cap.
 * Supports smooth vertical & circular dragging.
 */
@Composable
fun RotaryDspKnob(
    label: String,
    valueNormalized: Float,
    valueText: String,
    ledColor: Color,
    enabled: Boolean = true,
    isAutoDriven: Boolean = false,
    onValueChange: (Float) -> Unit,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    knobSize: Dp = 32.dp
) {
    val currentVal by rememberUpdatedState(valueNormalized.coerceIn(0f, 1f))
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentEnabled by rememberUpdatedState(enabled)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = if (isAutoDriven) ledColor.copy(alpha = 0.9f) else ConsoleColors.TextSecondary,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )

        Canvas(
            modifier = Modifier
                .size(knobSize)
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (currentEnabled) onTap?.invoke()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        if (!currentEnabled) return@detectDragGestures
                        change.consume()
                        val delta = (-dragAmount.y + dragAmount.x * 0.45f) / 115f
                        currentOnChange((currentVal + delta).coerceIn(0f, 1f))
                    }
                }
        ) {
            if (size.width <= 8f || size.height <= 8f) return@Canvas
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val outerR = size.minDimension * 0.44f
            val ringPad = (cx - outerR).coerceAtLeast(2f)

            // 270-deg dark LED track arc (135 deg to 405 deg)
            drawArc(
                color = Color(0xFF0A0D13),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(ringPad, ringPad),
                size = Size((outerR * 2f).coerceAtLeast(1f), (outerR * 2f).coerceAtLeast(1f)),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )

            // Glowing active LED collar arc
            val sweep = (270f * currentVal).coerceIn(2f, 270f)
            drawArc(
                color = ledColor,
                startAngle = 135f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(ringPad, ringPad),
                size = Size((outerR * 2f).coerceAtLeast(1f), (outerR * 2f).coerceAtLeast(1f)),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )

            // Brushed gunmetal 3D knob body
            val capR = (outerR * 0.72f).coerceAtLeast(2f)
            drawCircle(
                color = ConsoleColors.BezelShadow,
                radius = capR + 1.5f,
                center = Offset(cx, cy + 1f)
            )
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF434D60), Color(0xFF1B212D))
                ),
                radius = capR,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color(0xFF637087),
                radius = (capR * 0.86f).coerceAtLeast(1f),
                center = Offset(cx, cy),
                style = Stroke(width = 1f)
            )

            // Pointer notch line
            val angleDeg = 135.0 + 270.0 * currentVal
            val rad = angleDeg * (PI / 180.0)
            val pStart = Offset(
                cx + (capR * 0.25f * cos(rad)).toFloat(),
                cy + (capR * 0.25f * sin(rad)).toFloat()
            )
            val pEnd = Offset(
                cx + (capR * 0.88f * cos(rad)).toFloat(),
                cy + (capR * 0.88f * sin(rad)).toFloat()
            )
            drawLine(
                color = Color.White,
                start = pStart,
                end = pEnd,
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )
        }

        Text(
            text = valueText,
            color = ConsoleColors.TextPrimary,
            style = TextStyle(
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Shared printed dB scale markings column placed cleanly beside channel faders.
 */
@Composable
fun FaderDbScaleRail(modifier: Modifier = Modifier) {
    val marks = listOf("+10", "+5", "0", "-5", "-10", "-20", "-40", "-∞")
    Column(
        modifier = modifier.padding(top = 14.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End
    ) {
        marks.forEach { m ->
            Text(
                text = m,
                color = if (m == "0") ConsoleColors.CyanBright else ConsoleColors.TextMuted,
                fontSize = 7.sp,
                fontWeight = if (m == "0") FontWeight.ExtraBold else FontWeight.Normal,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Realistic 3D vertical studio channel fader with recessed track slot & sculpted metallic cap.
 */
@Composable
fun HardwareVerticalFader(
    label: String,
    valueNormalized: Float,
    valueReadout: String,
    accentColor: Color,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentVal by rememberUpdatedState(valueNormalized.coerceIn(0f, 1f))
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentEnabled by rememberUpdatedState(enabled)

    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = accentColor,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )

        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        if (!currentEnabled) return@detectDragGestures
                        change.consume()
                        val h = size.height.toFloat().coerceAtLeast(16f)
                        val capH = 22f
                        val travel = (h - capH).coerceAtLeast(1f)
                        val y = (change.position.y - capH * 0.5f).coerceIn(0f, travel)
                        currentOnChange((1f - y / travel).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        if (!currentEnabled) return@detectTapGestures
                        val h = size.height.toFloat().coerceAtLeast(16f)
                        val capH = 22f
                        val travel = (h - capH).coerceAtLeast(1f)
                        val y = (pos.y - capH * 0.5f).coerceIn(0f, travel)
                        currentOnChange((1f - y / travel).coerceIn(0f, 1f))
                    }
                }
        ) {
            if (size.width <= 8f || size.height <= 20f) return@Canvas
            val w = size.width
            val h = size.height
            val cx = w * 0.5f

            val capH = 18.dp.toPx().coerceAtMost(h * 0.35f)
            val capW = (w * 0.78f).coerceIn(12f, 28.dp.toPx().coerceAtLeast(12f))
            val slotTop = capH * 0.5f
            val slotBot = (h - capH * 0.5f).coerceAtLeast(slotTop + 1f)
            val travel = (slotBot - slotTop).coerceAtLeast(1f)

            // Printed tick lines along fader slot
            val tickFractions = listOf(0.0f, 0.14f, 0.28f, 0.42f, 0.56f, 0.72f, 0.86f, 1.0f)
            for ((idx, frac) in tickFractions.withIndex()) {
                val ty = slotTop + frac * travel
                val isUnity = idx == 2
                val tickHalf = if (isUnity) capW * 0.55f else capW * 0.42f
                drawLine(
                    color = if (isUnity) ConsoleColors.CyanBright.copy(alpha = 0.7f) else ConsoleColors.TextMuted.copy(alpha = 0.45f),
                    start = Offset(cx - tickHalf, ty),
                    end = Offset(cx + tickHalf, ty),
                    strokeWidth = if (isUnity) 1.5f else 1f
                )
            }

            // Recessed dark fader track groove
            val grooveW = 4.dp.toPx().coerceAtLeast(3f)
            drawRoundRect(
                color = ConsoleColors.RecessedWell,
                topLeft = Offset(cx - grooveW * 0.5f, slotTop),
                size = Size(grooveW, travel),
                cornerRadius = CornerRadius(2f, 2f)
            )

            // Active accent fill below fader cap
            val capCenterY = slotTop + (1f - currentVal) * travel
            val fillH = (slotBot - capCenterY).coerceAtLeast(0f)
            if (fillH > 1f) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.55f),
                    topLeft = Offset(cx - 1.5f, capCenterY),
                    size = Size(3f, fillH),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }

            // 3D Sculpted Metallic Fader Cap
            val capLeft = cx - capW * 0.5f
            val capTop = (capCenterY - capH * 0.5f).coerceIn(0f, (h - capH).coerceAtLeast(0f))
            // Drop shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.7f),
                topLeft = Offset(capLeft, capTop + 2.dp.toPx()),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            // Metallic brushed body
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ConsoleColors.FaderCapTop,
                        ConsoleColors.FaderCapMid,
                        ConsoleColors.FaderCapBottom,
                        ConsoleColors.FaderCapMid
                    ),
                    startY = capTop,
                    endY = capTop + capH
                ),
                topLeft = Offset(capLeft, capTop),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            // Bevel edge
            drawRoundRect(
                color = Color(0xFFB8C4D6).copy(alpha = 0.45f),
                topLeft = Offset(capLeft, capTop),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = Stroke(width = 1f)
            )
            // Crisp center index hairline
            drawLine(
                color = Color.White,
                start = Offset(capLeft + 2f, capTop + capH * 0.5f),
                end = Offset(capLeft + capW - 2f, capTop + capH * 0.5f),
                strokeWidth = 2f
            )
        }

        Text(
            text = valueReadout,
            color = ConsoleColors.TextPrimary,
            style = TextStyle(
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}
