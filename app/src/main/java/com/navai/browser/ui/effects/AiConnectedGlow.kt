package com.navai.browser.ui.effects

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.Settings
import android.widget.ImageView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiSessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Exact aspect ratio of the cropped electric plasma WebP (216 x 65 px, 129 frames, slow motion = 24206 ms).
private const val GLOW_ASPECT_RATIO = 216f / 65f

// 50% more fade requested by user from 0.80f => 40% max opacity, breathing calmly every 4.5 seconds.
private const val WORKING_GLOW_ALPHA = 0.40f
private const val BREATH_DURATION_MS = 4_500
private const val BREATH_MIN_FACTOR = 0.45f
private const val FADE_IN_DURATION_MS = 650
private const val FADE_OUT_DURATION_MS = 950
private const val FALLBACK_CYAN = 0xFF00D4FF

/**
 * Non-interactive bottom-edge animated electric glow shown continuously while AI is working on a task.
 *
 * - Uses the exact cropped transparent WebP (`R.raw.navai_working_glow`) with 2.5x slow-motion
 *   timing baked into the 129 WebP frame delays (24206 ms vs 9667 ms, zero re-encoding).
 * - Adds a calm 4.5-second breathing glow envelope up to 40% opacity (50% more fade from 80%).
 * - Stays continuously visible between consecutive steps via [AiActionBannerController.isRunActive].
 * - Draws nothing when idle, connecting, stale, or disconnected.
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

    val breathFactorState = if (animationsDisabled) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "AiGlowBreath")
        transition.animateFloat(
            initialValue = BREATH_MIN_FACTOR,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = BREATH_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "AiGlowBreathFactor",
        )
    }

    val alphaProvider: () -> Float = {
        val breath = breathFactorState?.value ?: 1f
        (visibilityAlpha * WORKING_GLOW_ALPHA * breath).coerceIn(0f, WORKING_GLOW_ALPHA)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            AnimatedWebpGlow(
                context = context,
                shouldAnimate = isWorking && !animationsDisabled,
                alphaProvider = alphaProvider,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(GLOW_ASPECT_RATIO),
            )
        } else {
            LegacyCyanBottomLine(
                alphaProvider = alphaProvider,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
            )
        }
    }
}

@Composable
private fun AnimatedWebpGlow(
    context: Context,
    shouldAnimate: Boolean,
    alphaProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return

    val glowDrawable by produceState<Drawable?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val source = ImageDecoder.createSource(context.resources, R.raw.navai_working_glow)
                ImageDecoder.decodeDrawable(source).also { decoded ->
                    if (decoded is AnimatedImageDrawable) {
                        decoded.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    }
                }
            }.getOrNull()
        }
    }

    val drawable = glowDrawable ?: return

    DisposableEffect(drawable, shouldAnimate) {
        if (drawable is AnimatedImageDrawable) {
            if (shouldAnimate) drawable.start() else drawable.stop()
        }
        onDispose {
            if (drawable is AnimatedImageDrawable) drawable.stop()
        }
    }

    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
                isClickable = false
                isFocusable = false
                setImageDrawable(drawable)
            }
        },
        update = { imageView ->
            if (imageView.drawable !== drawable) {
                imageView.setImageDrawable(drawable)
            }
            if (drawable is AnimatedImageDrawable) {
                if (shouldAnimate && !drawable.isRunning) drawable.start()
                else if (!shouldAnimate && drawable.isRunning) drawable.stop()
            }
        },
        modifier = modifier.graphicsLayer { this.alpha = alphaProvider() },
    )
}

@Composable
private fun LegacyCyanBottomLine(
    alphaProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val cyan = Color(FALLBACK_CYAN)
    Box(
        modifier = modifier
            .graphicsLayer { this.alpha = alphaProvider() }
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, cyan.copy(alpha = 0.55f), cyan),
                ),
            ),
    )
}

