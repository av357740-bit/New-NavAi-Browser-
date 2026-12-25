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
import androidx.compose.runtime.remember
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
import com.jestk.browser.engine.DesktopModeExemptions
import com.jestk.browser.engine.NestedWebView
import com.jestk.browser.engine.PageDesktopOverrides
import com.jestk.browser.engine.desktopReloadTargetUrl
import com.jestk.browser.engine.normalizeRegistrableDomain
import com.jestk.browser.engine.SiteZoomStore
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.reader.ReaderOverlayState
import com.jestk.browser.engine.reader.ReaderResult
import com.jestk.browser.engine.translate.TabTranslationState
import com.jestk.browser.engine.translate.TranslateLanguages
import com.jestk.browser.engine.webPrefsFor
import com.jestk.browser.ui.navigation.resolveTabDisplayInfo
import com.jestk.browser.ui.navigation.shareWebpageUrl
import com.jestk.browser.ui.screens.SettingsCategory
import com.jestk.browser.ui.viewmodel.AddToHomeScreen
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.GoBackInTab
import com.jestk.browser.ui.viewmodel.OpenFindInPage
import com.jestk.browser.ui.viewmodel.OpenHistory
import com.jestk.browser.ui.viewmodel.OpenReaderOverlay
import com.jestk.browser.ui.viewmodel.OpenSettingsCategory
import com.jestk.browser.ui.viewmodel.OpenShieldSheet
import com.jestk.browser.ui.viewmodel.OpenTranslateSheet
import com.jestk.browser.ui.viewmodel.OpenZoomBanner
import com.jestk.browser.ui.viewmodel.ReloadTab
import com.jestk.browser.ui.viewmodel.SetDomainDesktopMode
import com.jestk.browser.ui.viewmodel.SetTabWebPrefs
import com.jestk.browser.ui.viewmodel.ToggleTabFavorite
import com.jestk.browser.ui.viewmodel.favoritablePageUrl
import com.jestk.browser.ui.viewmodel.favoriteOf
import com.jestk.browser.ui.viewmodel.isSiteAllowlisted
import com.jestk.browser.ui.viewmodel.webPageUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Host that keeps [PageActionsSheet] completely out of composition when hidden and
 * closes it immediately if AI automation starts actively working.
 */
