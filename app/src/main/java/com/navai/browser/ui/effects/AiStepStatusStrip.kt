package com.navai.browser.ui.effects

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiResumeChangeChecker
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.ai.AiStepStatusController
import kotlinx.coroutines.delay

private val StripCyan = Color(0xFF00D4FF)
private val StripBaseBg = Color(0xFF071926)
private const val BASE_ALPHA = 0.20f
private const val FLASH_ALPHA = 0.58f

/**
 * Thin ~20 dp top status strip narrating the active AI step in plain words (V6 §2.2, F2).
 *
 * - 80% faded (alpha ≈ 0.20) with a 1 dp full-opacity hairline so it stays locatable.
 * - Briefly brightens on each step change; respects ANIMATOR_DURATION_SCALE == 0.
 * - Zero pointer modifiers so page touches pass straight through (when unlocked).
 * - Hidden from accessibility focus traversal via hideFromAccessibility().
 */
@Composable
fun AiStepStatusStrip(
    modifier: Modifier = Modifier,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val stepLabel by AiStepStatusController.stepLabel.collectAsStateWithLifecycle()
    val stepVersion by AiStepStatusController.stepVersion.collectAsStateWithLifecycle()
    val resumeSummary by AiResumeChangeChecker.lastSummary.collectAsStateWithLifecycle()

    val displayText = when {
        !resumeSummary.isNullOrBlank() && sessionState is AiSessionState.Working -> resumeSummary.orEmpty()
        sessionState is AiSessionState.Working && stepLabel.isNotBlank() -> stepLabel
        else -> return
    }

    val context = LocalContext.current
    val reducedMotion = remember(context) { isStripAnimatorScaleZero(context) }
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
        targetValue = if (highlightOn) FLASH_ALPHA else BASE_ALPHA,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
        label = "AiStripAlpha",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .semantics { hideFromAccessibility() },
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .background(StripBaseBg.copy(alpha = bgAlpha))
                .padding(horizontal = 10.dp),
        ) {
            Text(
                text = displayText,
                color = Color.White.copy(alpha = if (highlightOn) 1f else 0.72f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(StripCyan),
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
