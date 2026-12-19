package com.jestk.browser.ui.components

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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Small draggable floating pause/resume button (~44 dp, semi-transparent, non-blocking to page touches).
 * Clamped within screen bounds so it cannot be dragged off-screen.
 */
@Composable
fun AiPauseOverlay(
    modifier: Modifier = Modifier,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    if (sessionState !is AiSessionState.Working && !pauseState.isPaused) return

    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val maxLeftPx = with(density) { (maxWidth - 76.dp).toPx().coerceAtLeast(0f) }
        val maxUpPx = with(density) { (maxHeight - 160.dp).toPx().coerceAtLeast(0f) }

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
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                    shadowElevation = 3.dp,
                ) {
                    Text(
                        text = stringResource(R.string.ai_paused_pill_format, formatted),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Surface(
                onClick = { AiRunPauseController.toggle(pauseState.pendingFrameId) },
                shape = CircleShape,
                color = if (pauseState.isPaused) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.82f)
                },
                shadowElevation = 4.dp,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (pauseState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = stringResource(
                            if (pauseState.isPaused) R.string.ai_resume_action else R.string.ai_pause_action,
                        ),
                        tint = if (pauseState.isPaused) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
