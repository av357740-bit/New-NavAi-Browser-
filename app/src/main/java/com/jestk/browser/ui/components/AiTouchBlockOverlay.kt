package com.jestk.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import kotlinx.coroutines.delay

/**
 * Blocks taps, long-presses, text selection, and scrolling on the WebView ONLY while an AI run
 * is actively working and not paused (V6 F10). Immediately unblocks on pause, error, finish, or
 * disconnect. Mounted below [AiPauseOverlay] so the Pause button always remains tappable.
 */
@Composable
fun AiTouchBlockOverlay(
    modifier: Modifier = Modifier,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val isRunActive by com.jestk.browser.ai.AiActionBannerController.isRunActive.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    val shouldLock = (sessionState is AiSessionState.Working || isRunActive) && !pauseState.isPaused

    var hasShownHint by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(false) }

    LaunchedEffect(shouldLock) {
        if (shouldLock && !hasShownHint) {
            hasShownHint = true
            showHint = true
            delay(3_500L)
            showHint = false
        } else if (!shouldLock) {
            showHint = false
        }
    }

    if (!shouldLock) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        AnimatedVisibility(
            visible = showHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 152.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.90f),
                shadowElevation = 4.dp,
            ) {
                Text(
                    text = stringResource(R.string.ai_touch_lock_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}
