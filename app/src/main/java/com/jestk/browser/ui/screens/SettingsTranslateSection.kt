// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.engine.translate.TranslateLanguages
import com.jestk.browser.ui.components.GroupedRow
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.SetTranslateTargetLang
import com.jestk.browser.ui.viewmodel.ToggleTranslateNeverLang
import com.jestk.browser.ui.viewmodel.ToggleTranslateNeverSite

/** Settings screen body for on-device ML Kit translation preferences and exclusions. */
@Composable
internal fun SettingsTranslateSection(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val settings = uiState.settings
    val targetLang = settings.translateTargetLang

    // Resolve the strings outside forEach: stringResource() is @Composable and cannot be
    // called from a plain lambda (the build failed with "@Composable invocations can only
    // happen from the context of a @Composable function").
    val offlineSupportedLabel = stringResource(R.string.translate_settings_offline_supported)
    val onlineOnlyLabel = stringResource(R.string.translate_settings_online_only)

    SettingsSectionHeader(title = stringResource(R.string.translate_settings_target_header))
    SettingsGroup {
        TranslateLanguages.ALL_OPTIONS.forEach { option ->
            val selected = option.code == targetLang
            val summary = if (option.isSupportedOffline) offlineSupportedLabel else onlineOnlyLabel
            row {
                val position = LocalRowPosition.current
                GroupedRow(
                    index = position.index,
                    count = position.count,
                    onClick = { onEvent(SetTranslateTargetLang(option.code)) },
                ) {
                    SettingsRowIcon(Icons.Outlined.Translate)
                    SettingsRowTexts(
                        title = option.label,
                        summary = summary,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.translate_settings_selected),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    SettingsSectionHeader(title = stringResource(R.string.translate_settings_never_sites_header))
    SettingsGroup {
        if (settings.translateNeverSites.isEmpty()) {
            row {
                val position = LocalRowPosition.current
                GroupedRow(index = position.index, count = position.count) {
                    SettingsRowNote(text = stringResource(R.string.translate_settings_never_sites_empty))
                }
            }
        } else {
            settings.translateNeverSites.sorted().forEach { host ->
                row {
                    RemovableExclusionRow(
                        title = host,
                        removeContentDescription = stringResource(R.string.translate_settings_remove_exclusion, host),
                        onRemove = { onEvent(ToggleTranslateNeverSite(host, never = false)) },
                    )
                }
            }
        }
    }

    SettingsSectionHeader(title = stringResource(R.string.translate_settings_never_langs_header))
    SettingsGroup {
        if (settings.translateNeverLangs.isEmpty()) {
            row {
                val position = LocalRowPosition.current
                GroupedRow(index = position.index, count = position.count) {
                    SettingsRowNote(text = stringResource(R.string.translate_settings_never_langs_empty))
                }
            }
        } else {
            settings.translateNeverLangs.sorted().forEach { code ->
                val label = TranslateLanguages.displayName(code)
                row {
                    RemovableExclusionRow(
                        title = label,
                        removeContentDescription = stringResource(R.string.translate_settings_remove_exclusion, label),
                        onRemove = { onEvent(ToggleTranslateNeverLang(code, never = false)) },
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    SettingsRowNote(text = stringResource(R.string.translate_settings_attribution))
}

@Composable
private fun RemovableExclusionRow(
    title: String,
    removeContentDescription: String,
    onRemove: () -> Unit,
) {
    val position = LocalRowPosition.current
    GroupedRow(index = position.index, count = position.count) {
        SettingsRowTexts(
            title = title,
            summary = null,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = removeContentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
