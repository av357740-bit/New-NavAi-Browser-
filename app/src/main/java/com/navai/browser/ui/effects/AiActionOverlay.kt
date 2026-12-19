package com.navai.browser.ui.effects

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.ai.AiConnectorStore
import kotlin.math.roundToInt

private val AiCyan = Color(0xFF00D4FF)
private const val GLIDE_DURATION_MS = 250
private const val PULSE_DURATION_MS = 1400
private val HIGHLIGHT_STROKE_DP = 2.dp
private val HIGHLIGHT_CORNER_DP = 8.dp
private val CURSOR_SIZE_DP = 22.dp

/**
 * Non-interactive overlay showing where the AI is acting on screen:
 * - Soft glowing cyan pointer arrow (~22 dp) that glides in ~250 ms.
 * - Rounded 2 dp cyan highlight ring (~30% alpha) around the target element.
 * - Compact label describing the active step.
 * - Respects system ANIMATOR_DURATION_SCALE == 0 (static cursor, no glide).
 */
@Composable
fun AiActionOverlay(
    modifier: Modifier = Modifier,
) {
    val target by AiConnectorStore.visualTarget.collectAsStateWithLifecycle()
    val current = target ?: return

    val context = LocalContext.current
    val animationsDisabled = remember(context) { isAnimatorScaleZero(context) }

    val glideMs = if (animationsDisabled) 0 else GLIDE_DURATION_MS
    val cursorX by animateFloatAsState(current.centerXFraction, tween(glideMs), label = "AiCursorX")
    val cursorY by animateFloatAsState(current.centerYFraction, tween(glideMs), label = "AiCursorY")
    val ringLeft by animateFloatAsState(current.leftFraction, tween(glideMs), label = "AiRingLeft")
    val ringTop by animateFloatAsState(current.topFraction, tween(glideMs), label = "AiRingTop")
    val ringW by animateFloatAsState(current.widthFraction, tween(glideMs), label = "AiRingW")
    val ringH by animateFloatAsState(current.heightFraction, tween(glideMs), label = "AiRingH")

    val pulseAlpha = if (animationsDisabled) {
        0.9f
    } else {
        val transition = rememberInfiniteTransition(label = "AiCursorPulse")
        val value by transition.animateFloat(
            initialValue = 0.7f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(PULSE_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "AiPulseAlpha",
        )
        value
    }

    val density = LocalDensity.current
    val pointerPath = remember { Path() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        val maxWPx = with(density) { maxWidth.toPx() }
        val maxHPx = with(density) { maxHeight.toPx() }
        val strokePx = with(density) { HIGHLIGHT_STROKE_DP.toPx() }
        val cornerPx = with(density) { HIGHLIGHT_CORNER_DP.toPx() }
        val cursorPx = with(density) { CURSOR_SIZE_DP.toPx() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (current.isVisible && ringW > 0f && ringH > 0f) {
                drawRoundRect(
                    color = AiCyan.copy(alpha = 0.30f * pulseAlpha),
                    topLeft = Offset(ringLeft * maxWPx, ringTop * maxHPx),
                    size = Size(ringW * maxWPx, ringH * maxHPx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = strokePx),
                )
            }

            val cx = cursorX * maxWPx
            val cy = cursorY * maxHPx
            // Soft outer halo behind the arrow pointer.
            drawCircle(
                color = AiCyan.copy(alpha = 0.22f * pulseAlpha),
                radius = cursorPx * 0.65f,
                center = Offset(cx + cursorPx * 0.18f, cy + cursorPx * 0.28f),
            )

            pointerPath.reset()
            pointerPath.moveTo(cx, cy)
            pointerPath.lineTo(cx, cy + cursorPx)
            pointerPath.lineTo(cx + cursorPx * 0.30f, cy + cursorPx * 0.72f)
            pointerPath.lineTo(cx + cursorPx * 0.72f, cy + cursorPx * 0.72f)
            pointerPath.close()
            drawPath(pointerPath, color = AiCyan.copy(alpha = pulseAlpha))
            drawPath(pointerPath, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = strokePx * 0.55f))
        }

        if (current.label.isNotBlank()) {
            val labelX = (ringLeft * maxWPx).roundToInt().coerceIn(12, (maxWPx - 220f).toInt().coerceAtLeast(12))
            val labelY = ((ringTop * maxHPx) - with(density) { 26.dp.toPx() }).roundToInt().coerceAtLeast(8)
            Text(
                text = current.label,
                color = Color(0xFF061522),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .offset { IntOffset(labelX, labelY) }
                    .background(AiCyan.copy(alpha = 0.92f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private fun isAnimatorScaleZero(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}.getOrDefault(false)