@Composable
internal fun PageActionsSheetHost(
    uiState: BrowserUiState,
    webViewPool: WebViewPool,
    sheetScope: CoroutineScope,
    onSetDefaultBrowser: () -> Unit,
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
        sheetScope = sheetScope,
        onSetDefaultBrowser = onSetDefaultBrowser,
        onEvent = onEvent,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageActionsSheet(
    uiState: BrowserUiState,
    webViewPool: WebViewPool,
    sheetScope: CoroutineScope,
    onSetDefaultBrowser: () -> Unit,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isAiEnabled by AiConnectorStore.isAiEnabled.collectAsStateWithLifecycle()
    val favoritesFocusRequester = remember { FocusRequester() }

    val activeTab = uiState.activeTab
    val webUrl = activeTab?.let { uiState.webPageUrl(it) }
    val desktopUrl =
        activeTab?.let { (webViewPool.getWebView(it.id) as? NestedWebView)?.desktopReloadTargetUrl() }
            ?: webUrl
    val isHttpPage = webUrl != null
    val isIncognito = activeTab?.isIncognito == true
    val canFavorite = activeTab != null && uiState.favoritablePageUrl(activeTab) != null
    val isFavorite = activeTab != null && canFavorite && uiState.favoriteOf(activeTab) != null
    val desktopOverrideVersion by PageDesktopOverrides.version.collectAsStateWithLifecycle()
    val effectiveTab =
        if (activeTab != null && desktopUrl != null && desktopUrl != activeTab.url) activeTab.copy(url = desktopUrl) else activeTab
    val webPrefs =
        if (desktopOverrideVersion >= 0) {
            effectiveTab?.let { webPrefsFor(it, uiState.workspaces, it.workspaceId) }
        } else {
            null
        }
    val isDesktopExempt = isHttpPage && DesktopModeExemptions.isExempt(desktopUrl)
    val isDesktopSupported = remember(webViewPool) { webViewPool.isUserAgentMetadataSupported() }
    val desktopEnabled = isHttpPage && isDesktopSupported && !isDesktopExempt
    val desktopSubtitle =
        when {
            !isHttpPage -> null
            isDesktopExempt -> stringResource(R.string.page_actions_desktop_exempt)
            !isDesktopSupported -> stringResource(R.string.page_actions_desktop_unsupported)
            else -> null
        }

    val persistedZooms by SiteZoomStore.shared.persistedFlow.collectAsStateWithLifecycle()
    val incognitoZooms by SiteZoomStore.shared.incognitoFlow.collectAsStateWithLifecycle()
    val resolvedPageZoom = remember(webUrl, persistedZooms, incognitoZooms, uiState.settings.defaultPageZoomPercent, isIncognito) {
        SiteZoomStore.shared.resolveForUrl(
            urlOrHost = webUrl,
            isIncognito = isIncognito,
            globalDefaultOverride = uiState.settings.defaultPageZoomPercent,
        )
    }

    val (translateLabel, translateSubtitle) = rememberTranslateRowText(
        tabTxState = activeTab?.let { uiState.tabTranslationStates[it.id] } ?: TabTranslationState.Idle,
        targetLang = uiState.settings.translateTargetLang,
    )

    // Immediate first-frame shield state (no delayed flip).
    val isSiteAllowlisted =
        if (activeTab != null && webUrl != null) {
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
        runCatching { favoritesFocusRequester.requestFocus() }
    }

    val dismissWith = rememberSheetDismisser(
        scope = sheetScope,
        sheetState = sheetState,
        onClosed = { onEvent(BrowserUiEvent.ClosePageActionsSheet) },
    )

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
                    desktopEnabled = desktopEnabled,
                    desktopSubtitle = desktopSubtitle,
                    pageZoom = resolvedPageZoom,
                    textZoom = webPrefs?.textZoom ?: PAGE_ZOOM_DEFAULT,
                    translateLabel = translateLabel,
                    translateSubtitle = translateSubtitle,
                    showDefaultBrowserRow = shouldShowDefaultBrowserRow(uiState.isDefaultBrowser),
                    favoritesFocusRequester = favoritesFocusRequester,
                    onFavorites = { dismissWith { onEvent(BrowserUiEvent.OpenFavorites) } },
                    onHistory = { dismissWith { onEvent(OpenHistory) } },
                    onDownloads = { dismissWith { onEvent(BrowserUiEvent.OpenDownloads) } },
                    onWorkspaces = { dismissWith { onEvent(BrowserUiEvent.OpenWorkspacesOverview) } },
                    onExtensions = { dismissWith { onEvent(OpenSettingsCategory(SettingsCategory.EXTENSIONS)) } },
                    onSetDefaultBrowser = { dismissWith { onSetDefaultBrowser() } },
                    onSettings = { dismissWith { onEvent(BrowserUiEvent.OpenSettings) } },
                    onToggleShield = { if (activeTab != null && webUrl != null) dismissWith { onEvent(OpenShieldSheet) } },
                    onShare = { if (webUrl != null) dismissWith { shareWebpageUrl(context, webUrl) } },
                    onTranslateClick = { dismissWith { onEvent(OpenTranslateSheet) } },
                    onTranslateGear = { dismissWith { onEvent(OpenSettingsCategory(SettingsCategory.TRANSLATE)) } },
                    onReaderClick = {
                        dismissWith {
                            launchReaderExtraction(context, activeTab?.id, webUrl, webViewPool, uiState.settings, onEvent)
                        }
                    },
                    onReaderGear = { dismissWith { onEvent(OpenSettingsCategory(SettingsCategory.READER)) } },
                    onOpenZoomBanner = { dismissWith { onEvent(OpenZoomBanner) } },
                    onFindOnPage = { if (activeTab != null) dismissWith { onEvent(OpenFindInPage(activeTab.id)) } },
                    onToggleDesktopUa = {
                        if (activeTab != null && webPrefs != null && desktopEnabled) {
                            val nextDesktop = !webPrefs.desktopUa
                            val domain = normalizeRegistrableDomain(desktopUrl)
                            dismissWith {
                                if (!isIncognito && domain.isNotEmpty()) {
                                    onEvent(SetDomainDesktopMode(domain, nextDesktop))
                                }
                                onEvent(SetTabWebPrefs(activeTab.id, webPrefs.copy(desktopUa = nextDesktop)))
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
                        onToggleFavorite = { if (activeTab != null) dismissWith { onEvent(ToggleTabFavorite(activeTab.id)) } },
                        onExitApp = { dismissWith { onEvent(BrowserUiEvent.RequestExitApp) } },
                        onOpenAi = { dismissWith { AiConnectorStore.openSheet() } },
                        onRefreshOrStop = {
                            if (activeTab != null) {
                                dismissWith {
                                    onEvent(if (uiState.isLoading) BrowserUiEvent.StopLoading else ReloadTab(activeTab.id))
                                }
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
    desktopEnabled: Boolean,
    desktopSubtitle: String?,
    pageZoom: Int,
    textZoom: Int,
    translateLabel: String,
    translateSubtitle: String?,
    showDefaultBrowserRow: Boolean,
    favoritesFocusRequester: FocusRequester,
    onFavorites: () -> Unit,
    onHistory: () -> Unit,
    onDownloads: () -> Unit,
    onWorkspaces: () -> Unit,
    onExtensions: () -> Unit,
    onSetDefaultBrowser: () -> Unit,
    onSettings: () -> Unit,
    onToggleShield: () -> Unit,
    onShare: () -> Unit,
    onTranslateClick: () -> Unit,
    onTranslateGear: () -> Unit,
    onReaderClick: () -> Unit,
    onReaderGear: () -> Unit,
    onOpenZoomBanner: () -> Unit,
    onFindOnPage: () -> Unit,
    onToggleDesktopUa: () -> Unit,
    onAddToHomeScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageActionsTopCard(showDefaultBrowserRow, favoritesFocusRequester, onFavorites, onHistory, onDownloads, onWorkspaces, onExtensions, onSetDefaultBrowser, onSettings)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                PageActionsSiteRow(siteLabel, isHttpPage, isSiteAllowlisted, onToggleShield, onShare)
                PageActionsFeatureRows(
                    isHttpPage = isHttpPage,
                    isIncognito = isIncognito,
                    desktopUa = desktopUa,
                    desktopEnabled = desktopEnabled,
                    desktopSubtitle = desktopSubtitle,
                    pageZoom = pageZoom,
                    textZoom = textZoom,
                    translateLabel = translateLabel,
                    translateSubtitle = translateSubtitle,
                    zoomExpanded = false,
                    onToggleZoomExpanded = onOpenZoomBanner,
                    onPageZoomChange = {},
                    onTextZoomChange = {},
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

@Composable
private fun rememberTranslateRowText(
    tabTxState: TabTranslationState,
    targetLang: String,
): Pair<String, String?> {
    val targetLangName = TranslateLanguages.displayName(targetLang)
    val label = when (tabTxState) {
        is TabTranslationState.Translated -> stringResource(R.string.translate_show_original)
        is TabTranslationState.Downloading -> stringResource(R.string.translate_downloading_short, targetLangName)
        is TabTranslationState.Translating -> stringResource(R.string.translate_translating_short, targetLangName)
        else -> stringResource(R.string.page_actions_translate_to, targetLangName)
    }
    val subtitle = when (tabTxState) {
        is TabTranslationState.Translated -> stringResource(R.string.translate_badge_translated, TranslateLanguages.displayName(tabTxState.targetLang))
        is TabTranslationState.Failed -> stringResource(R.string.translate_badge_failed)
        else -> null
    }
    return label to subtitle
}

private fun launchReaderExtraction(
    context: android.content.Context,
    tabId: String?,
    pageUrl: String?,
    webViewPool: WebViewPool,
    settings: com.jestk.browser.domain.model.BrowserSettings,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val wv = tabId?.let { webViewPool.getWebView(it) }
    if (tabId == null || pageUrl == null || wv == null) {
        Toast.makeText(context, context.getString(R.string.reader_error_unavailable), Toast.LENGTH_SHORT).show()
        return
    }
    PageActionsEngines.ioScope().launch {
        when (val result = PageActionsEngines.reader(context).extractArticle(wv, pageUrl)) {
            is ReaderResult.Success -> {
                val art = result.article
                onEvent(
                    OpenReaderOverlay(
                        ReaderOverlayState(
                            tabId = tabId,
                            pageUrl = art.pageUrl,
                            title = art.title,
                            byline = art.byline,
                            siteName = art.siteName,
                            contentHtml = art.contentHtml,
                            theme = settings.readerTheme,
                            fontPercent = settings.readerFontPercent,
                            isForumMainOnly = art.isForumMainOnly,
                        ),
                    ),
                )
            }
            is ReaderResult.Failure -> {
                Toast.makeText(context, context.getString(readerFailureMessageRes(result.reason)), Toast.LENGTH_LONG).show()
            }
        }
    }
}
