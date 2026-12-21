// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.ai.AiSessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val PAGE_ZOOM_MIN = 50
internal const val PAGE_ZOOM_MAX = 250
internal const val PAGE_ZOOM_DEFAULT = 100
internal const val PAGE_ZOOM_STEP = 10

/** Pure guard: returns true when AI automation is actively running and not paused. */
internal fun isAiCurrentlyWorking(
    sessionState: AiSessionState,
    isPaused: Boolean,
): Boolean = sessionState is AiSessionState.Working && !isPaused

/** Pure helper: clamps per-tab text zoom into the supported WebView range. */
internal fun clampTextZoom(zoom: Int): Int = zoom.coerceIn(PAGE_ZOOM_MIN, PAGE_ZOOM_MAX)

/** Pure helper: snaps a raw slider value to the nearest 10% step inside 50..250. */
internal fun snapTextZoom(rawValue: Float): Int =
    clampTextZoom((rawValue / PAGE_ZOOM_STEP).roundToInt() * PAGE_ZOOM_STEP)

/**
 * Hides a modal sheet using a caller-owned (screen-level) [scope] so dismissal survives
 * composition removal. Runs [after] only after `hide()` finishes and `!sheetState.isVisible`.
 * Rethrows [CancellationException] cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal fun dismissSheetThen(
    scope: CoroutineScope,
    sheetState: SheetState,
    onClosed: () -> Unit,
    after: () -> Unit = {},
) {
    scope.launch {
        try {
            if (sheetState.isVisible) {
                sheetState.hide()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Non-cancel failure while hiding: proceed to clear sheet flag safely.
        }
        val isHidden = !sheetState.isVisible
        onClosed()
        if (isHidden) {
            after()
        }
    }
}

/**
 * Returns a single-shot sheet dismisser backed by a caller-owned (screen-level) [scope].
 * Ignores rapid duplicate clicks once dismissal has started so row actions never fire twice.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberSheetDismisser(
    scope: CoroutineScope,
    sheetState: SheetState,
    onClosed: () -> Unit,
): (() -> Unit) -> Unit {
    val isDismissing = remember(sheetState) { mutableStateOf(false) }
    return { after ->
        if (!isDismissing.value) {
            isDismissing.value = true
            dismissSheetThen(
                scope = scope,
                sheetState = sheetState,
                onClosed = onClosed,
                after = after,
            )
        }
    }
}

@Composable
internal fun PageActionsBottomToolbar(
    canGoBack: Boolean,
    isFavorite: Boolean,
    canFavorite: Boolean,
    isAiEnabled: Boolean,
    canOpenAi: Boolean,
    isLoading: Boolean,
    isHttpPage: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onExitApp: () -> Unit,
    onOpenAi: () -> Unit,
    onRefreshOrStop: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToolbarIconSlot(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                enabled = canGoBack,
                onClick = onBack,
                modifier = Modifier.weight(1f).testTag("page_actions_back"),
            )
            ToolbarIconSlot(
                icon = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription =
                    stringResource(
                        if (isFavorite) R.string.menu_remove_from_favorites else R.string.menu_add_to_favorites,
                    ),
                enabled = canFavorite,
                tint =
                    if (isFavorite && canFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                onClick = onToggleFavorite,
                modifier = Modifier.weight(1f).testTag("page_actions_bookmark"),
            )
            ToolbarIconSlot(
                icon = Icons.Default.PowerSettingsNew,
                contentDescription = stringResource(R.string.exit_confirm_exit),
                enabled = true,
                onClick = onExitApp,
                modifier = Modifier.weight(1f).testTag("page_actions_exit"),
            )
            ToolbarIconSlot(
                icon = Icons.Default.AutoAwesome,
                contentDescription = stringResource(R.string.page_actions_ai_assistant),
                enabled = isAiEnabled && canOpenAi,
                tint =
                    if (isAiEnabled && canOpenAi) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                onClick = onOpenAi,
                modifier = Modifier.weight(1f).testTag("page_actions_ai"),
            )
            ToolbarIconSlot(
                icon = if (isLoading) Icons.Default.Close else Icons.Default.Refresh,
                contentDescription = stringResource(if (isLoading) R.string.stop_loading else R.string.reload_tab),
                enabled = isHttpPage,
                onClick = onRefreshOrStop,
                modifier = Modifier.weight(1f).testTag("page_actions_refresh"),
            )
        }
    }
}

@Composable
private fun ToolbarIconSlot(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = modifier.heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
