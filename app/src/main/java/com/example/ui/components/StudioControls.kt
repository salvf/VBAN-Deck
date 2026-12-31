package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.AudioMath
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioGreen
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioYellow
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Custom hardware-inspired horizontal studio fader with detent tick marks (-60..+12 dB),
 * tactile 0 dB snap haptic feedback, and double-tap to reset to 0.0 dB.
 */
@Composable
fun StudioFader(
    gainDb: Float,
    accentColor: Color,
    isMuted: Boolean,
    contentDesc: String,
    testTag: String,
    onValueChange: (db: Float, isFinal: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var lastZeroSnap by remember { mutableStateOf(gainDb == 0f) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val normalized = AudioMath.dbToFader(gainDb)
    val zeroNorm = AudioMath.dbToFader(0f)
    val activeColor = if (isMuted) TextMuted else accentColor

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp) // Full 48dp accessible touch target
            .testTag(testTag)
            .semantics { contentDescription = "$contentDesc ${AudioMath.formatDb(gainDb)}" }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onValueChange(0f, true)
                    },
                    onTap = { offset ->
                        val pad = 16.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        val pos = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                        val db = AudioMath.faderToDb(pos)
                        if (db == 0f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onValueChange(db, true)
                    }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val pad = 16.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        val pos = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                        onValueChange(AudioMath.faderToDb(pos), false)
                    },
                    onDragEnd = {
                        onValueChange(gainDb, true)
                    },
                    onDragCancel = {
                        onValueChange(gainDb, true)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val pad = 16.dp.toPx()
                        val usable = (trackWidthPx - pad * 2f).coerceAtLeast(1f)
                        val pos = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                        val db = AudioMath.faderToDb(pos)
                        val snappedNow = (db == 0f)
                        if (snappedNow && !lastZeroSnap) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        lastZeroSnap = snappedNow
                        onValueChange(db, false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
        ) {
            trackWidthPx = size.width
            val pad = 16.dp.toPx()
            val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
            val cy = size.height / 2f
            val trackH = 6.dp.toPx()

            // Subtle scale ticks (-48, -36, -24, -12, -6, 0, +6, +12)
            val tickDbs = floatArrayOf(-48f, -36f, -24f, -12f, -6f, 0f, 6f, 12f)
            tickDbs.forEach { db ->
                val x = pad + AudioMath.dbToFader(db) * usableW
                val isZero = db == 0f
                val tickH = if (isZero) 11.dp.toPx() else 5.dp.toPx()
                val tickColor = if (isZero) activeColor.copy(alpha = 0.85f) else StudioOutline
                drawLine(
                    color = tickColor,
                    start = Offset(x, cy - trackH / 2f - 3.dp.toPx() - tickH),
                    end = Offset(x, cy - trackH / 2f - 3.dp.toPx()),
                    strokeWidth = if (isZero) 2.dp.toPx() else 1.dp.toPx()
                )
                drawLine(
                    color = tickColor,
                    start = Offset(x, cy + trackH / 2f + 3.dp.toPx()),
                    end = Offset(x, cy + trackH / 2f + 3.dp.toPx() + tickH),
                    strokeWidth = if (isZero) 2.dp.toPx() else 1.dp.toPx()
                )
            }

            // Recessed track groove
            drawRoundRect(
                color = Color(0xFF0A0D12),
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )

            // Active fill from 0 dB or left edge to thumb
            val thumbX = pad + normalized * usableW
            val zeroX = pad + zeroNorm * usableW
            val fillLeft = pad
            val fillW = (thumbX - fillLeft).coerceAtLeast(0f)
            if (fillW > 1f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(activeColor.copy(alpha = 0.35f), activeColor),
                        startX = pad,
                        endX = pad + usableW
                    ),
                    topLeft = Offset(fillLeft, cy - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
            }

            // Tiny unity notch dot
            drawCircle(
                color = Color(0xFF0E1116),
                radius = 1.6.dp.toPx(),
                center = Offset(zeroX, cy)
            )

            // Hardware fader cap (machined metallic block with glowing center slit)
            val capW = 24.dp.toPx()
            val capH = 26.dp.toPx()
            val capLeft = (thumbX - capW / 2f).coerceIn(0f, size.width - capW)
            val capTop = cy - capH / 2f

            // Soft outer glow when active
            if (!isMuted) {
                drawRoundRect(
                    color = activeColor.copy(alpha = 0.22f),
                    topLeft = Offset(capLeft - 2.dp.toPx(), capTop - 2.dp.toPx()),
                    size = Size(capW + 4.dp.toPx(), capH + 4.dp.toPx()),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )
            }

            drawRoundRect(
                color = StudioSurfaceElevated,
                topLeft = Offset(capLeft, capTop),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            // Subtle border
            drawRoundRect(
                color = if (isMuted) StudioOutline else activeColor.copy(alpha = 0.8f),
                topLeft = Offset(capLeft, capTop),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.3.dp.toPx())
            )
            // Glowing indicator slit
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(capLeft + capW / 2f - 1.5.dp.toPx(), capTop + 5.dp.toPx()),
                size = Size(3.dp.toPx(), capH - 10.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
            )
        }
    }
}

