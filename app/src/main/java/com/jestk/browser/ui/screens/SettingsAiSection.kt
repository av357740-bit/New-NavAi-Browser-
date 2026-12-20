package com.jestk.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiAutomationSpeed
import com.jestk.browser.ai.AiBridgeErrorKind
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiProtocolConstants
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.engine.DomainIdentityOverrides

private val HealthGreen = Color(0xFF22C55E)
private val HealthAmber = Color(0xFFF59E0B)
private val HealthGrey = Color(0xFF94A3B8)

/**
 * Settings section for NavAI AI Automation:
 * - Honest live socket status (green / amber Stale / grey Disconnected) + reconnect counter & button.
 * - Auto-resume after background preference.
 * - Multi-connector list with grey REVOKED history rows & strict SHA-256 revoke isolation.
 */
@Composable
internal fun SettingsAiSection() {
    val context = LocalContext.current
    val isEnabled by AiConnectorStore.isAiEnabled.collectAsStateWithLifecycle()
    val isConnectorMode by AiConnectorStore.isConnectorMode.collectAsStateWithLifecycle()
    val connectors by AiConnectorStore.connectors.collectAsStateWithLifecycle()
    val activeToken by AiConnectorStore.connectorToken.collectAsStateWithLifecycle()
    val deviceId by AiConnectorStore.deviceId.collectAsStateWithLifecycle()
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val verifiedKeys by AiConnectorStore.verifiedConnectorKeys.collectAsStateWithLifecycle()
    val diagnostics by AiConnectorStore.diagnostics.collectAsStateWithLifecycle()
    val speedMode by AiConnectorStore.automationSpeed.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    val isBusy by AiConnectorStore.isBusy.collectAsStateWithLifecycle()

    var newName by remember { mutableStateOf("") }
    var newProvider by remember { mutableStateOf("") }
    var showDetails by remember { mutableStateOf(false) }

    SettingsSectionHeader(title = stringResource(R.string.settings_category_ai))
    SettingsGroup {
        row {
            SettingToggleRow(
                icon = Icons.Default.AutoAwesome,
                title = stringResource(R.string.ai_settings_enable_title),
                summary = stringResource(R.string.ai_settings_enable_desc),
                checked = isEnabled,
                onCheckedChange = { AiConnectorStore.setAiEnabled(context, it) },
            )
        }
    }

    if (isEnabled) {
        SettingsSectionHeader(title = stringResource(R.string.ai_speed_section_title))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        ) {
            SpeedChip(R.string.ai_speed_fast, speedMode == AiAutomationSpeed.FAST) {
                AiConnectorStore.setAutomationSpeed(context, AiAutomationSpeed.FAST)
            }
            SpeedChip(R.string.ai_speed_normal, speedMode == AiAutomationSpeed.NORMAL) {
                AiConnectorStore.setAutomationSpeed(context, AiAutomationSpeed.NORMAL)
            }
            SpeedChip(R.string.ai_speed_slow, speedMode == AiAutomationSpeed.SLOW) {
                AiConnectorStore.setAutomationSpeed(context, AiAutomationSpeed.SLOW)
            }
        }

        SettingsGroup {
            row {
                SettingToggleRow(
                    icon = Icons.Default.PlayCircle,
                    title = stringResource(R.string.ai_auto_resume_title),
                    summary = stringResource(R.string.ai_auto_resume_desc),
                    checked = pauseState.autoResumeOnForeground,
                    onCheckedChange = { AiRunPauseController.setAutoResumeOnForeground(context, it) },
                )
            }
        }

        SettingsSectionHeader(title = stringResource(R.string.ai_settings_mode_title))
        SettingsGroup {
            row {
                SettingToggleRow(
                    icon = Icons.Default.CloudQueue,
                    title = stringResource(R.string.ai_settings_mode_connector),
                    summary = stringResource(R.string.ai_settings_mode_connector_desc),
                    checked = isConnectorMode,
                    onCheckedChange = { AiConnectorStore.setConnectorMode(context, it) },
                )
            }
        }

        if (isConnectorMode) {
            Spacer(modifier = Modifier.height(10.dp))
            val statusRes = when (sessionState) {
                AiSessionState.Disconnected -> R.string.ai_ws_status_disconnected
                AiSessionState.Connecting -> R.string.ai_ws_status_connecting
                AiSessionState.ConnectedIdle -> R.string.ai_ws_status_connected
                AiSessionState.Stale -> R.string.ai_ws_status_stale
                AiSessionState.Working -> R.string.ai_ws_status_working
            }
            val statusDot = when (sessionState) {
                AiSessionState.ConnectedIdle, AiSessionState.Working -> HealthGreen
                AiSessionState.Stale, AiSessionState.Connecting -> HealthAmber
                AiSessionState.Disconnected -> HealthGrey
            }
            val errorRes = when (diagnostics.errorKind) {
                AiBridgeErrorKind.NONE -> null
                AiBridgeErrorKind.NO_TOKEN -> R.string.ai_error_no_token
                AiBridgeErrorKind.TOKEN_REJECTED -> R.string.ai_error_token_rejected
                AiBridgeErrorKind.TOKEN_REVOKED -> R.string.ai_error_token_revoked
                AiBridgeErrorKind.DEVICE_NOT_PAIRED -> R.string.ai_error_device_not_paired
                AiBridgeErrorKind.NETWORK_ERROR -> R.string.ai_error_network
                AiBridgeErrorKind.PHONE_OFFLINE -> R.string.ai_error_phone_offline
                AiBridgeErrorKind.STALE_CONNECTION -> R.string.ai_error_stale_connection
                AiBridgeErrorKind.UNKNOWN -> R.string.ai_error_unknown
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(statusDot),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ai_ws_status_format, stringResource(statusRes)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (deviceId.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.ai_device_id_format, deviceId),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (diagnostics.reconnectAttempt > 0) {
                        Text(
                            text = stringResource(R.string.ai_reconnect_attempt_format, diagnostics.reconnectAttempt),
                            style = MaterialTheme.typography.bodySmall,
                            color = HealthAmber,
                        )
                    }
                    if (errorRes != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(errorRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    diagnostics.lastTestSuccess?.let { passed ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(if (passed) R.string.ai_test_passed else R.string.ai_test_failed),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { AiConnectorStore.connectWebSocket(context, force = true) },
                            enabled = !isBusy,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.ai_action_reconnect_now))
                        }
                        OutlinedButton(
                            onClick = { AiConnectorStore.testActiveConnector(context) },
                            enabled = !isBusy,
                        ) {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.ai_action_test_connection))
                        }
                    }
                    if (diagnostics.lastHttpStatus != null || !diagnostics.lastErrorBody.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(if (showDetails) R.string.ai_details_hide else R.string.ai_details_show),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { showDetails = !showDetails },
                        )
                        if (showDetails) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.ai_details_body,
                                    diagnostics.lastHttpStatus?.toString() ?: "—",
                                    diagnostics.lastErrorBody.orEmpty(),
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            SettingsSectionHeader(title = stringResource(R.string.ai_connectors_list_title))
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = { Text(stringResource(R.string.ai_connector_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = newProvider,
                onValueChange = { newProvider = it },
                placeholder = { Text(stringResource(R.string.ai_connector_provider_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    AiConnectorStore.addAndPairConnector(context, newName, newProvider)
                    newName = ""
                    newProvider = ""
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.ai_connector_add_and_pair))
            }

            Spacer(modifier = Modifier.height(10.dp))
            if (connectors.isEmpty()) {
                Text(
                    text = stringResource(R.string.ai_connectors_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                ) {
                    items(connectors, key = { it.id }) { profile ->
                        SettingsAiConnectorCard(
                            profile = profile,
                            sessionState = sessionState,
                            verifiedConnectorKeys = verifiedKeys,
                            context = context,
                            onActivate = { AiConnectorStore.setActiveConnector(context, profile.id) },
                            onToggleEnabled = { AiConnectorStore.setConnectorEnabled(context, profile.id, it) },
                            onRotate = { AiConnectorStore.rotateConnector(context, profile.id) },
                            onRevoke = { AiConnectorStore.revokeConnector(context, profile.id) },
                            onRemoveRevoked = { AiConnectorStore.deleteConnector(context, profile.id) },
                        )
                    }
                }
            }

            SettingsSectionHeader(title = stringResource(R.string.ai_guide_title))
            val guideSnippet = buildString {
                appendLine("Base URL: ${AiProtocolConstants.CONNECTOR_ENDPOINT}")
                appendLine("Header: Authorization: Bearer ${activeToken.ifBlank { "<token>" }}")
                append("Example: POST ${AiProtocolConstants.CONNECTOR_ENDPOINT}${AiProtocolConstants.LIST_TABS_PATH} body {}")
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = guideSnippet,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.ai_guide_phone_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(onClick = { copyText(context, "NavAI Setup", guideSnippet) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.ai_guide_copy))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            SettingsGroup {
                row {
                    SettingClickableRow(
                        icon = Icons.Default.DeleteForever,
                        title = stringResource(R.string.ai_settings_terminate_connector),
                        summary = AiConnectorStore.CONNECTOR_ENDPOINT,
                        onClick = { AiConnectorStore.terminateAll(context) },
                    )
                }
            }
        }
    }

    SettingsSectionHeader(title = stringResource(R.string.ai_settings_privacy_notice_title))
    SettingsGroup {
        row {
            SettingClickableRow(
                icon = Icons.Default.Lock,
                title = stringResource(R.string.ai_settings_privacy_notice_title),
                summary = stringResource(R.string.ai_settings_privacy_notice_desc),
                onClick = {},
            )
        }
        row {
            SettingClickableRow(
                icon = Icons.Default.Shield,
                title = stringResource(R.string.ai_settings_sensitive_domains_title),
                summary = stringResource(R.string.ai_settings_sensitive_domains_desc),
                onClick = {},
            )
        }
    }

    val identityDomains by DomainIdentityOverrides.domains.collectAsStateWithLifecycle()
    var newIdentityDomain by remember { mutableStateOf("") }
    SettingsSectionHeader(title = stringResource(R.string.domain_identity_title))
    SettingsGroup {
        row {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.domain_identity_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = newIdentityDomain,
                    onValueChange = { newIdentityDomain = it },
                    placeholder = { Text(stringResource(R.string.domain_identity_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        if (DomainIdentityOverrides.addDomain(context, newIdentityDomain)) {
                            newIdentityDomain = ""
                        }
                    },
                    enabled = newIdentityDomain.isNotBlank(),
                ) {
                    Text(stringResource(R.string.domain_identity_add))
                }
                identityDomains.sorted().forEach { host ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(host, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = stringResource(R.string.domain_identity_remove),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.clickable { DomainIdentityOverrides.removeDomain(context, host) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedChip(labelRes: Int, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(labelRes)) },
    )
}
