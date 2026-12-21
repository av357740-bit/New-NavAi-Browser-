package com.jestk.browser.ui.overlays

import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiConnectorProfile
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.ai.SensitiveDomainGuard

private val StatusGreen = Color(0xFF22C55E)
private val StatusAmber = Color(0xFFF59E0B)
private val StatusGrey = Color(0xFF94A3B8)

/**
 * Quick AI selector menu opened from the sparkle icon.
 * Shows only paired/connected AI models (zero manual copy/paste JSON UI):
 * - Tap row to activate (one active at a time).
 * - Toggle Switch per connector ON/OFF directly.
 * - Prominent "Stop & turn off AI" button (distinct from the floating Play/Pause button).
 * - Long-press row for Reconnect / Rotate token / Revoke.
 * - Shows first 2 models by default with an expandable "Show all (n)" toggle when > 2 exist.
 */
@Composable
fun AiFormAssistantSheet(
    url: String,
    isIncognito: Boolean,
    @Suppress("UNUSED_PARAMETER") webView: WebView?,
    onDismiss: () -> Unit,
    onOpenAiSettings: () -> Unit = onDismiss,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val connectors by AiConnectorStore.connectors.collectAsStateWithLifecycle()
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val verifiedKeys by AiConnectorStore.verifiedConnectorKeys.collectAsStateWithLifecycle()
    val isConnectorMode by AiConnectorStore.isConnectorMode.collectAsStateWithLifecycle()
    val isRunActive by AiActionBannerController.isRunActive.collectAsStateWithLifecycle()
    val isSensitive = remember(url, isIncognito) {
        SensitiveDomainGuard.isSensitive(url, isIncognito)
    }
    // Show ONLY connectors that are actually live-connected and have started working.
    val paired = remember(connectors, sessionState, verifiedKeys) {
        connectors.filter { AiConnectorStore.isConnectorConnectedAndWorking(it, sessionState, verifiedKeys) }
    }
    val showStopButton = isConnectorMode ||
        isRunActive ||
        sessionState is AiSessionState.ConnectedIdle ||
        sessionState is AiSessionState.Working
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            SheetHeader(
                title = stringResource(R.string.ai_menu_title),
                closeDescription = stringResource(R.string.dismiss),
                onClose = onDismiss,
            )
            Spacer(modifier = Modifier.height(12.dp))

            when {
                isSensitive -> SensitiveBlockedNotice()
                paired.isEmpty() -> EmptyConnectorsState(onOpenAiSettings = onOpenAiSettings)
                else -> {
                    val visibleList = if (expanded || paired.size <= 2) paired else paired.take(2)
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                    ) {
                        items(visibleList, key = { it.id }) { profile ->
                            ConnectorMenuRow(
                                profile = profile,
                                sessionState = sessionState,
                                onActivate = {
                                    AiConnectorStore.setActiveConnector(context, profile.id)
                                },
                                onToggleEnabled = { enabled ->
                                    AiConnectorStore.setConnectorEnabled(context, profile.id, enabled)
                                },
                                onReconnect = {
                                    AiConnectorStore.setActiveConnector(context, profile.id)
                                    AiConnectorStore.connectWebSocket(context, force = true)
                                },
                                onRotate = { AiConnectorStore.rotateConnector(context, profile.id) },
                                onRevoke = { AiConnectorStore.revokeConnector(context, profile.id) },
                            )
                        }
                    }

                    if (paired.size > 2) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Text(
                                text = if (expanded) {
                                    stringResource(R.string.ai_menu_show_less)
                                } else {
                                    stringResource(R.string.ai_menu_show_all_format, paired.size)
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = onOpenAiSettings,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.ai_menu_open_settings))
                    }
                }
            }

            if (showStopButton) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        AiRunPauseController.resume()
                        AiActionBannerController.forceIdle()
                        AiConnectorStore.clearVisualTarget()
                        AiConnectorStore.setConnectorMode(context, false)
                        onDismiss()
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.85f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ai_menu_stop_turn_off),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SensitiveBlockedNotice() {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.ai_sheet_sensitive_blocked),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun EmptyConnectorsState(onOpenAiSettings: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
    ) {
        Text(
            text = stringResource(R.string.ai_menu_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.ai_menu_empty_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onOpenAiSettings,
            shape = CircleShape,
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.ai_menu_open_settings))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConnectorMenuRow(
    profile: AiConnectorProfile,
    sessionState: AiSessionState,
    onActivate: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onReconnect: () -> Unit,
    onRotate: () -> Unit,
    onRevoke: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val toggleLabel = stringResource(R.string.ai_menu_connector_toggle, profile.name)
    val dotColor = when {
        !profile.enabled -> StatusGrey
        sessionState is AiSessionState.ConnectedIdle || sessionState is AiSessionState.Working -> StatusGreen
        sessionState is AiSessionState.Stale || sessionState is AiSessionState.Connecting -> StatusAmber
        else -> StatusGrey
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (profile.isActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
                width = if (profile.isActive) 1.5.dp else 1.dp,
                color = if (profile.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(
                    onClick = onActivate,
                    onLongClick = { menuExpanded = true },
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = profile.providerLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (profile.isActive) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.ai_connector_state_active),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Switch(
                    checked = profile.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.semantics { contentDescription = toggleLabel },
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ai_connector_reconnect)) },
                onClick = {
                    menuExpanded = false
                    onReconnect()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ai_settings_rotate_token)) },
                onClick = {
                    menuExpanded = false
                    onRotate()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.ai_connector_revoke),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    menuExpanded = false
                    onRevoke()
                },
            )
        }
    }
}
