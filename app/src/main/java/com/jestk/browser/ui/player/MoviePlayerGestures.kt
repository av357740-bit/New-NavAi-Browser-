// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import android.app.Activity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

/**
 * Combines MX/VLC-style movie gestures:
 * - Single tap: toggle controls
 * - Double tap left / right / center: rewind / forward / play-pause
 * - Long press: temporary 2x / 3x speed hold
 * - Right vertical swipe: Volume | Left vertical swipe: Brightness
 * - Horizontal swipe: live seek preview
 * - Multi-touch pinch-to-zoom (1x..4x) & pan
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun Modifier.moviePlayerGestures(
    activity: Activity?,
    controller: MoviePlayerController,
    state: MoviePlayerUiState,
    containerWidthPx: Float,
    containerHeightPx: Float,
): Modifier {
    if (state.isControlsLocked) {
        return this.pointerInput(Unit) {
            detectTapGestures(onTap = { controller.toggleControlsVisible() })
        }
    }

    val skipMs = state.skipSeconds * 1000L

    return this
        .pointerInput(skipMs, state.zoomScale, containerWidthPx) {
            detectTapGestures(
                onTap = { controller.toggleControlsVisible() },
                onDoubleTap = { offset ->
                    when {
                        state.zoomScale > 1.05f -> controller.resetZoom()
                        offset.x < containerWidthPx * 0.35f -> controller.skipBy(-skipMs, isDoubleTap = true)
                        offset.x > containerWidthPx * 0.65f -> controller.skipBy(skipMs, isDoubleTap = true)
                        else -> controller.togglePlayPause()
                    }
                },
                onLongPress = { controller.beginTempSpeedHold() },
                onPress = {
                    tryAwaitRelease()
                    if (controller.state.value.isTempSpeedActive) {
                        controller.endTempSpeedHold()
                    }
                },
            )
        }
        .pointerInput(containerWidthPx, containerHeightPx) {
            awaitEachGesture {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                val startX = firstDown.position.x
                val startY = firstDown.position.y
                val isLeftSide = startX < containerWidthPx * 0.5f

                var mode = DragMode.NONE
                var startVol = controller.state.value.systemVolumeFraction
                var startBright = controller.state.value.brightnessFraction
                var startPos = controller.state.value.positionMs
                var targetSeekMs = startPos
                var zoomAccum = controller.state.value.zoomScale
                var panX = controller.state.value.panX
                var panY = controller.state.value.panY
                val touchSlop = viewConfiguration.touchSlop

                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) {
                        if (mode == DragMode.SEEK) {
                            controller.seekTo(targetSeekMs)
                            controller.clearHud()
                        }
                        break
                    }

                    // Pinch-to-zoom & pan whenever 2+ fingers touch.
                    if (event.changes.size >= 2) {
                        mode = DragMode.PINCH
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        zoomAccum = (zoomAccum * zoomChange).coerceIn(MoviePlayerConstants.MIN_ZOOM, MoviePlayerConstants.MAX_ZOOM)
                        panX = MoviePlayerUtils.clampPan(panX + panChange.x, containerWidthPx, zoomAccum)
                        panY = MoviePlayerUtils.clampPan(panY + panChange.y, containerHeightPx, zoomAccum)
                        controller.updateZoomPan(zoomAccum, panX, panY)
                        event.changes.forEach { it.consume() }
                        continue
                    }

                    if (mode == DragMode.PINCH) continue

                    val change = event.changes.first()
                    val dx = change.position.x - startX
                    val dy = change.position.y - startY

                    // When already zoomed in, single-finger drag pans the picture.
                    if (controller.state.value.zoomScale > 1.05f && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        val pan = change.position - change.previousPosition
                        val nextX = MoviePlayerUtils.clampPan(controller.state.value.panX + pan.x, containerWidthPx, controller.state.value.zoomScale)
                        val nextY = MoviePlayerUtils.clampPan(controller.state.value.panY + pan.y, containerHeightPx, controller.state.value.zoomScale)
                        controller.updateZoomPan(controller.state.value.zoomScale, nextX, nextY)
                        change.consume()
                        continue
                    }

                    if (mode == DragMode.NONE && (abs(dx) > touchSlop * 1.4f || abs(dy) > touchSlop * 1.4f)) {
                        mode = if (abs(dx) > abs(dy) * 1.2f) DragMode.SEEK
                        else if (isLeftSide) DragMode.BRIGHTNESS else DragMode.VOLUME
                        startVol = controller.state.value.systemVolumeFraction
                        startBright = controller.state.value.brightnessFraction
                        startPos = controller.state.value.positionMs
                    }

                    when (mode) {
                        DragMode.VOLUME -> {
                            val delta = -dy / (containerHeightPx * 0.65f).coerceAtLeast(1f)
                            controller.setSystemVolumeFraction(startVol + delta)
                            change.consume()
                        }
                        DragMode.BRIGHTNESS -> {
                            val delta = -dy / (containerHeightPx * 0.65f).coerceAtLeast(1f)
                            controller.setBrightnessFraction(activity, startBright + delta)
                            change.consume()
                        }
                        DragMode.SEEK -> {
                            val dur = controller.state.value.durationMs
                            val deltaMs = ((dx / containerWidthPx.coerceAtLeast(1f)) * 90_000f).toLong()
                            targetSeekMs = if (dur > 0L) (startPos + deltaMs).coerceIn(0L, dur) else (startPos + deltaMs).coerceAtLeast(0L)
                            val label = "${MoviePlayerUtils.formatTime(targetSeekMs)} (${MoviePlayerUtils.formatSignedSeconds(targetSeekMs - startPos)})"
                            val frac = if (dur > 0L) targetSeekMs.toFloat() / dur.toFloat() else 0f
                            controller.showHud(MovieGestureHudKind.SEEK, frac, label, autoClearMs = null)
                            change.consume()
                        }
                        else -> Unit
                    }
                }
            }
        }
}

private enum class DragMode { NONE, VOLUME, BRIGHTNESS, SEEK, PINCH }