/**
 * Segmented hardware LED VU meter bar driven by real RMS/Peak dBFS audio readings.
 */
@Composable
fun VuMeterBar(
    rmsDbfs: Float,
    peakDbfs: Float,
    modifier: Modifier = Modifier,
    segments: Int = 24
) {
    val rmsNorm = AudioMath.meterDbToNormalized(rmsDbfs)
    val peakNorm = AudioMath.meterDbToNormalized(peakDbfs)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        val gap = 2.dp.toPx()
        val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(1f)
        val activeSegs = (rmsNorm * segments).toInt()
        val peakIdx = ((peakNorm * segments).toInt() - 1).coerceIn(-1, segments - 1)

        for (i in 0 until segments) {
            val fraction = i.toFloat() / segments.coerceAtLeast(1)
            val litColor = when {
                fraction >= 0.88f -> StudioCrimson
                fraction >= 0.68f -> StudioYellow
                else -> StudioEmerald
            }
            val isLit = i < activeSegs || i == peakIdx
            val drawColor = if (isLit) litColor else StudioSurfaceHigh
            drawRoundRect(
                color = drawColor,
                topLeft = Offset(i * (segW + gap), 0f),
                size = Size(segW, size.height),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
}

/**
 * Tactile console toggle button (A1/A2/A3/B1/B2/MUTE/SOLO/MONO/EQ) guaranteeing 48dp touch target.
 */
@Composable
fun ConsoleToggleButton(
    label: String,
    active: Boolean,
    activeColor: Color,
    activeBg: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) activeBg else Color(0xFF10141B),
        animationSpec = spring(stiffness = 500f),
        label = "toggle_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) activeColor else StudioOutline,
        animationSpec = spring(stiffness = 500f),
        label = "toggle_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (active) activeColor else TextSecondary,
        animationSpec = spring(stiffness = 500f),
        label = "toggle_text"
    )

    val stateDesc = stringResource(
        if (active) R.string.cd_toggle_on else R.string.cd_toggle_off,
        label
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .testTag(testTag)
            .clickable(onClick = onClick)
            .semantics { contentDescription = stateDesc },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color.Transparent,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = textColor,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Status pill with glowing dot for connection / streaming indicators.
 */
@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = dotColor.copy(alpha = 0.12f),
        shape = CircleShape,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = dotColor,
                maxLines = 1
            )
        }
    }
}

/**
 * Dialog letting the user customize a Voicemeeter Strip or Bus alias.
 */
@Composable
fun RenameChannelDialog(
    title: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.rename_dialog_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(24) },
                    label = { Text(stringResource(R.string.rename_input_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_channel_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                modifier = Modifier.testTag("rename_channel_confirm")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        }
    )
}
