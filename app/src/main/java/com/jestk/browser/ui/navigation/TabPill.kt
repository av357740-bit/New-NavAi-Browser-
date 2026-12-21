package com.jestk.browser.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.engine.PageDesktopOverrides
import com.jestk.browser.engine.webPrefsFor
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState

/** Title, address and domain of [tab] as the dock and the address bar show them. */
@Composable
internal fun tabDisplayInfo(
    tab: Tab,
    uiState: BrowserUiState,
): TabDisplayInfo {
    val isActive = tab.id == uiState.activeTabId
    return resolveTabDisplayInfo(
        tab = tab,
        isActive = isActive,
        isHome = tab.isHomeTab || (uiState.isHome && isActive),
        uiState = uiState,
        homeTitle = stringResource(R.string.tab_home_title),
        fallbackTitle = stringResource(R.string.app_name),
        certificateTitle = stringResource(R.string.certificate_error_title),
    )
}

/** What a tap on the active tab does: search with the page's address. */
internal fun openSearchFor(url: String): BrowserUiEvent =
    BrowserUiEvent.OpenSearch(prefilledUrl = url.takeIf { it.isNotBlank() && it != "about:blank" }, openInNewTab = false)

/** [ActiveTabPill] wired to [tab]: the dock's pill and the address bar are this one composable. */
@Composable
internal fun TabPill(
    tab: Tab,
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    isDark: Boolean,
    menuExpanded: Boolean,
    onMenuDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val displayInfo = tabDisplayInfo(tab, uiState)
    val isHome = tab.isHomeTab || (uiState.isHome && tab.id == uiState.activeTabId)
    val isAiEnabled by AiConnectorStore.isAiEnabled.collectAsState()
    val desktopOverrideVersion by PageDesktopOverrides.version.collectAsState()
    val effectiveTab = if (displayInfo.url != tab.url && displayInfo.url.isNotBlank()) tab.copy(url = displayInfo.url) else tab
    val isDesktopMode = if (desktopOverrideVersion >= 0) webPrefsFor(effectiveTab, uiState.workspaces, tab.workspaceId).desktopUa else false
    ActiveTabPill(
        title = displayInfo.title,
        domain = displayInfo.domain,
        url = displayInfo.url,
        faviconUrl = tab.faviconUrl,
        isHome = isHome,
        isIncognito = tab.isIncognito,
        isDark = isDark,
        isLoading = uiState.isLoading,
        loadingProgress = uiState.loadingProgress,
        isIndeterminate = uiState.isAwaitingResponse,
        isCertificateError = displayInfo.isCertificateError,
        showClose = uiState.settings.dockOptions.showCloseButton,
        isDesktopMode = isDesktopMode,
        onAiClick = if (isAiEnabled && !isHome) ({ AiConnectorStore.openSheet() }) else null,
        onOpenSearch = { onEvent(openSearchFor(displayInfo.url)) },
        onLongClick = onLongClick,
        onClose = { onEvent(BrowserUiEvent.CloseTab(tab.id)) },
        // Only built while the menu is open: it scans the favorites list.
        siteActions = if (menuExpanded) tabMenuSiteActions(tab, uiState, onEvent) else TabMenuSiteActions.None,
        onShare = { shareWebpageUrl(context, it) },
        modifier = modifier,
        menuExpanded = menuExpanded,
        onMenuDismiss = onMenuDismiss,
        isCompact = isCompact,
        folderId = tab.folderId,
        availableFolders = uiState.folders,
        onCreateFolder = { onEvent(BrowserUiEvent.OpenCreateFolderSheet(tab.id)) },
        onAddToFolder = { folderId -> onEvent(BrowserUiEvent.AddTabToFolder(tab.id, folderId)) },
        onRemoveFromFolder = { onEvent(BrowserUiEvent.RemoveTabFromFolder(tab.id)) },
        availableWorkspaces = uiState.workspaces.filter { it.id != tab.workspaceId },
        onMoveToWorkspace = { wsId -> onEvent(BrowserUiEvent.MoveTabToWorkspace(tab.id, wsId)) },
    )
}
