package com.navai.browser.ui.effects

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiSessionState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Calm slow-motion aurora glow parameters (pure 60/120fps Canvas, zero choppy WebP decoding).
private const val GLOW_MAX_ALPHA = 0.56f
private const val FADE_IN_DURATION_MS = 750
private const val FADE_OUT_DURATION_MS = 1_100
private const val WAVE_CYCLE_MS = 14_000
private const val BREATH_CYCLE_MS = 5_400

private val AuraCyan = Color(0xFF00D4FF)
private val AuraIndigo = Color(0xFF5B7CFF)
private val AuraMint = Color(0xFF2EF2C9)

/**
 * Silky-smooth 60/120fps slow-motion aurora glow along the bottom navigation bar while AI is active.
 *
 * Replaces the old ~5fps stretched WebP animation (which looked like buffering) with three
 * overlapping sinusoidal plasma waves and a gentle luminous bottom rim:
 * - Completely non-interactive (never eats taps or gestures).
 * - Fades softly in/out and respects system `ANIMATOR_DURATION_SCALE == 0`.
 * - Draws nothing when AI is idle, connecting, stale, or disconnected.
 */
@Composable
fun AiConnectedGlow(
    modifier: Modifier = Modifier,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val isRunActive by AiActionBannerController.isRunActive.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val animationsDisabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val isWorking = isRunActive || sessionState is AiSessionState.Working

    val visibilityAlpha by animateFloatAsState(
        targetValue = if (isWorking) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isWorking) FADE_IN_DURATION_MS else FADE_OUT_DURATION_MS,
        ),
        label = "AiGlowVisibility",
    )

    if (!isWorking && visibilityAlpha <= 0.001f) {
        return
    }

    val phaseState = if (animationsDisabled) {
        null
    } else {
        rememberInfiniteTransition(label = "AiAuroraGlow").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = WAVE_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "AiAuroraPhase",
        )
    }

    val breathState = if (animationsDisabled) {
        null
    } else {
        rememberInfiniteTransition(label = "AiAuroraBreath").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = BREATH_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "AiAuroraBreathPhase",
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .graphicsLayer {
                    val breath = if (breathState == null) 0.85f else (0.72f + 0.28f * ((sin(breathState.value.toDouble()) + 1.0) * 0.5).toFloat())
                    alpha = (visibilityAlpha * GLOW_MAX_ALPHA * breath).coerceIn(0f, GLOW_MAX_ALPHA)
                },
        ) {
            val w = size.width
            val h = size.height
            val phase = phaseState?.value?.toDouble() ?: 0.0

            // Layer 1: Wide soft ambient bottom feather.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        AuraIndigo.copy(alpha = 0.10f),
                        AuraCyan.copy(alpha = 0.22f),
                    ),
                ),
            )

            // Layer 2: Three silky slow-motion aurora lobes gliding on smooth sine curves.
            val cyanX = w * (0.50f + 0.34f * sin(phase).toFloat())
            val indigoX = w * (0.50f + 0.38f * cos(phase * 0.7 + 1.1).toFloat())
            val mintX = w * (0.50f + 0.30f * sin(phase * 1.3 + 2.4).toFloat())

            val lobes = listOf(
                Triple(cyanX, AuraCyan, w * 0.42f),
                Triple(indigoX, AuraIndigo, w * 0.46f),
                Triple(mintX, AuraMint, w * 0.34f),
            )
            for ((cx, color, radius) in lobes) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            color.copy(alpha = 0.55f),
                            color.copy(alpha = 0.18f),
                            Color.Transparent,
                        ),
                        center = Offset(cx, h * 0.96f),
                        radius = radius.coerceAtLeast(1f),
                    ),
                    radius = radius.coerceAtLeast(1f),
                    center = Offset(cx, h * 0.96f),
                )
            }

            // Layer 3: Ultra-fine luminous bottom rim sliding gently across the edge.
            val rimPx = 3.dp.toPx()
            val edgeShift = (0.5f + 0.35f * sin(phase).toFloat())
            val leftStop = (edgeShift - 0.30f).coerceIn(0f, 1f)
            val rightStop = (edgeShift + 0.30f).coerceIn(0f, 1f)
            drawRect(
                brush = Brush.horizontalGradient(
                    0.0f to AuraIndigo.copy(alpha = 0.15f),
                    leftStop to AuraCyan.copy(alpha = 0.85f),
                    edgeShift to AuraMint.copy(alpha = 0.95f),
                    rightStop to AuraIndigo.copy(alpha = 0.70f),
                    1.0f to AuraCyan.copy(alpha = 0.15f),
                ),
                topLeft = Offset(0f, h - rimPx),
                size = androidx.compose.ui.geometry.Size(w, rimPx),
            )
        }
    }
}
