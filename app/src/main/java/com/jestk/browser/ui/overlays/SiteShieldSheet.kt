// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.ui.components.ProstoSwitchRow
import com.jestk.browser.ui.screens.SettingsCategory
import com.jestk.browser.ui.theme.LocalProstoTypography
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.CloseActiveSheet
import com.jestk.browser.ui.viewmodel.OpenSettingsCategory
import com.jestk.browser.ui.viewmodel.ReloadTab
import com.jestk.browser.ui.viewmodel.SetSiteBlocking
import com.jestk.browser.ui.viewmodel.isSiteAllowlisted
import com.jestk.browser.ui.viewmodel.webPageUrl
import com.jestk.browser.ui.views.formatStatCount
import kotlinx.coroutines.CoroutineScope

/**
 * Screen-level host for the Shield site-protection sheet.
 * Closes immediately if AI automation starts working.
 */
@Composable
internal fun ShieldSheetHost(
    uiState: BrowserUiState,
    sheetScope: CoroutineScope,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    val aiWorking = isAiCurrentlyWorking(sessionState, pauseState.isPaused)

    LaunchedEffect(uiState.isShieldSheetVisible, aiWorking) {
        if (uiState.isShieldSheetVisible && aiWorking) {
            onEvent(CloseActiveSheet)
        }
    }

    if (!uiState.isShieldSheetVisible || aiWorking) return

    val activeTab = uiState.activeTab ?: return
    val webUrl = uiState.webPageUrl(activeTab) ?: return
    val hostLabel = SiteZoomPolicy.normalizeHost(webUrl) ?: webUrl
    val isBlockingEnabled = !uiState.isSiteAllowlisted(webUrl, activeTab.workspaceId)

    SiteShieldSheet(
        hostLabel = hostLabel,
        isBlockingEnabled = isBlockingEnabled,
        blockedAdsCount = uiState.blockedAdsCount,
        blockedTrackersCount = uiState.blockedTrackersCount,
        sheetScope = sheetScope,
        onToggleBlocking = { nextEnabled, allWorkspaces ->
            onEvent(
                SetSiteBlocking(
                    url = webUrl,
                    workspaceId = activeTab.workspaceId,
                    enableBlocking = nextEnabled,
                    allWorkspaces = allWorkspaces,
                ),
            )
        },
        onReloadPage = { onEvent(ReloadTab(activeTab.id)) },
        onOpenProtectionSettings = { onEvent(OpenSettingsCategory(SettingsCategory.PROTECTION)) },
        onDismiss = { onEvent(CloseActiveSheet) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SiteShieldSheet(
    hostLabel: String,
    isBlockingEnabled: Boolean,
    blockedAdsCount: Long,
    blockedTrackersCount: Long,
    sheetScope: CoroutineScope,
    onToggleBlocking: (enableBlocking: Boolean, allWorkspaces: Boolean) -> Unit,
    onReloadPage: () -> Unit,
    onOpenProtectionSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var allWorkspaces by remember { mutableStateOf(false) }
    var needsReload by remember { mutableStateOf(false) }
    val paneTitleText = stringResource(R.string.shield_sheet_pane_title)

    val dismissWith = rememberSheetDismisser(
        scope = sheetScope,
        sheetState = sheetState,
        onClosed = onDismiss,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets.safeDrawing },
        dragHandle = {
            Box(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).semantics { hideFromAccessibility() },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(width = 36.dp, height = 4.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                )
            }
        },
        modifier = Modifier.semantics { paneTitle = paneTitleText }.testTag("site_shield_sheet"),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShieldSheetHeader(hostLabel = hostLabel, isBlockingEnabled = isBlockingEnabled)
                ShieldStatsCard(blockedAdsCount = blockedAdsCount, blockedTrackersCount = blockedTrackersCount)

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ProstoSwitchRow(
                            checked = isBlockingEnabled,
                            onCheckedChange = { next ->
                                needsReload = true
                                onToggleBlocking(next, allWorkspaces)
                            },
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.heightIn(min = 52.dp).testTag("shield_blocking_toggle"),
                        ) {
                            Text(
                                text = stringResource(R.string.shield_toggle_site_blocking),
                                style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (isBlockingEnabled) {
                            ProstoSwitchRow(
                                checked = allWorkspaces,
                                onCheckedChange = { allWorkspaces = it },
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("shield_all_workspaces_toggle"),
                            ) {
                                Text(
                                    text = stringResource(R.string.disable_blocking_all_workspaces),
                                    style = LocalProstoTypography.current.bodySm,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                if (needsReload) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.shield_reload_hint),
                                style = LocalProstoTypography.current.bodySm,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { dismissWith { onReloadPage() } },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("shield_reload_button"),
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(text = stringResource(R.string.shield_reload_action))
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(role = Role.Button) { dismissWith { onOpenProtectionSettings() } }
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                            .testTag("shield_open_settings"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = stringResource(R.string.shield_protection_settings),
                            style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShieldSheetHeader(hostLabel: String, isBlockingEnabled: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (isBlockingEnabled) Icons.Filled.Shield else Icons.Outlined.Shield,
            contentDescription = null,
            tint = if (isBlockingEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(26.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hostLabel,
                style = LocalProstoTypography.current.headlineSm.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(if (isBlockingEnabled) R.string.home_protection_active else R.string.shield_site_paused),
                style = LocalProstoTypography.current.bodySm,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ShieldStatsCard(blockedAdsCount: Long, blockedTrackersCount: Long) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatStatCount(blockedAdsCount),
                        style = LocalProstoTypography.current.headlineLg.copy(fontSize = 26.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.privacy_stat_ads_blocked),
                        style = LocalProstoTypography.current.bodySm,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatStatCount(blockedTrackersCount),
                        style = LocalProstoTypography.current.headlineLg.copy(fontSize = 26.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.privacy_stat_trackers_stopped),
                        style = LocalProstoTypography.current.bodySm,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = stringResource(R.string.shield_total_stats_note),
                style = LocalProstoTypography.current.labelSm,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
