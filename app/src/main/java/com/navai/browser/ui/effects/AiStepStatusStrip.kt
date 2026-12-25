package com.navai.browser.ui.effects

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiResumeChangeChecker
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.ai.AiStepStatusController
import kotlinx.coroutines.delay

private val StripCyan = Color(0xFF00D4FF)
private val BannerNeon = Color(0xFF00F0FF)
private val StripBaseBg = Color(0xFF071926)
private val BannerBgStart = Color(0xDC041522)
private val BannerBgMid = Color(0xE608293D)
private const val BANNER_SLIDE_MS = 420

/**
 * Combines two lightweight passive AI overlays (zero pointer blockers, hidden from accessibility):
 * 1) Thin ~20 dp top status strip narrating the active AI step during active runs.
 * 2) Thin glowing sliding action banner below the top bar & slightly above vertical center
 *    ("Scrolling down", "Zooming in", "Switching tab", etc.) that slides in from right/left,
 *    holds for 5 seconds, and slides back out cleanly on both PC and mobile screens.
 */
@Composable
fun AiStepStatusStrip(
    topChromeOffset: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val isRunActive by AiActionBannerController.isRunActive.collectAsStateWithLifecycle()
    val stepLabel by AiStepStatusController.stepLabel.collectAsStateWithLifecycle()
    val stepVersion by AiStepStatusController.stepVersion.collectAsStateWithLifecycle()
    val resumeSummary by AiResumeChangeChecker.lastSummary.collectAsStateWithLifecycle()
    val currentBanner by AiActionBannerController.currentBanner.collectAsStateWithLifecycle()

    val isActive = isRunActive || sessionState is AiSessionState.Working
    val displayText = when {
        !resumeSummary.isNullOrBlank() && isActive -> resumeSummary.orEmpty()
        isActive && stepLabel.isNotBlank() -> stepLabel
        else -> ""
    }

    val context = LocalContext.current
    val reducedMotion = remember(context) { isStripAnimatorScaleZero(context) }

    var lastBanner by remember { mutableStateOf<AiActionBannerController.BannerEvent?>(null) }
    var visibleBannerId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(currentBanner, reducedMotion) {
        val next = currentBanner
        if (next != null) {
            if (lastBanner != null && lastBanner?.id != next.id) {
                visibleBannerId = null
                if (!reducedMotion) delay(16L)
            }
            lastBanner = next
            if (!reducedMotion) delay(16L)
            visibleBannerId = next.id
        } else if (lastBanner != null) {
            visibleBannerId = null
            delay(if (reducedMotion) 0L else BANNER_SLIDE_MS.toLong() + 60L)
            lastBanner = null
        }
    }

    if (displayText.isEmpty() && currentBanner == null && lastBanner == null) {
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .semantics { hideFromAccessibility() },
    ) {
        val stripTopOffset = topChromeOffset + 6.dp
        if (displayText.isNotEmpty()) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = stripTopOffset, start = 12.dp, end = 12.dp),
            ) {
                TopSlimStrip(
                    displayText = displayText,
                    stepVersion = stepVersion,
                    resumeSummary = resumeSummary,
                    reducedMotion = reducedMotion,
                )
            }
        }

        val banner = lastBanner
        if (banner != null) {
            val minBelowStrip = stripTopOffset + if (displayText.isNotEmpty()) 36.dp else 6.dp
            val topOffset = maxOf(minBelowStrip, (maxHeight * 0.22f).coerceIn(58.dp, 180.dp))
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topOffset, start = 16.dp, end = 16.dp),
            ) {
                AnimatedVisibility(
                    visible = visibleBannerId == banner.id,
                    enter = if (reducedMotion) {
                        fadeIn(tween(0))
                    } else {
                        slideInHorizontally(
                            animationSpec = tween(BANNER_SLIDE_MS, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> if (banner.fromRight) fullWidth else -fullWidth },
                        ) + fadeIn(tween(BANNER_SLIDE_MS))
                    },
                    exit = if (reducedMotion) {
                        fadeOut(tween(0))
                    } else {
                        slideOutHorizontally(
                            animationSpec = tween(BANNER_SLIDE_MS, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> if (banner.fromRight) -fullWidth else fullWidth },
                        ) + fadeOut(tween(BANNER_SLIDE_MS))
                    },
                ) {
                    GlowingActionBannerCapsule(text = banner.text)
                }
            }
        }
    }
}

@Composable
private fun TopSlimStrip(
    displayText: String,
    stepVersion: Long,
    resumeSummary: String?,
    reducedMotion: Boolean,
) {
    var highlightOn by remember { mutableStateOf(false) }

    LaunchedEffect(stepVersion, resumeSummary) {
        if (!reducedMotion) {
            highlightOn = true
            delay(550L)
            highlightOn = false
        }
        if (!resumeSummary.isNullOrBlank()) {
            delay(3_200L)
            AiResumeChangeChecker.clearSummary()
        }
    }

    val bgAlpha by animateFloatAsState(
        targetValue = if (highlightOn) 0.94f else 0.84f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
        label = "AiStripAlpha",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (highlightOn) 1f else 0.72f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 260),
        label = "AiStripGlow",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = StripBaseBg.copy(alpha = bgAlpha),
                shape = RoundedCornerShape(12.dp),
            )
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        StripCyan.copy(alpha = glowAlpha * 0.6f),
                        BannerNeon.copy(alpha = glowAlpha),
                        StripCyan.copy(alpha = glowAlpha * 0.6f),
                    ),
                ),
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(BannerNeon.copy(alpha = glowAlpha), CircleShape),
        )
        Text(
            text = displayText,
            color = Color(0xFFEAFBFE),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                shadow = Shadow(
                    color = BannerNeon.copy(alpha = glowAlpha * 0.8f),
                    blurRadius = 10f,
                ),
            ),
        )
    }
}

@Composable
private fun GlowingActionBannerCapsule(
    text: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .widthIn(max = 280.dp)
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(BannerBgStart, BannerBgMid, BannerBgStart),
                ),
                shape = RoundedCornerShape(50),
            )
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        BannerNeon.copy(alpha = 0.45f),
                        BannerNeon.copy(alpha = 0.95f),
                        BannerNeon.copy(alpha = 0.45f),
                    ),
                ),
                shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(BannerNeon, CircleShape),
        )
        Text(
            text = text,
            color = Color(0xFFEAFBFE),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                shadow = Shadow(
                    color = BannerNeon.copy(alpha = 0.85f),
                    blurRadius = 12f,
                ),
            ),
        )
    }
}

private fun isStripAnimatorScaleZero(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}.getOrDefault(false)
