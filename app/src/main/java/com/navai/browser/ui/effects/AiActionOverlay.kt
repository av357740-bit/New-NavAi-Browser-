package com.navai.browser.ui.effects

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiAutomationSpeed
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.ai.AiVisualTarget
import kotlin.math.roundToInt

private val AiCyan = Color(0xFF00D4FF)
private val AiNeonCyan = Color(0xFF00F0FF)
private val PreviewBg = Color(0xEB051724)
private const val PULSE_DURATION_MS = 2400
private const val GLIDE_FAST_MS = 420
private const val GLIDE_NORMAL_MS = 780
private const val GLIDE_SLOW_MS = 1200
private const val OVERLAY_FADE_IN_MS = 280
private const val OVERLAY_FADE_OUT_MS = 520
private val HIGHLIGHT_STROKE_DP = 2.dp
private val HIGHLIGHT_CORNER_DP = 8.dp
private val CURSOR_SIZE_DP = 22.dp

private val DefaultRestTarget = AiVisualTarget(
    centerXFraction = 0.50f,
    centerYFraction = 0.50f,
    leftFraction = 0.50f,
    topFraction = 0.50f,
    widthFraction = 0f,
    heightFraction = 0f,
    label = "",
    isVisible = false,
)

/**
 * Non-interactive overlay showing where the AI is acting on screen (V6 §2.2, F1):
 * - Stays continuously visible throughout active multi-step runs (sticky [AiActionBannerController.isRunActive])
 *   and glides smoothly with calm [FastOutSlowInEasing] tween scaled by [AiAutomationSpeed].
 * - Displays a crisp glowing [AiVisualTarget.previewText] pill right beside the arrow/input box just before typing.
 * - Soft radial glow built in drawWithCache (never BlurMaskFilter or screen-sized RenderEffect).
 * - Zero pointer modifiers so touches pass through when unlocked; hidden from accessibility tree.
 */
