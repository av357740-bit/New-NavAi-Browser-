package com.jestk.browser.ui.views

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.ui.components.FloatingMenuElevation

/**
 * Floating three-action capsule matching [com.jestk.browser.ui.components.NoticePill]:
 * Bookmark (star), Refresh, and Fullscreen. Deliberately non-interactive to touch events so
 * it never blocks taps or competes with the underlying WebView drag.
 */
@Composable
internal fun PullActionPill(
    state: PullPillState,
    selectedIndex: Int,
    canBookmark: Boolean,
    isBookmarked: Boolean,
    isPageFullscreen: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val visible = state != PullPillState.IDLE
    val enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(durationMillis = 120))
    val exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(durationMillis = 140))

    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = exit,
        modifier = modifier,
    ) {
        val pillAlpha = if (state == PullPillState.ARMED && !reducedMotion) 0.72f else 1f
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = FloatingMenuElevation,
            modifier = Modifier.alpha(pillAlpha),
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PullPillIconSlot(
                    icon = if (isBookmarked) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    label = stringResource(R.string.pull_pill_a11y_bookmark),
                    isSelected = state == PullPillState.SELECTING && selectedIndex == PullPillAction.BOOKMARK.index,
                    enabled = canBookmark,
                )
                PullPillIconSlot(
                    icon = Icons.Default.Refresh,
                    label = stringResource(R.string.pull_pill_a11y_refresh),
                    isSelected = state == PullPillState.SELECTING && selectedIndex == PullPillAction.REFRESH.index,
                    enabled = true,
                )
                PullPillIconSlot(
                    icon = if (isPageFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    label = stringResource(R.string.pull_pill_a11y_fullscreen),
                    isSelected = state == PullPillState.SELECTING && selectedIndex == PullPillAction.FULLSCREEN.index,
                    enabled = true,
                )
            }
        }
    }
}

@Composable
private fun PullPillIconSlot(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    enabled: Boolean,
) {
    val activeBg = if (isSelected && enabled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(activeBg)
            .semantics {
                contentDescription = label
                selected = isSelected && enabled
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}
