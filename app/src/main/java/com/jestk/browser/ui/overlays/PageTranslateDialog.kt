// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.engine.translate.TabTranslationState
import com.jestk.browser.engine.translate.TranslateFailureReason
import com.jestk.browser.engine.translate.TranslateLanguages
import com.jestk.browser.ui.theme.LocalProstoTypography

/**
 * Interactive Translate dialog supporting:
 * - Language selection (with offline vs online-only clarity for `pa`, `ml`, `or`, `as`)
 * - One-time ~30 MB model download prompt (indeterminate progress bar)
 * - In-place translation / "Show original" restore
 * - "Open in Google Translate" fallback (preserves original page for Back)
 * - "Never on this site" / "Never this language" rules
 * - Mandatory small "Translated by Google" attribution
 */
@Composable
internal fun PageTranslateDialog(
    siteHost: String?,
    targetLang: String,
    tabState: TabTranslationState,
    neverSites: Set<String>,
    neverLangs: Set<String>,
    onSelectTargetLang: (String) -> Unit,
    onTranslate: (langCode: String, allowDownload: Boolean) -> Unit,
    onShowOriginal: () -> Unit,
    onOpenInGoogleTranslate: (langCode: String) -> Unit,
    onToggleNeverSite: (host: String, never: Boolean) -> Unit,
    onToggleNeverLang: (langCode: String, never: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickingLang by remember { mutableStateOf(false) }
    val selectedLangName = TranslateLanguages.displayName(targetLang)
    val isSupported = TranslateLanguages.isSupportedOffline(targetLang)
    val isSiteBlocked = siteHost != null && neverSites.any { it.equals(siteHost, ignoreCase = true) }
    val isLangBlocked = neverLangs.any { TranslateLanguages.normalizeCode(it) == TranslateLanguages.normalizeCode(targetLang) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.translate_dialog_title),
                style = LocalProstoTypography.current.headlineSm.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        text = {
            if (pickingLang) {
                LanguagePickerBody(
                    selectedCode = targetLang,
                    onPick = { code ->
                        onSelectTargetLang(code)
                        pickingLang = false
                    },
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clickable { pickingLang = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.translate_dialog_target_label),
                            style = LocalProstoTypography.current.bodyMd,
                        )
                        Text(
                            text = selectedLangName,
                            style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    when (tabState) {
                        is TabTranslationState.Downloading -> {
                            Text(
                                text = stringResource(
                                    R.string.translate_downloading_model,
                                    TranslateLanguages.displayName(tabState.targetLang),
                                ),
                                style = LocalProstoTypography.current.bodySm,
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        is TabTranslationState.Translating -> {
                            Text(
                                text = stringResource(
                                    R.string.translate_in_progress,
                                    TranslateLanguages.displayName(tabState.targetLang),
                                ),
                                style = LocalProstoTypography.current.bodySm,
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        is TabTranslationState.Translated -> {
                            Text(
                                text = stringResource(
                                    R.string.translate_done_status,
                                    TranslateLanguages.displayName(tabState.targetLang),
                                ),
                                style = LocalProstoTypography.current.bodySm,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        is TabTranslationState.Failed -> {
                            val langName = TranslateLanguages.displayName(tabState.targetLang)
                            val msg = when (tabState.reason) {
                                TranslateFailureReason.UNSUPPORTED_LANGUAGE ->
                                    stringResource(R.string.translate_error_unsupported_lang, langName)
                                TranslateFailureReason.MODEL_DOWNLOAD_REQUIRED ->
                                    stringResource(R.string.translate_error_model_needed, langName)
                                TranslateFailureReason.MODEL_DOWNLOAD_FAILED ->
                                    stringResource(R.string.translate_error_download_failed, langName)
                                TranslateFailureReason.OFFLINE ->
                                    stringResource(R.string.translate_error_offline, langName)
                                TranslateFailureReason.READER_ACTIVE ->
                                    stringResource(R.string.translate_error_reader_active)
                                TranslateFailureReason.EMPTY_PAGE, TranslateFailureReason.ERROR ->
                                    stringResource(R.string.translate_error_generic)
                            }
                            Text(
                                text = msg,
                                style = LocalProstoTypography.current.bodySm,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        TabTranslationState.Idle -> {
                            if (!isSupported) {
                                Text(
                                    text = stringResource(R.string.translate_error_unsupported_lang, selectedLangName),
                                    style = LocalProstoTypography.current.bodySm,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.translate_model_hint, selectedLangName),
                                    style = LocalProstoTypography.current.bodySm,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    if (!siteHost.isNullOrBlank()) {
                        RuleSwitchRow(
                            label = stringResource(R.string.translate_never_this_site, siteHost),
                            checked = isSiteBlocked,
                            onCheckedChange = { onToggleNeverSite(siteHost, it) },
                        )
                    }
                    RuleSwitchRow(
                        label = stringResource(R.string.translate_never_this_lang, selectedLangName),
                        checked = isLangBlocked,
                        onCheckedChange = { onToggleNeverLang(targetLang, it) },
                    )

                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.translate_settings_attribution),
                        style = LocalProstoTypography.current.labelSm,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (pickingLang) {
                TextButton(onClick = { pickingLang = false }) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            } else if (tabState is TabTranslationState.Translated) {
                TextButton(onClick = onShowOriginal) {
                    Text(text = stringResource(R.string.translate_show_original))
                }
            } else if (isSupported && tabState !is TabTranslationState.Downloading && tabState !is TabTranslationState.Translating) {
                val labelRes =
                    if (tabState is TabTranslationState.Failed && tabState.reason == TranslateFailureReason.MODEL_DOWNLOAD_REQUIRED) {
                        R.string.translate_download_and_translate
                    } else {
                        R.string.translate_action_now
                    }
                TextButton(onClick = { onTranslate(targetLang, true) }) {
                    Text(text = stringResource(labelRes))
                }
            } else {
                TextButton(onClick = { onOpenInGoogleTranslate(targetLang) }) {
                    Text(text = stringResource(R.string.translate_open_google_web))
                }
            }
        },
        dismissButton = {
            if (!pickingLang) {
                Row {
                    if (isSupported || tabState is TabTranslationState.Failed) {
                        TextButton(onClick = { onOpenInGoogleTranslate(targetLang) }) {
                            Text(text = stringResource(R.string.translate_open_google_short))
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(android.R.string.cancel))
                    }
                }
            }
        },
    )
}

@Composable
private fun LanguagePickerBody(
    selectedCode: String,
    onPick: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
    ) {
        TranslateLanguages.ALL_OPTIONS.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable { onPick(option.code) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = option.label, style = LocalProstoTypography.current.bodyMd)
                    if (!option.isSupportedOffline) {
                        Text(
                            text = stringResource(R.string.translate_settings_online_only),
                            style = LocalProstoTypography.current.labelSm,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (option.code == selectedCode) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = LocalProstoTypography.current.bodySm,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
