// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.R

internal val PlayerAccentCyan = Color(0xFF4FC3F7)
internal val PlayerDownloadedGreen = Color(0xFF4CAF50)
internal val PlayerAbLoopGold = Color(0xFFFFCA28)

/** Seek bar showing exact downloaded byte ranges (green), buffered segment, played line, and A-B markers. */
@Composable
fun DualProgressSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    downloadTotalBytes: Long,
    downloadRanges: List<LongRange>,
    downloadComplete: Boolean,
    loopStartMs: Long?,
    loopEndMs: Long?,
    onSeek: (Long) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val playFraction = if (isDragging) dragFraction else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val bufFraction = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(durationMs) {
                detectTapGestures { off ->
                    if (durationMs > 0L) onSeek(((off.x / widthPx).coerceIn(0f, 1f) * durationMs).toLong())
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { off -> isDragging = true; dragFraction = (off.x / widthPx).coerceIn(0f, 1f) },
                    onHorizontalDrag = { change, _ -> dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f); change.consume() },
                    onDragEnd = {
                        isDragging = false
                        if (durationMs > 0L) onSeek((dragFraction * durationMs).toLong())
                    },
                    onDragCancel = { isDragging = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(20.dp)) {
            val cy = size.height / 2f
            val h = 5.dp.toPx()
            val top = cy - h / 2f
            drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, top), Size(size.width, h), CornerRadius(h, h))
            if (!downloadComplete && downloadTotalBytes > 0L) {
                downloadRanges.forEach { range ->
                    val s = (range.first.toFloat() / downloadTotalBytes).coerceIn(0f, 1f) * size.width
                    val e = ((range.last + 1L).toFloat() / downloadTotalBytes).coerceIn(0f, 1f) * size.width
                    if (e > s) drawRect(PlayerDownloadedGreen.copy(alpha = 0.72f), Offset(s, top), Size(e - s, h))
                }
            } else {
                drawRoundRect(PlayerDownloadedGreen.copy(alpha = 0.45f), Offset(0f, top), Size(size.width, h), CornerRadius(h, h))
            }
            drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(0f, top), Size(size.width * bufFraction, h), CornerRadius(h, h))
            drawRoundRect(PlayerAccentCyan, Offset(0f, top), Size(size.width * playFraction, h), CornerRadius(h, h))
            if (durationMs > 0L) {
                loopStartMs?.let { a -> drawCircle(PlayerAbLoopGold, 4.dp.toPx(), Offset((a.toFloat() / durationMs).coerceIn(0f, 1f) * size.width, cy)) }
                loopEndMs?.let { b -> drawCircle(PlayerAbLoopGold, 4.dp.toPx(), Offset((b.toFloat() / durationMs).coerceIn(0f, 1f) * size.width, cy)) }
            }
            drawCircle(Color.White, 7.dp.toPx(), Offset(size.width * playFraction, cy))
        }
    }
}

@Composable
fun GestureHudCard(hud: MovieGestureHud, modifier: Modifier = Modifier) {
    val icon = when (hud.kind) {
        MovieGestureHudKind.VOLUME -> Icons.AutoMirrored.Filled.VolumeUp
        MovieGestureHudKind.BRIGHTNESS -> Icons.Default.BrightnessHigh
        MovieGestureHudKind.SPEED_HOLD -> Icons.Default.FastForward
        MovieGestureHudKind.SKIP_BACK -> Icons.Default.FastRewind
        MovieGestureHudKind.SKIP_FORWARD -> Icons.Default.FastForward
        MovieGestureHudKind.ZOOM -> Icons.Default.ZoomIn
        else -> Icons.Default.PlayArrow
    }
    Column(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = PlayerAccentCyan, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(4.dp))
        Text(hud.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (hud.kind == MovieGestureHudKind.VOLUME || hud.kind == MovieGestureHudKind.BRIGHTNESS) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.width(96.dp).height(4.dp).background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(2.dp))) {
                Box(Modifier.fillMaxWidth(hud.valueFraction.coerceIn(0f, 1f)).height(4.dp).background(PlayerAccentCyan, RoundedCornerShape(2.dp)))
            }
        }
    }
}

@Composable
fun resizeModeLabel(mode: MovieResizeMode): String = stringResource(
    when (mode) {
        MovieResizeMode.FIT -> R.string.player_aspect_fit
        MovieResizeMode.FILL -> R.string.player_aspect_fill
        MovieResizeMode.ZOOM -> R.string.player_aspect_zoom
        MovieResizeMode.STRETCH -> R.string.player_aspect_stretch
        MovieResizeMode.RATIO_16_9 -> R.string.player_aspect_16_9
        MovieResizeMode.RATIO_4_3 -> R.string.player_aspect_4_3
    },
)