@Composable
fun AiActionOverlay(
    modifier: Modifier = Modifier,
) {
    val target by AiConnectorStore.visualTarget.collectAsStateWithLifecycle()
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val isRunActive by AiActionBannerController.isRunActive.collectAsStateWithLifecycle()
    val speed by AiConnectorStore.automationSpeed.collectAsStateWithLifecycle()

    val isWorking = sessionState is AiSessionState.Working
    val shouldShow = isRunActive || isWorking || target != null

    var lastTarget by remember { mutableStateOf(DefaultRestTarget) }
    LaunchedEffect(target) {
        target?.let { lastTarget = it }
    }
    val current = target ?: lastTarget

    val context = LocalContext.current
    val animationsDisabled = remember(context) { isAnimatorScaleZero(context) }

    val visibilityAlpha by animateFloatAsState(
        targetValue = if (shouldShow) 1f else 0f,
        animationSpec = if (animationsDisabled) {
            tween(durationMillis = 0)
        } else {
            tween(durationMillis = if (shouldShow) OVERLAY_FADE_IN_MS else OVERLAY_FADE_OUT_MS, easing = FastOutSlowInEasing)
        },
        label = "AiCursorVisibility",
    )

    if (!shouldShow && visibilityAlpha <= 0.001f) {
        return
    }

    val glideMs = when (speed) {
        AiAutomationSpeed.FAST -> GLIDE_FAST_MS
        AiAutomationSpeed.NORMAL -> GLIDE_NORMAL_MS
        AiAutomationSpeed.SLOW -> GLIDE_SLOW_MS
    }

    val cursorX = remember { Animatable(current.centerXFraction) }
    val cursorY = remember { Animatable(current.centerYFraction) }
    val glideSpec = remember(glideMs) {
        tween<Float>(durationMillis = glideMs, easing = FastOutSlowInEasing)
    }

    LaunchedEffect(current.centerXFraction, current.centerYFraction, animationsDisabled, glideMs) {
        if (animationsDisabled) {
            cursorX.snapTo(current.centerXFraction)
            cursorY.snapTo(current.centerYFraction)
        } else {
            cursorX.animateTo(current.centerXFraction, glideSpec)
        }
    }
    LaunchedEffect(current.centerYFraction, animationsDisabled, glideMs) {
        if (!animationsDisabled) {
            cursorY.animateTo(current.centerYFraction, glideSpec)
        }
    }

    val pulseAlpha = if (animationsDisabled) {
        0.92f
    } else {
        val transition = rememberInfiniteTransition(label = "AiCursorPulse")
        val value by transition.animateFloat(
            initialValue = 0.78f,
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
    val combinedAlpha = (pulseAlpha * visibilityAlpha).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .semantics { hideFromAccessibility() },
    ) {
        val maxWPx = with(density) { maxWidth.toPx() }
        val maxHPx = with(density) { maxHeight.toPx() }
        val strokePx = with(density) { HIGHLIGHT_STROKE_DP.toPx() }
        val cornerPx = with(density) { HIGHLIGHT_CORNER_DP.toPx() }
        val cursorPx = with(density) { CURSOR_SIZE_DP.toPx() }
        val edgePadPx = with(density) { 10.dp.toPx() }.roundToInt()

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (target != null && current.isVisible && current.widthFraction > 0f && current.heightFraction > 0f) {
                drawRoundRect(
                    color = AiCyan.copy(alpha = 0.34f * combinedAlpha),
                    topLeft = Offset(current.leftFraction * maxWPx, current.topFraction * maxHPx),
                    size = Size(current.widthFraction * maxWPx, current.heightFraction * maxHPx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = strokePx),
                )
            }
        }

        // Cached radial glow + arrow pointer moved strictly via graphicsLayer translation.
        Box(
            modifier = Modifier
                .size(CURSOR_SIZE_DP * 2f)
                .graphicsLayer {
                    translationX = (cursorX.value * maxWPx) - (cursorPx * 0.5f)
                    translationY = (cursorY.value * maxHPx) - (cursorPx * 0.5f)
                    alpha = combinedAlpha
                }
                .drawWithCache {
                    val glowBrush = Brush.radialGradient(
                        colors = listOf(AiCyan.copy(alpha = 0.42f), Color.Transparent),
                        center = Offset(size.width * 0.35f, size.height * 0.38f),
                        radius = size.minDimension * 0.5f,
                    )
                    onDrawBehind {
                        drawRect(brush = glowBrush)
                        val ox = cursorPx * 0.5f
                        val oy = cursorPx * 0.5f
                        pointerPath.reset()
                        pointerPath.moveTo(ox, oy)
                        pointerPath.lineTo(ox, oy + cursorPx)
                        pointerPath.lineTo(ox + cursorPx * 0.30f, oy + cursorPx * 0.72f)
                        pointerPath.lineTo(ox + cursorPx * 0.72f, oy + cursorPx * 0.72f)
                        pointerPath.close()
                        drawPath(pointerPath, color = AiCyan)
                        drawPath(
                            pointerPath,
                            color = Color.White.copy(alpha = 0.92f),
                            style = Stroke(width = strokePx * 0.55f),
                        )
                    }
                },
        )

        if (target != null && !current.previewText.isNullOrBlank()) {
            val preview = current.previewText.orEmpty().take(80)
            val estPillWidthPx = with(density) { 230.dp.toPx() }.coerceAtMost(maxWPx * 0.78f)
            val anchorX = (current.centerXFraction * maxWPx) + (cursorPx * 0.95f)
            val preferredX = if (anchorX + estPillWidthPx > maxWPx - edgePadPx) {
                (current.centerXFraction * maxWPx) - estPillWidthPx - (cursorPx * 0.5f)
            } else {
                anchorX
            }
            val maxPreviewX = (maxWPx - estPillWidthPx - edgePadPx).toInt().coerceAtLeast(edgePadPx)
            val previewX = preferredX.roundToInt().coerceIn(edgePadPx, maxPreviewX)
            val preferAbove = current.topFraction > 0.74f
            val rawY = if (preferAbove) {
                (current.topFraction * maxHPx) - with(density) { 46.dp.toPx() }
            } else {
                (current.centerYFraction * maxHPx) - with(density) { 16.dp.toPx() }
            }
            val maxPreviewY = (maxHPx - with(density) { 72.dp.toPx() }).toInt().coerceAtLeast(edgePadPx)
            val previewY = rawY.roundToInt().coerceIn(edgePadPx, maxPreviewY)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .graphicsLayer { alpha = visibilityAlpha }
                    .offset { IntOffset(previewX, previewY) }
                    .widthIn(max = (maxWidth * 0.78f).coerceAtMost(260.dp))
                    .background(PreviewBg, RoundedCornerShape(10.dp))
                    .border(1.dp, AiNeonCyan.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(AiNeonCyan, CircleShape),
                )
                Text(
                    text = preview,
                    color = Color(0xFFE8FCFF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        shadow = Shadow(
                            color = AiNeonCyan.copy(alpha = 0.65f),
                            blurRadius = 8f,
                        ),
                    ),
                )
            }
        } else if (target != null && current.label.isNotBlank()) {
            val labelX = (current.leftFraction * maxWPx).roundToInt().coerceIn(edgePadPx, (maxWPx - 220f).toInt().coerceAtLeast(edgePadPx))
            val labelY = ((current.topFraction * maxHPx) - with(density) { 26.dp.toPx() }).roundToInt().coerceAtLeast(8)
            Text(
                text = current.label.take(39),
                color = Color(0xFF061522),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .graphicsLayer { alpha = visibilityAlpha }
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
