package com.jestk.browser.ui.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import java.util.Locale
import kotlin.math.roundToInt

private val NeonCyan = Color(0xFF00F0FF)
private val NeonEmerald = Color(0xFF00FF9D)
private val NeonButtonBg = Color(0xFF041C29)
private const val PAUSE_BASE_ALPHA = 0.60f // 40% fade requested by user
private const val PAUSE_GLOW_CYCLE_MS = 2600

/**
 * Draggable floating Play/Pause button (~48 dp with soft neon halo, 40% faded = 0.60 alpha).
 * Stays permanently visible throughout active multi-step AI runs (never blinks out between steps)
 * and is clamped within screen bounds for both PC and mobile screens.
 */
@Composable
fun AiPauseOverlay(
    isVisible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (!isVisible) return
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val isRunActive by AiActionBannerController.isRunActive.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    if (!isRunActive && sessionState !is AiSessionState.Working && !pauseState.isPaused) return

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

    val glowPulse = if (animationsDisabled) {
        0.78f
    } else {
        val transition = rememberInfiniteTransition(label = "AiPauseNeonGlow")
        val value by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(PAUSE_GLOW_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "AiPauseGlowAlpha",
        )
        value
    }

    val accent = if (pauseState.isPaused) NeonEmerald else NeonCyan
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val maxLeftPx = with(density) { (maxWidth - 80.dp).toPx().coerceAtLeast(0f) }
        val maxUpPx = with(density) { (maxHeight - 168.dp).toPx().coerceAtLeast(0f) }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 92.dp)
                .offset {
                    IntOffset(
                        x = offsetX.coerceIn(-maxLeftPx, 0f).roundToInt(),
                        y = offsetY.coerceIn(-maxUpPx, 0f).roundToInt(),
                    )
                }
                .pointerInput(maxLeftPx, maxUpPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(-maxLeftPx, 0f)
                        offsetY = (offsetY + dragAmount.y).coerceIn(-maxUpPx, 0f)
                    }
                },
        ) {
            if (pauseState.isPaused) {
                val mins = pauseState.elapsedSeconds / 60L
                val secs = pauseState.elapsedSeconds % 60L
                val formatted = String.format(Locale.US, "%02d:%02d", mins, secs)
                Surface(
                    shape = CircleShape,
                    color = NeonButtonBg.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        text = stringResource(R.string.ai_paused_pill_format, formatted),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .graphicsLayer { alpha = PAUSE_BASE_ALPHA }
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.52f * glowPulse),
                                    Color.Transparent,
                                ),
                                radius = size.minDimension * 0.52f,
                            ),
                        )
                    },
            ) {
                Surface(
                    onClick = { AiRunPauseController.toggle(pauseState.pendingFrameId) },
                    shape = CircleShape,
                    color = NeonButtonBg.copy(alpha = 0.88f),
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.75f + 0.25f * glowPulse)),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (pauseState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = stringResource(
                                if (pauseState.isPaused) R.string.ai_resume_action else R.string.ai_pause_action,
                            ),
                            tint = accent,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }
            }
        }
    }
}
