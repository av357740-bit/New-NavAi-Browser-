// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.engine.SiteZoomStore
import com.jestk.browser.engine.SiteZoomSync
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.broadcastSiteZoom
import com.jestk.browser.ui.app.isDockShown
import com.jestk.browser.ui.components.LocalDockBottomChrome
import com.jestk.browser.ui.theme.LocalProstoTypography
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.CloseZoomBanner
import com.jestk.browser.ui.viewmodel.webPageUrl
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Pure helper returning the next fixed step in [SiteZoomPolicy.STEPS], clamped to bounds. */
internal fun stepSiteZoom(currentPercent: Int, deltaSteps: Int): Int {
    val steps = SiteZoomPolicy.STEPS
    val snapped = SiteZoomPolicy.snapToStep(currentPercent)
    val idx = (steps.indexOf(snapped).coerceAtLeast(0) + deltaSteps).coerceIn(0, steps.lastIndex)
    return steps[idx]
}

/**
 * Live floating Page Zoom banner hosted inside the page viewport layer so it never leaks into
 * tab-switch cards or thumbnails (tracked via [com.jestk.browser.ui.views.PageLayer.ZoomBanner]).
 * Has NO auto-dismiss pill timeout and closes immediately if AI automation starts working.
 */
@Composable
internal fun PageZoomBannerHost(
    uiState: BrowserUiState,
    webViewPool: WebViewPool,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    val aiWorking = isAiCurrentlyWorking(sessionState, pauseState.isPaused)

    LaunchedEffect(uiState.isZoomBannerVisible, aiWorking, uiState.isHomeContentVisible, uiState.isReaderVisible) {
        if (uiState.isZoomBannerVisible && (aiWorking || uiState.isHomeContentVisible || uiState.isReaderVisible)) {
            onEvent(CloseZoomBanner)
        }
    }

    if (!uiState.isZoomBannerVisible || aiWorking || uiState.isHomeContentVisible || uiState.isReaderVisible) return

    val activeTab = uiState.activeTab ?: return
    val webUrl = uiState.webPageUrl(activeTab) ?: return
    val normalizedHost = SiteZoomPolicy.normalizeHost(webUrl)
    val isIncognito = activeTab.isIncognito

    // Collect store flows so UI recomposes immediately, while resolving through one helper.
    val persisted by SiteZoomStore.shared.persistedFlow.collectAsStateWithLifecycle()
    val incognito by SiteZoomStore.shared.incognitoFlow.collectAsStateWithLifecycle()
    val resolvedPercent = remember(webUrl, persisted, incognito, uiState.settings.defaultPageZoomPercent, isIncognito) {
        SiteZoomStore.shared.resolveForUrl(
            urlOrHost = webUrl,
            isIncognito = isIncognito,
            globalDefaultOverride = uiState.settings.defaultPageZoomPercent,
        )
    }
    var livePercent by remember(activeTab.id, webUrl, resolvedPercent) { mutableIntStateOf(resolvedPercent) }

    val applyZoom: (Int) -> Unit = { rawPercent ->
        val snapped = SiteZoomPolicy.snapToStep(rawPercent)
        val previous = livePercent
        val globalDefault = SiteZoomPolicy.clamp(uiState.settings.defaultPageZoomPercent)
        livePercent = snapped
        if (snapped != previous) {
            AiActionBannerController.show(
                when {
                    snapped == SiteZoomPolicy.DEFAULT_PERCENT -> "Zoom reset"
                    snapped > previous -> "Zooming in"
                    else -> "Zooming out"
                },
            )
        }
        if (isIncognito) {
            SiteZoomStore.shared.setIncognitoZoom(normalizedHost ?: webUrl, snapped)
        } else if (normalizedHost != null) {
            val removeRule = snapped == SiteZoomPolicy.DEFAULT_PERCENT && globalDefault == SiteZoomPolicy.DEFAULT_PERCENT
            if (removeRule) {
                SiteZoomStore.shared.removePersistedZoomImmediate(normalizedHost)
            } else {
                SiteZoomStore.shared.setPersistedZoomImmediate(normalizedHost, snapped)
            }
            PageActionsEngines.ioScope().launch {
                if (removeRule) SiteZoomSync.removeHostZoom(normalizedHost)
                else SiteZoomSync.setHostZoom(normalizedHost, snapped)
            }
        } else {
            SiteZoomStore.shared.setGlobalDefault(snapped)
        }
        webViewPool.broadcastSiteZoom(activeTab.id)
    }

    val dockClearance = if (uiState.isDockShown()) LocalDockBottomChrome.current + 8.dp else 0.dp
    PageZoomBanner(
        percent = livePercent,
        onStepChange = { delta -> applyZoom(stepSiteZoom(livePercent, delta)) },
        onPercentChange = applyZoom,
        onReset = { applyZoom(SiteZoomPolicy.DEFAULT_PERCENT) },
        onClose = { onEvent(CloseZoomBanner) },
        modifier = modifier.navigationBarsPadding().padding(bottom = dockClearance),
    )
}

@Composable
internal fun PageZoomBanner(
    percent: Int,
    onStepChange: (Int) -> Unit,
    onPercentChange: (Int) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val steps = SiteZoomPolicy.STEPS
    val snapped = SiteZoomPolicy.snapToStep(percent)
    val stepIndex = steps.indexOf(snapped).coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("page_zoom_banner"),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier.heightIn(min = 48.dp).padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.tab_context_zoom_percent, snapped),
                        style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = onReset,
                        enabled = snapped != SiteZoomPolicy.DEFAULT_PERCENT,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("zoom_banner_reset"),
                    ) {
                        Text(
                            text = stringResource(R.string.page_actions_zoom_reset),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).testTag("zoom_banner_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.find_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = { onStepChange(-1) },
                        enabled = stepIndex > 0,
                        modifier = Modifier.size(48.dp).testTag("zoom_banner_minus"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = stringResource(R.string.zoom_banner_decrease),
                        )
                    }
                    Slider(
                        value = stepIndex.toFloat(),
                        onValueChange = { raw ->
                            val idx = raw.roundToInt().coerceIn(0, steps.lastIndex)
                            onPercentChange(steps[idx])
                        },
                        valueRange = 0f..steps.lastIndex.toFloat(),
                        steps = steps.size - 2,
                        modifier = Modifier.weight(1f).testTag("zoom_banner_slider"),
                    )
                    IconButton(
                        onClick = { onStepChange(1) },
                        enabled = stepIndex < steps.lastIndex,
                        modifier = Modifier.size(48.dp).testTag("zoom_banner_plus"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.zoom_banner_increase),
                        )
                    }
                }
            }
        }
    }
}
