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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.translate.TabTranslationState
import com.jestk.browser.engine.translate.TranslateFailureReason
import com.jestk.browser.engine.translate.TranslateLanguages
import com.jestk.browser.engine.translate.TranslatePolicy
import com.jestk.browser.ui.components.ProstoSwitchRow
import com.jestk.browser.ui.theme.LocalProstoTypography
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.CloseActiveSheet
import com.jestk.browser.ui.viewmodel.SetTranslateTargetLang
import com.jestk.browser.ui.viewmodel.ToggleTranslateNeverLang
import com.jestk.browser.ui.viewmodel.ToggleTranslateNeverSite
import com.jestk.browser.ui.viewmodel.UpdateTabTranslationState
import com.jestk.browser.ui.viewmodel.webPageUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Screen-level host for the compact Translate half-sheet so it survives dismissal of
 * [PageActionsSheet] and closes immediately if AI automation starts working.
 */
@Composable
internal fun TranslateSheetHost(
    uiState: BrowserUiState,
    webViewPool: WebViewPool,
    sheetScope: CoroutineScope,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val context = LocalContext.current
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    val aiWorking = isAiCurrentlyWorking(sessionState, pauseState.isPaused)

    LaunchedEffect(uiState.isTranslateSheetVisible, aiWorking) {
        if (uiState.isTranslateSheetVisible && aiWorking) {
            onEvent(CloseActiveSheet)
        }
    }

    if (!uiState.isTranslateSheetVisible || aiWorking) return

    val activeTab = uiState.activeTab ?: return
    val webUrl = uiState.webPageUrl(activeTab) ?: return
    val normalizedHost = SiteZoomPolicy.normalizeHost(webUrl)
    val tabTxState = uiState.tabTranslationStates[activeTab.id] ?: TabTranslationState.Idle
    val targetLang = uiState.settings.translateTargetLang

    val runTranslate: (String, Boolean) -> Unit = { langCode, allowDownload ->
        val wv = webViewPool.getWebView(activeTab.id)
        if (wv != null) {
            PageActionsEngines.ioScope().launch {
                PageActionsEngines.translate(context).translateWebView(
                    webView = wv,
                    pageUrl = webUrl,
                    targetLang = langCode,
                    allowModelDownload = allowDownload,
                    isReaderActive = uiState.isReaderVisible,
                    onState = { st -> onEvent(UpdateTabTranslationState(activeTab.id, st)) },
                )
            }
        }
    }

    PageTranslateSheet(
        siteHost = normalizedHost,
        targetLang = targetLang,
        tabState = tabTxState,
        neverSites = uiState.settings.translateNeverSites,
        neverLangs = uiState.settings.translateNeverLangs,
        sheetScope = sheetScope,
        onSelectTargetLang = { onEvent(SetTranslateTargetLang(it)) },
        onTranslate = runTranslate,
        onShowOriginal = {
            val wv = webViewPool.getWebView(activeTab.id)
            if (wv != null) {
                PageActionsEngines.ioScope().launch {
                    PageActionsEngines.translate(context).restoreOriginal(wv)
                    onEvent(UpdateTabTranslationState(activeTab.id, TabTranslationState.Idle))
                }
            }
        },
        onOpenInGoogleTranslate = { langCode ->
            val fallback = TranslatePolicy.buildGoogleTranslateFallbackUrl(webUrl, langCode)
            onEvent(BrowserUiEvent.LoadUrl(fallback))
        },
        onToggleNeverSite = { host, never -> onEvent(ToggleTranslateNeverSite(host, never)) },
        onToggleNeverLang = { lang, never -> onEvent(ToggleTranslateNeverLang(lang, never)) },
        onDismiss = { onEvent(CloseActiveSheet) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageTranslateSheet(
    siteHost: String?,
    targetLang: String,
    tabState: TabTranslationState,
    neverSites: Set<String>,
    neverLangs: Set<String>,
    sheetScope: CoroutineScope,
    onSelectTargetLang: (String) -> Unit,
    onTranslate: (langCode: String, allowDownload: Boolean) -> Unit,
    onShowOriginal: () -> Unit,
    onOpenInGoogleTranslate: (langCode: String) -> Unit,
    onToggleNeverSite: (host: String, never: Boolean) -> Unit,
    onToggleNeverLang: (langCode: String, never: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickingLang by remember { mutableStateOf(false) }
    val selectedLangName = TranslateLanguages.displayName(targetLang)
    val isSupported = TranslateLanguages.isSupportedOffline(targetLang)
    val isSiteBlocked = siteHost != null && neverSites.any { it.equals(siteHost, ignoreCase = true) }
    val isLangBlocked = neverLangs.any { TranslateLanguages.normalizeCode(it) == TranslateLanguages.normalizeCode(targetLang) }
    val paneTitleText = stringResource(R.string.translate_sheet_pane_title)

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
        modifier = Modifier.semantics { paneTitle = paneTitleText }.testTag("translate_sheet"),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.translate_sheet_title),
                    style = LocalProstoTypography.current.headlineSm.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )

                if (pickingLang) {
                    LanguagePickerCard(
                        selectedCode = targetLang,
                        onPick = { code ->
                            onSelectTargetLang(code)
                            pickingLang = false
                        },
                        onCancel = { pickingLang = false },
                    )
                } else {
                    LanguagePairCard(
                        targetLangName = selectedLangName,
                        onPickTarget = { pickingLang = true },
                    )

                    TranslateStatusBlock(tabState = tabState, selectedLangName = selectedLangName, isSupported = isSupported)

                    TranslateControlsCard(
                        siteHost = siteHost,
                        selectedLangName = selectedLangName,
                        isSiteBlocked = isSiteBlocked,
                        isLangBlocked = isLangBlocked,
                        onToggleNeverSite = onToggleNeverSite,
                        onToggleNeverLang = { never -> onToggleNeverLang(targetLang, never) },
                        onOpenGoogleWeb = { dismissWith { onOpenInGoogleTranslate(targetLang) } },
                    )

                    TranslatePrimaryAction(
                        tabState = tabState,
                        isSupported = isSupported,
                        onTranslate = { dismissWith { onTranslate(targetLang, true) } },
                        onShowOriginal = { dismissWith { onShowOriginal() } },
                        onOpenGoogleWeb = { dismissWith { onOpenInGoogleTranslate(targetLang) } },
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.translate_settings_attribution),
                            style = LocalProstoTypography.current.labelSm,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguagePairCard(targetLangName: String, onPickTarget: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.translate_source_auto),
                style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onPickTarget)
                    .padding(horizontal = 10.dp)
                    .testTag("translate_pick_lang"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = targetLangName,
                    style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TranslateStatusBlock(
    tabState: TabTranslationState,
    selectedLangName: String,
    isSupported: Boolean,
) {
    when (tabState) {
        is TabTranslationState.Downloading -> {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.translate_downloading_model, TranslateLanguages.displayName(tabState.targetLang)),
                    style = LocalProstoTypography.current.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        is TabTranslationState.Translating -> {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.translate_in_progress, TranslateLanguages.displayName(tabState.targetLang)),
                    style = LocalProstoTypography.current.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        is TabTranslationState.Translated -> {
            Text(
                text = stringResource(R.string.translate_done_status, TranslateLanguages.displayName(tabState.targetLang)),
                style = LocalProstoTypography.current.bodySm,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
        }
        is TabTranslationState.Failed -> {
            val langName = TranslateLanguages.displayName(tabState.targetLang)
            val msg = when (tabState.reason) {
                TranslateFailureReason.UNSUPPORTED_LANGUAGE -> stringResource(R.string.translate_error_unsupported_lang, langName)
                TranslateFailureReason.MODEL_DOWNLOAD_REQUIRED -> stringResource(R.string.translate_error_model_needed, langName)
                TranslateFailureReason.MODEL_DOWNLOAD_FAILED -> stringResource(R.string.translate_error_download_failed, langName)
                TranslateFailureReason.OFFLINE -> stringResource(R.string.translate_error_offline, langName)
                TranslateFailureReason.READER_ACTIVE -> stringResource(R.string.translate_error_reader_active)
                TranslateFailureReason.EMPTY_PAGE, TranslateFailureReason.ERROR -> stringResource(R.string.translate_error_generic)
            }
            Text(
                text = msg,
                style = LocalProstoTypography.current.bodySm,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
        }
        TabTranslationState.Idle -> {
            if (!isSupported) {
                Text(
                    text = stringResource(R.string.translate_error_unsupported_lang, selectedLangName),
                    style = LocalProstoTypography.current.bodySm,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun TranslateControlsCard(
    siteHost: String?,
    selectedLangName: String,
    isSiteBlocked: Boolean,
    isLangBlocked: Boolean,
    onToggleNeverSite: (String, Boolean) -> Unit,
    onToggleNeverLang: (Boolean) -> Unit,
    onOpenGoogleWeb: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!siteHost.isNullOrBlank()) {
                ProstoSwitchRow(
                    checked = isSiteBlocked,
                    onCheckedChange = { onToggleNeverSite(siteHost, it) },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.translate_never_this_site, siteHost),
                        style = LocalProstoTypography.current.bodyMd,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            ProstoSwitchRow(
                checked = isLangBlocked,
                onCheckedChange = onToggleNeverLang,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.translate_never_this_lang, selectedLangName),
                    style = LocalProstoTypography.current.bodyMd,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onOpenGoogleWeb)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("translate_google_service_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.translate_service_row_label),
                    style = LocalProstoTypography.current.bodyMd,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.translate_open_google_short),
                    style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TranslatePrimaryAction(
    tabState: TabTranslationState,
    isSupported: Boolean,
    onTranslate: () -> Unit,
    onShowOriginal: () -> Unit,
    onOpenGoogleWeb: () -> Unit,
) {
    when {
        tabState is TabTranslationState.Translated -> {
            Button(
                onClick = onShowOriginal,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("translate_show_original"),
            ) {
                Text(text = stringResource(R.string.translate_show_original))
            }
        }
        isSupported && tabState !is TabTranslationState.Downloading && tabState !is TabTranslationState.Translating -> {
            val labelRes =
                if (tabState is TabTranslationState.Failed && tabState.reason == TranslateFailureReason.MODEL_DOWNLOAD_REQUIRED) {
                    R.string.translate_download_and_translate
                } else {
                    R.string.translate_action_now
                }
            Button(
                onClick = onTranslate,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("translate_now_button"),
            ) {
                Text(text = stringResource(labelRes))
            }
        }
        tabState !is TabTranslationState.Downloading && tabState !is TabTranslationState.Translating -> {
            Button(
                onClick = onOpenGoogleWeb,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(R.string.translate_open_google_web))
            }
        }
    }
}
