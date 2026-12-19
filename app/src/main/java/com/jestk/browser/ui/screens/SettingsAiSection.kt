package com.jestk.browser.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorStore

/**
 * Settings section for NavAI AI Form Automation.
 * Discloses the optional connector endpoint, zero-telemetry policy, and sensitive domain guards.
 */
@Composable
internal fun SettingsAiSection() {
    val context = LocalContext.current
    val isEnabled by AiConnectorStore.isAiEnabled.collectAsState()
    val isConnectorMode by AiConnectorStore.isConnectorMode.collectAsState()
    val token by AiConnectorStore.connectorToken.collectAsState()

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
            if (isConnectorMode) {
                row {
                    SettingClickableRow(
                        icon = Icons.Default.Key,
                        title = stringResource(R.string.ai_settings_token_title),
                        summary = token.ifEmpty { stringResource(R.string.ai_settings_rotate_token) },
                        onClick = {
                            if (token.isNotEmpty()) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("NavAI Token", token))
                                Toast.makeText(context, R.string.url_copied, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
                row {
                    SettingClickableRow(
                        icon = Icons.Default.Refresh,
                        title = stringResource(R.string.ai_settings_rotate_token),
                        summary = stringResource(R.string.ai_settings_endpoint_desc, AiConnectorStore.CONNECTOR_ENDPOINT),
                        onClick = {
                            AiConnectorStore.rotateToken(context)
                        },
                    )
                }
                row {
                    SettingClickableRow(
                        icon = Icons.Default.DeleteForever,
                        title = stringResource(R.string.ai_settings_terminate_connector),
                        summary = AiConnectorStore.CONNECTOR_ENDPOINT,
                        onClick = {
                            AiConnectorStore.terminateConnector(context)
                        },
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
}
