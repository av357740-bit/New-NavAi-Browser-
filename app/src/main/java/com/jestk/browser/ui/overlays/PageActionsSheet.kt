// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.engine.SiteZoomStore
import com.jestk.browser.engine.SiteZoomSync
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.broadcastSiteZoom
import com.jestk.browser.engine.reader.ReaderOverlayState
import com.jestk.browser.engine.reader.ReaderResult
import com.jestk.browser.engine.translate.TabTranslationState
import com.jestk.browser.engine.translate.TranslateLanguages
import com.jestk.browser.engine.translate.TranslatePolicy
import com.jestk.browser.engine.webPrefsFor
import com.jestk.browser.ui.navigation.resolveTabDisplayInfo
import com.jestk.browser.ui.navigation.shareWebpageUrl
import com.jestk.browser.ui.screens.SettingsCategory
import com.jestk.browser.ui.viewmodel.AddToHomeScreen
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.EnableBlockingForSite
import com.jestk.browser.ui.viewmodel.GoBackInTab
import com.jestk.browser.ui.viewmodel.OpenDisableBlockingPrompt
import com.jestk.browser.ui.viewmodel.OpenFindInPage
import com.jestk.browser.ui.viewmodel.OpenHistory
import com.jestk.browser.ui.viewmodel.OpenReaderOverlay
import com.jestk.browser.ui.viewmodel.OpenSettingsCategory
import com.jestk.browser.ui.viewmodel.ReloadTab
import com.jestk.browser.ui.viewmodel.SetDomainDesktopMode
import com.jestk.browser.ui.viewmodel.SetTabWebPrefs
import com.jestk.browser.ui.viewmodel.SetTranslateTargetLang
import com.jestk.browser.ui.viewmodel.ToggleTabFavorite
import com.jestk.browser.ui.viewmodel.ToggleTranslateNeverLang
import com.jestk.browser.ui.viewmodel.ToggleTranslateNeverSite
import com.jestk.browser.ui.viewmodel.UpdateTabTranslationState
import com.jestk.browser.ui.viewmodel.favoritablePageUrl
import com.jestk.browser.ui.viewmodel.favoriteOf
import com.jestk.browser.ui.viewmodel.isSiteAllowlisted
import com.jestk.browser.ui.viewmodel.webPageUrl
import kotlinx.coroutines.launch

/**
 * Host that keeps [PageActionsSheet] completely out of composition when hidden and
 * closes it immediately if AI automation starts actively working.
 */
