package com.navai.browser.ui.effects

import android.app.ActivityManager
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiSessionState
import kotlin.math.PI
import kotlin.math.sin

// 60% slower than the 2800 ms reference clip (2800 * 1.6 = 4480 ms).
private const val CYCLE_DURATION_MS = 4480
private const val FADE_IN_DURATION_MS = 350
private const val FADE_OUT_DURATION_MS = 600

private const val CYAN_RGB = 0x00D4FF
private const val BORDER_ALPHA_MAX = 0.30f
private const val STATIC_GLOW_ALPHA = 0.14f
private const val WORKING_GLOW_ALPHA_MIN = 0.18f
private const val WORKING_GLOW_ALPHA_MAX = 0.34f
private const val SECONDARY_BAND_ALPHA_SCALE = 0.45f

private val NORMAL_BLUR_RADIUS = 14.dp
private val LOW_RAM_BLUR_RADIUS = 8.dp
// Half width compared to the 1.dp reference border.
private val BORDER_STROKE_WIDTH = 0.5.dp
private val BORDER_CORNER_RADIUS = 24.dp
private val PRIMARY_BAND_HEIGHT = 28.dp
private val SECONDARY_BAND_HEIGHT = 56.dp
private val STATIC_LINE_HEIGHT = 2.dp

/**
 * Non-interactive bottom-edge cyan light indicator shown ONLY while the AI is connected and working.
 *
 * - Draws nothing when idle or disconnected after a ~600 ms fade-out.
 * - Anchors along the bottom edge above the navigation-bar inset.
 * - Uses a single infinite float cycle (4480 ms, 60% slower than reference) and zero draw allocations.
 * - Drops the secondary wash band and lowers blur radius to 8 dp on low-RAM devices.
 * - Falls back to a static faint cyan bottom line when system animator scale is 0.
 */
@Composable
fun AiConnectedGlow(
    modifier: Modifier = Modifier,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val isLowRam = remember(context) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        manager?.isLowRamDevice == true
    }
    val animationsDisabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val isWorking = sessionState is AiSessionState.Working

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

    val cycleProgress = if (animationsDisabled) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "AiConnectedGlowCycle")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = CYCLE_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "AiGlowPhase",
        )
        animated
    }

    // Smooth rise-and-fade wave computed outside the draw lambda.
    val wave = ((sin((cycleProgress * 2.0 * PI) - (PI / 2.0)) + 1.0) * 0.5).toFloat()
    val baseGlowAlpha = if (animationsDisabled) {
        STATIC_GLOW_ALPHA
    } else {
        WORKING_GLOW_ALPHA_MIN + (WORKING_GLOW_ALPHA_MAX - WORKING_GLOW_ALPHA_MIN) * wave
    }
    val effectiveGlowAlpha = (baseGlowAlpha * visibilityAlpha).coerceIn(0f, WORKING_GLOW_ALPHA_MAX)
    val effectiveBorderAlpha = (BORDER_ALPHA_MAX * visibilityAlpha).coerceIn(0f, BORDER_ALPHA_MAX)
    val riseFraction = if (animationsDisabled) 0.35f else 0.45f + 0.55f * wave

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .drawWithCache {
                val width = size.width
                val height = size.height
                val blurPx = (if (isLowRam) LOW_RAM_BLUR_RADIUS else NORMAL_BLUR_RADIUS).toPx()
                val strokePx = BORDER_STROKE_WIDTH.toPx()
                val cornerPx = BORDER_CORNER_RADIUS.toPx()
                val primaryBandPx = PRIMARY_BAND_HEIGHT.toPx()
                val secondaryBandPx = SECONDARY_BAND_HEIGHT.toPx()
                val staticLinePx = STATIC_LINE_HEIGHT.toPx()

                val fullCyan = (0xFF shl 24) or CYAN_RGB
                val softCyan = (0x59 shl 24) or CYAN_RGB
                val transparentCyan = CYAN_RGB

                val borderRect = RectF(
                    strokePx * 0.5f,
                    strokePx * 0.5f,
                    width - strokePx * 0.5f,
                    height - strokePx * 0.5f,
                )

                // Vertical shaders anchored to the BOTTOM edge and fading upward.
                val borderShader = LinearGradient(
                    0f,
                    height,
                    0f,
                    height * 0.55f,
                    intArrayOf(fullCyan, softCyan, transparentCyan),
                    floatArrayOf(0f, 0.38f, 1f),
                    Shader.TileMode.CLAMP,
                )

                val primaryShader = LinearGradient(
                    0f,
                    0f,
                    width,
                    0f,
                    intArrayOf(transparentCyan, fullCyan, fullCyan, transparentCyan),
                    floatArrayOf(0f, 0.2f, 0.8f, 1f),
                    Shader.TileMode.CLAMP,
                )

                val primaryVerticalFade = LinearGradient(
                    0f,
                    height,
                    0f,
                    height - primaryBandPx,
                    intArrayOf(fullCyan, transparentCyan),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )

                val secondaryShader = LinearGradient(
                    0f,
                    height,
                    0f,
                    height - secondaryBandPx,
                    intArrayOf(softCyan, transparentCyan),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )

                val additiveMode = PorterDuffXfermode(PorterDuff.Mode.ADD)
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx
                    shader = borderShader
                    xfermode = additiveMode
                }

                val primaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = primaryShader
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                    xfermode = additiveMode
                }

                val coreLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = primaryVerticalFade
                    xfermode = additiveMode
                }

                val secondaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = secondaryShader
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                    xfermode = additiveMode
                }

                onDrawBehind {
                    val canvas = drawContext.canvas.nativeCanvas
                    val primaryAlphaInt = (effectiveGlowAlpha * 255f).toInt().coerceIn(0, 255)
                    val borderAlphaInt = (effectiveBorderAlpha * 255f).toInt().coerceIn(0, 255)

                    if (animationsDisabled) {
                        coreLinePaint.alpha = primaryAlphaInt
                        canvas.drawRect(0f, height - staticLinePx, width, height, coreLinePaint)
                        borderPaint.alpha = borderAlphaInt
                        canvas.drawRoundRect(borderRect, cornerPx, cornerPx, borderPaint)
                        return@onDrawBehind
                    }

                    // Secondary soft wash band rising from the bottom edge (skipped on low-RAM devices).
                    if (!isLowRam) {
                        secondaryPaint.alpha = (primaryAlphaInt * SECONDARY_BAND_ALPHA_SCALE).toInt()
                        canvas.drawRect(0f, height - secondaryBandPx * riseFraction, width, height, secondaryPaint)
                    }

                    // Primary soft cyan edge bleed rising and fading along the bottom glass edge.
                    primaryPaint.alpha = primaryAlphaInt
                    canvas.drawRect(
                        width * 0.04f,
                        height - primaryBandPx * riseFraction,
                        width * 0.96f,
                        height + blurPx * 0.5f,
                        primaryPaint,
                    )

                    // Thin glowing core ridge anchored to the bottom edge.
                    coreLinePaint.alpha = primaryAlphaInt
                    canvas.drawRect(
                        0f,
                        height - (staticLinePx + primaryBandPx * 0.35f * riseFraction),
                        width,
                        height,
                        coreLinePaint,
                    )

                    // Half-width cyan border fading cleanly toward the lower corners and upward.
                    borderPaint.alpha = borderAlphaInt
                    canvas.drawRoundRect(borderRect, cornerPx, cornerPx, borderPaint)
                }
            },
    )
}