@Composable
internal fun PageActionsSheetHost(
    uiState: BrowserUiState,
    webViewPool: WebViewPool,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    val aiWorking = isAiCurrentlyWorking(sessionState, pauseState.isPaused)

    LaunchedEffect(uiState.isPageActionsSheetVisible, aiWorking) {
        if (uiState.isPageActionsSheetVisible && aiWorking) {
            onEvent(BrowserUiEvent.ClosePageActionsSheet)
        }
    }

    if (!uiState.isPageActionsSheetVisible || aiWorking) return

    PageActionsSheet(
        uiState = uiState,
        webViewPool = webViewPool,
        onEvent = onEvent,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageActionsSheet(
    uiState: BrowserUiState,
    webViewPool: WebViewPool,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isAiEnabled by AiConnectorStore.isAiEnabled.collectAsStateWithLifecycle()
    val favoritesFocusRequester = remember { FocusRequester() }
    var zoomExpanded by remember { mutableStateOf(false) }
    var showTranslateDialog by remember { mutableStateOf(false) }
    var secondaryReady by remember { mutableStateOf(false) }

    val activeTab = uiState.activeTab
    val webUrl = activeTab?.let { uiState.webPageUrl(it) }
    val normalizedHost = SiteZoomPolicy.normalizeHost(webUrl)
    val isHttpPage = webUrl != null
    val isIncognito = activeTab?.isIncognito == true
    val canFavorite = activeTab != null && uiState.favoritablePageUrl(activeTab) != null
    val isFavorite = activeTab != null && canFavorite && uiState.favoriteOf(activeTab) != null
    val webPrefs = activeTab?.let { webPrefsFor(it, uiState.workspaces, it.workspaceId) }

    val persistedZooms by SiteZoomStore.shared.persistedFlow.collectAsStateWithLifecycle()
    val incognitoZooms by SiteZoomStore.shared.incognitoFlow.collectAsStateWithLifecycle()
    val resolvedPageZoom = SiteZoomPolicy.resolvePercent(
        urlOrHost = webUrl,
        persistedMap = persistedZooms,
        incognitoMap = incognitoZooms,
        globalDefault = uiState.settings.defaultPageZoomPercent,
        isIncognito = isIncognito,
    )
    var localPageZoom by remember(activeTab?.id, webUrl, resolvedPageZoom) { mutableIntStateOf(resolvedPageZoom) }

    val tabTxState = activeTab?.let { uiState.tabTranslationStates[it.id] } ?: TabTranslationState.Idle
    val targetLang = uiState.settings.translateTargetLang
    val targetLangName = TranslateLanguages.displayName(targetLang)
    val translateLabel = when (tabTxState) {
        is TabTranslationState.Translated -> stringResource(R.string.translate_show_original)
        is TabTranslationState.Downloading -> stringResource(R.string.translate_downloading_short, targetLangName)
        is TabTranslationState.Translating -> stringResource(R.string.translate_translating_short, targetLangName)
        else -> stringResource(R.string.page_actions_translate_to, targetLangName)
    }
    val translateSubtitle = when (tabTxState) {
        is TabTranslationState.Translated -> stringResource(R.string.translate_badge_translated, TranslateLanguages.displayName(tabTxState.targetLang))
        is TabTranslationState.Failed -> stringResource(R.string.translate_badge_failed)
        else -> null
    }

    val isSiteAllowlisted =
        if (secondaryReady && activeTab != null && webUrl != null) {
            uiState.isSiteAllowlisted(webUrl, activeTab.workspaceId)
        } else {
            false
        }
    val homeTitle = stringResource(R.string.tab_home_title)
    val fallbackTitle = stringResource(R.string.app_name)
    val certificateTitle = stringResource(R.string.certificate_error_title)
    val siteLabel =
        if (activeTab != null) {
            val info = resolveTabDisplayInfo(activeTab, true, uiState.isHome, uiState, homeTitle, fallbackTitle, certificateTitle)
            info.domain.ifBlank { info.title }
        } else {
            homeTitle
        }
    val paneTitleText = stringResource(R.string.page_actions_sheet_pane_title)

    LaunchedEffect(Unit) {
        secondaryReady = true
        runCatching { favoritesFocusRequester.requestFocus() }
    }

    val dismissWith: (() -> Unit) -> Unit = { after ->
        scope.launch {
            runCatching { sheetState.hide() }
            onEvent(BrowserUiEvent.ClosePageActionsSheet)
            after()
        }
    }

    val runTranslate: (String, Boolean) -> Unit = { langCode, allowDownload ->
        val tabId = activeTab?.id
        val page = webUrl
        val wv = tabId?.let { webViewPool.getWebView(it) }
        if (tabId != null && page != null && wv != null) {
            PageActionsEngines.ioScope().launch {
                PageActionsEngines.translate(context).translateWebView(
                    webView = wv,
                    pageUrl = page,
                    targetLang = langCode,
                    allowModelDownload = allowDownload,
                    isReaderActive = uiState.isReaderVisible,
                    onState = { st -> onEvent(UpdateTabTranslationState(tabId, st)) },
                )
            }
        }
    }

    if (showTranslateDialog) {
        PageTranslateDialog(
            siteHost = normalizedHost,
            targetLang = targetLang,
            tabState = tabTxState,
            neverSites = uiState.settings.translateNeverSites,
            neverLangs = uiState.settings.translateNeverLangs,
            onSelectTargetLang = { onEvent(SetTranslateTargetLang(it)) },
            onTranslate = runTranslate,
            onShowOriginal = {
                val tabId = activeTab?.id
                val wv = tabId?.let { webViewPool.getWebView(it) }
                if (tabId != null && wv != null) {
                    PageActionsEngines.ioScope().launch {
                        PageActionsEngines.translate(context).restoreOriginal(wv)
                        onEvent(UpdateTabTranslationState(tabId, TabTranslationState.Idle))
                    }
                }
                showTranslateDialog = false
            },
            onOpenInGoogleTranslate = { langCode ->
                val page = webUrl
                showTranslateDialog = false
                if (page != null) {
                    val fallback = TranslatePolicy.buildGoogleTranslateFallbackUrl(page, langCode)
                    dismissWith { onEvent(BrowserUiEvent.LoadUrl(fallback)) }
                }
            },
            onToggleNeverSite = { host, never -> onEvent(ToggleTranslateNeverSite(host, never)) },
            onToggleNeverLang = { lang, never -> onEvent(ToggleTranslateNeverLang(lang, never)) },
            onDismiss = { showTranslateDialog = false },
        )
    }

    ModalBottomSheet(
        onDismissRequest = { onEvent(BrowserUiEvent.ClosePageActionsSheet) },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets.safeDrawing },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true, shouldDismissOnClickOutside = !uiState.isLoading),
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
        modifier = Modifier.semantics { paneTitle = paneTitleText }.testTag("page_actions_sheet"),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(horizontal = 16.dp).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PageActionsSheetBody(
                    siteLabel = siteLabel,
                    isHttpPage = isHttpPage,
                    isIncognito = isIncognito,
                    isSiteAllowlisted = isSiteAllowlisted,
                    desktopUa = webPrefs?.desktopUa == true,
                    pageZoom = localPageZoom,
                    textZoom = webPrefs?.textZoom ?: PAGE_ZOOM_DEFAULT,
                    translateLabel = translateLabel,
                    translateSubtitle = translateSubtitle,
                    zoomExpanded = zoomExpanded,
                    favoritesFocusRequester = favoritesFocusRequester,
                    onFavorites = { dismissWith { onEvent(BrowserUiEvent.OpenFavorites) } },
                    onHistory = { dismissWith { onEvent(OpenHistory) } },
                    onDownloads = { dismissWith { onEvent(BrowserUiEvent.OpenDownloads) } },
                    onWorkspaces = { dismissWith { onEvent(BrowserUiEvent.OpenWorkspacesOverview) } },
                    onSettings = { dismissWith { onEvent(BrowserUiEvent.OpenSettings) } },
                    onToggleShield = {
                        if (activeTab != null && webUrl != null) {
                            onEvent(
                                if (isSiteAllowlisted) EnableBlockingForSite(webUrl, activeTab.workspaceId)
                                else OpenDisableBlockingPrompt(webUrl, activeTab.workspaceId),
                            )
                        }
                    },
                    onShare = { if (webUrl != null) shareWebpageUrl(context, webUrl) },
                    onTranslateClick = { showTranslateDialog = true },
                    onTranslateGear = { dismissWith { onEvent(OpenSettingsCategory(SettingsCategory.TRANSLATE)) } },
                    onReaderClick = {
                        val tabId = activeTab?.id
                        val page = webUrl
                        val wv = tabId?.let { webViewPool.getWebView(it) }
                        if (tabId != null && page != null && wv != null) {
                            PageActionsEngines.ioScope().launch {
                                when (val result = PageActionsEngines.reader(context).extractArticle(wv, page)) {
                                    is ReaderResult.Success -> {
                                        val art = result.article
                                        dismissWith {
                                            onEvent(
                                                OpenReaderOverlay(
                                                    ReaderOverlayState(
                                                        tabId = tabId,
                                                        pageUrl = art.pageUrl,
                                                        title = art.title,
                                                        byline = art.byline,
                                                        siteName = art.siteName,
                                                        contentHtml = art.contentHtml,
                                                        theme = uiState.settings.readerTheme,
                                                        fontPercent = uiState.settings.readerFontPercent,
                                                        isForumMainOnly = art.isForumMainOnly,
                                                    ),
                                                ),
                                            )
                                        }
                                    }
                                    is ReaderResult.Failure -> {
                                        Toast.makeText(context, context.getString(readerFailureMessageRes(result.reason)), Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        } else {
                            Toast.makeText(context, context.getString(R.string.reader_error_unavailable), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onReaderGear = { dismissWith { onEvent(OpenSettingsCategory(SettingsCategory.READER)) } },
                    onToggleZoomExpanded = { zoomExpanded = !zoomExpanded },
                    onPageZoomChange = { newZoom ->
                        val snapped = SiteZoomPolicy.snapToStep(newZoom)
                        localPageZoom = snapped
                        val hostKey = normalizedHost
                        if (isIncognito) {
                            SiteZoomStore.shared.setIncognitoZoom(hostKey ?: webUrl, snapped)
                        } else if (hostKey != null) {
                            PageActionsEngines.ioScope().launch {
                                if (snapped == SiteZoomPolicy.DEFAULT_PERCENT) SiteZoomSync.removeHostZoom(hostKey)
                                else SiteZoomSync.setHostZoom(hostKey, snapped)
                            }
                        } else {
                            SiteZoomStore.shared.setGlobalDefault(snapped)
                        }
                        webViewPool.broadcastSiteZoom(activeTab?.id)
                    },
                    onTextZoomChange = { newZoom ->
                        if (activeTab != null && webPrefs != null) {
                            onEvent(SetTabWebPrefs(activeTab.id, webPrefs.copy(textZoom = clampTextZoom(newZoom))))
                        }
                    },
                    onFindOnPage = { if (activeTab != null) dismissWith { onEvent(OpenFindInPage(activeTab.id)) } },
                    onToggleDesktopUa = {
                        if (activeTab != null && webPrefs != null) {
                            val nextDesktop = !webPrefs.desktopUa
                            onEvent(SetTabWebPrefs(activeTab.id, webPrefs.copy(desktopUa = nextDesktop)))
                            if (!isIncognito && !normalizedHost.isNullOrEmpty()) {
                                onEvent(SetDomainDesktopMode(normalizedHost, nextDesktop))
                            }
                        }
                    },
                    onAddToHomeScreen = { if (activeTab != null) dismissWith { onEvent(AddToHomeScreen(activeTab.id)) } },
                    modifier = Modifier.weight(1f, fill = false),
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                ) {
                    PageActionsBottomToolbar(
                        canGoBack = uiState.canGoBack && activeTab != null,
                        isFavorite = isFavorite,
                        canFavorite = canFavorite,
                        isAiEnabled = isAiEnabled,
                        canOpenAi = isHttpPage && !isIncognito,
                        isLoading = uiState.isLoading,
                        isHttpPage = isHttpPage,
                        onBack = { if (activeTab != null) dismissWith { onEvent(GoBackInTab(activeTab.id)) } },
                        onToggleFavorite = { if (activeTab != null) onEvent(ToggleTabFavorite(activeTab.id)) },
                        onExitApp = { dismissWith { onEvent(BrowserUiEvent.RequestExitApp) } },
                        onOpenAi = { dismissWith { AiConnectorStore.openSheet() } },
                        onRefreshOrStop = {
                            if (activeTab != null) {
                                onEvent(if (uiState.isLoading) BrowserUiEvent.StopLoading else ReloadTab(activeTab.id))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PageActionsSheetBody(
    siteLabel: String,
    isHttpPage: Boolean,
    isIncognito: Boolean,
    isSiteAllowlisted: Boolean,
    desktopUa: Boolean,
    pageZoom: Int,
    textZoom: Int,
    translateLabel: String,
    translateSubtitle: String?,
    zoomExpanded: Boolean,
    favoritesFocusRequester: FocusRequester,
    onFavorites: () -> Unit,
    onHistory: () -> Unit,
    onDownloads: () -> Unit,
    onWorkspaces: () -> Unit,
    onSettings: () -> Unit,
    onToggleShield: () -> Unit,
    onShare: () -> Unit,
    onTranslateClick: () -> Unit,
    onTranslateGear: () -> Unit,
    onReaderClick: () -> Unit,
    onReaderGear: () -> Unit,
    onToggleZoomExpanded: () -> Unit,
    onPageZoomChange: (Int) -> Unit,
    onTextZoomChange: (Int) -> Unit,
    onFindOnPage: () -> Unit,
    onToggleDesktopUa: () -> Unit,
    onAddToHomeScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageActionsTopCard(favoritesFocusRequester, onFavorites, onHistory, onDownloads, onWorkspaces, onSettings)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                PageActionsSiteRow(siteLabel, isHttpPage, isSiteAllowlisted, onToggleShield, onShare)
                PageActionsFeatureRows(
                    isHttpPage = isHttpPage,
                    isIncognito = isIncognito,
                    desktopUa = desktopUa,
                    pageZoom = pageZoom,
                    textZoom = textZoom,
                    translateLabel = translateLabel,
                    translateSubtitle = translateSubtitle,
                    zoomExpanded = zoomExpanded,
                    onToggleZoomExpanded = onToggleZoomExpanded,
                    onPageZoomChange = onPageZoomChange,
                    onTextZoomChange = onTextZoomChange,
                    onTranslateClick = onTranslateClick,
                    onTranslateGear = onTranslateGear,
                    onReaderClick = onReaderClick,
                    onReaderGear = onReaderGear,
                    onFindOnPage = onFindOnPage,
                    onToggleDesktopUa = onToggleDesktopUa,
                    onAddToHomeScreen = onAddToHomeScreen,
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}
