package com.jestk.browser.ui.viewmodel.events

import androidx.compose.ui.geometry.Offset
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.domain.model.OverlayType
import com.jestk.browser.domain.model.ScreenType
import com.jestk.browser.ui.viewmodel.ActiveSheet
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.AddToHomeScreen
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.CloseActiveSheet
import com.jestk.browser.ui.viewmodel.CloseFindInPage
import com.jestk.browser.ui.viewmodel.CloseReaderOverlay
import com.jestk.browser.ui.viewmodel.CloseReaderSheet
import com.jestk.browser.ui.viewmodel.CloseZoomBanner
import com.jestk.browser.ui.viewmodel.NavigationCommand
import com.jestk.browser.ui.viewmodel.OpenFindInPage
import com.jestk.browser.ui.viewmodel.OpenReaderOverlay
import com.jestk.browser.ui.viewmodel.OpenReaderSheet
import com.jestk.browser.ui.viewmodel.OpenSettingsCategory
import com.jestk.browser.ui.viewmodel.OpenShieldSheet
import com.jestk.browser.ui.viewmodel.OpenTranslateSheet
import com.jestk.browser.ui.viewmodel.OpenZoomBanner
import com.jestk.browser.ui.viewmodel.webPageUrl
import com.jestk.browser.ui.viewmodel.OpenHistory
import com.jestk.browser.ui.viewmodel.OverlayUiEvent
import com.jestk.browser.ui.viewmodel.SearchCoordinator
import com.jestk.browser.ui.viewmodel.SetPageFullscreen
import com.jestk.browser.ui.viewmodel.SetPullPillVisible
import com.jestk.browser.ui.viewmodel.TabCoordinator
import com.jestk.browser.ui.viewmodel.TogglePageFullscreen
import com.jestk.browser.ui.viewmodel.UpdateReaderOverlay
import com.jestk.browser.ui.viewmodel.UpdateTabTranslationState

internal class OverlayEventHandler(
    private val tabCoordinator: TabCoordinator,
    private val searchCoordinator: SearchCoordinator,
    private val getCurrentState: () -> BrowserUiState,
    private val updateUiState: ((BrowserUiState) -> BrowserUiState) -> Unit,
    private val dispatch: (BrowserUiEvent) -> Unit,
    private val handleWebScroll: (Float, Int, Int) -> Unit,
    private val emitNavigation: (NavigationCommand) -> Unit,
) {
    fun handle(event: OverlayUiEvent) {
        when (event) {
            is OpenFindInPage -> {
                if (event.tabId != getCurrentState().activeTabId) tabCoordinator.activation.selectTab(event.tabId)
                updateUiState {
                    it.copy(
                        findInPageTabId = event.tabId,
                        activeOverlay = OverlayType.NONE,
                        isMenuExpanded = false,
                        activeSheet = ActiveSheet.None,
                        isZoomBannerVisible = false,
                    )
                }
            }

            // The dock may have been scrolled away by the search; it returns with the close.
            is CloseFindInPage -> updateUiState { it.copy(findInPageTabId = null, isBottomBarVisible = true) }

            is AddToHomeScreen -> {
                val state = getCurrentState()
                val tab = state.tabs.find { it.id == event.tabId } ?: return
                val url = state.webPageUrl(tab) ?: return
                emitNavigation(NavigationCommand.PinShortcut(url, tab.title, tab.faviconUrl))
            }

            is BrowserUiEvent.OpenOverlay -> {
                updateUiState {
                    it.copy(
                        activeOverlay = event.overlay,
                        isPageFullscreen = if (event.overlay != OverlayType.NONE) false else it.isPageFullscreen,
                        activeSheet = if (event.overlay != OverlayType.NONE) ActiveSheet.None else it.activeSheet,
                        isZoomBannerVisible = if (event.overlay != OverlayType.NONE) false else it.isZoomBannerVisible,
                    )
                }
            }

            is BrowserUiEvent.DismissOverlay -> {
                updateUiState {
                    if (it.activeScreen != ScreenType.NONE) {
                        it.copy(activeScreen = ScreenType.NONE, settingsInitialCategory = null)
                    } else {
                        it.copy(activeOverlay = OverlayType.NONE, isSearchHistoryExpanded = false)
                    }
                }
            }

            is BrowserUiEvent.OpenHome -> {
                updateUiState {
                    it.copy(
                        activeOverlay = OverlayType.HOME,
                        isPageFullscreen = false,
                        activeSheet = ActiveSheet.None,
                        isZoomBannerVisible = false,
                    )
                }
            }

            is OpenHistory -> {
                updateUiState {
                    it.copy(
                        activeScreen = ScreenType.NONE,
                        activeOverlay = OverlayType.SEARCH,
                        isPageFullscreen = false,
                        activeSheet = ActiveSheet.None,
                        isZoomBannerVisible = false,
                        searchQuery = "",
                        // The overlay starts empty, so a filtered list from before cannot page.
                        searchHistorySuggestions = emptyList(),
                        isSearchHistoryExpanded = true,
                        isHistoryFromMenu = true,
                        isLoadingMoreHistory = false,
                        hasMoreHistory = true,
                    )
                }
                searchCoordinator.updateHistorySuggestions("")
            }

            is BrowserUiEvent.OpenSearch -> {
                val current = getCurrentState()
                val isHome =
                    current.activeOverlay == OverlayType.HOME ||
                        current.currentUrl.isEmpty() ||
                        current.currentUrl == "about:blank"
                if (event.openInNewTab && !isHome) {
                    val existingHomeTab =
                        current.tabs.firstOrNull {
                            it.isHomeTab
                        }
                    if (existingHomeTab != null) {
                        tabCoordinator.activation.selectTab(existingHomeTab.id)
                        val prefill = event.prefilledUrl ?: ""
                        updateUiState {
                            it.copy(
                                activeOverlay = OverlayType.SEARCH,
                                isPageFullscreen = false,
                                activeSheet = ActiveSheet.None,
                                isZoomBannerVisible = false,
                                searchQuery = prefill,
                                isSearchHistoryExpanded = false,
                                isLoadingMoreHistory = false,
                                hasMoreHistory = true,
                            )
                        }
                        searchCoordinator.updateHistorySuggestions(prefill)
                    } else {
                        tabCoordinator.opening.openNewTabForSearch { searchCoordinator.updateHistorySuggestions("") }
                    }
                } else {
                    val prefill = event.prefilledUrl ?: if (isHome) "" else current.currentUrl
                    updateUiState {
                        it.copy(
                            activeOverlay = OverlayType.SEARCH,
                            isPageFullscreen = false,
                            activeSheet = ActiveSheet.None,
                            isZoomBannerVisible = false,
                            searchQuery = prefill,
                            isSearchHistoryExpanded = false,
                            isLoadingMoreHistory = false,
                            hasMoreHistory = true,
                        )
                    }
                    searchCoordinator.updateHistorySuggestions(prefill)
                }
            }

            is BrowserUiEvent.OpenTabGrid -> {
                updateUiState {
                    it.copy(
                        activeOverlay = OverlayType.TAB_GRID,
                        isPageFullscreen = false,
                        activeSheet = ActiveSheet.None,
                        isZoomBannerVisible = false,
                    )
                }
            }

            is BrowserUiEvent.OpenSettings -> {
                updateUiState {
                    it.copy(
                        activeScreen = ScreenType.SETTINGS,
                        activeOverlay = OverlayType.NONE,
                        settingsInitialCategory = null,
                        isPageFullscreen = false,
                        activeSheet = ActiveSheet.None,
                        isZoomBannerVisible = false,
                    )
                }
            }

            is OpenSettingsCategory -> {
                updateUiState {
                    it.copy(
                        activeScreen = ScreenType.SETTINGS,
                        activeOverlay = OverlayType.NONE,
                        settingsInitialCategory = event.category,
                        isPageFullscreen = false,
                        activeSheet = ActiveSheet.None,
                        isZoomBannerVisible = false,
                    )
                }
            }

            is UpdateTabTranslationState -> {
                updateUiState {
                    val next = it.tabTranslationStates.toMutableMap()
                    next[event.tabId] = event.state
                    it.copy(tabTranslationStates = next)
                }
            }

            is OpenReaderOverlay -> {
                val aiRunning = isAiWorkingNow()
                if (!aiRunning) {
                    updateUiState {
                        it.copy(
                            readerOverlayState = event.state,
                            isReaderSheetVisible = false,
                            activeSheet = ActiveSheet.None,
                            isZoomBannerVisible = false,
                            isPageFullscreen = false,
                        )
                    }
                }
            }

            is UpdateReaderOverlay -> {
                updateUiState {
                    val cur = it.readerOverlayState ?: return@updateUiState it
                    it.copy(
                        readerOverlayState = cur.copy(
                            theme = event.theme,
                            fontPercent = event.fontPercent,
                            fontFamily = event.fontFamily ?: cur.fontFamily,
                        ),
                    )
                }
            }

            is CloseReaderOverlay -> {
                updateUiState { it.copy(readerOverlayState = null, isReaderSheetVisible = false) }
            }

            is OpenReaderSheet -> {
                if (!isAiWorkingNow()) {
                    updateUiState { it.copy(isReaderSheetVisible = it.isReaderVisible) }
                }
            }

            is CloseReaderSheet -> {
                updateUiState { it.copy(isReaderSheetVisible = false) }
            }

            is OpenTranslateSheet -> {
                if (!isAiWorkingNow()) {
                    updateUiState { it.copy(activeSheet = ActiveSheet.Translate, isMenuExpanded = false) }
                }
            }

            is OpenShieldSheet -> {
                if (!isAiWorkingNow()) {
                    updateUiState { it.copy(activeSheet = ActiveSheet.Shield, isMenuExpanded = false) }
                }
            }

            is CloseActiveSheet -> {
                updateUiState { it.copy(activeSheet = ActiveSheet.None) }
            }

            is OpenZoomBanner -> {
                if (!isAiWorkingNow()) {
                    updateUiState { it.copy(isZoomBannerVisible = true, activeSheet = ActiveSheet.None, isMenuExpanded = false) }
                }
            }

            is CloseZoomBanner -> {
                updateUiState { it.copy(isZoomBannerVisible = false) }
            }

            is BrowserUiEvent.OpenDownloads -> {
                updateUiState {
                    it.copy(
                        activeScreen = ScreenType.DOWNLOADS,
                        activeOverlay = OverlayType.NONE,
                        isPageFullscreen = false,
                        activeSheet = ActiveSheet.None,
                        isZoomBannerVisible = false,
                    )
                }
            }

            is BrowserUiEvent.OpenFavorites -> {
                updateUiState {
                    it.copy(
                        activeScreen = ScreenType.FAVORITES,
                        activeOverlay = OverlayType.NONE,
                        isPageFullscreen = false,
                        activeSheet = ActiveSheet.None,
                        isZoomBannerVisible = false,
                        isMenuExpanded = false,
                    )
                }
            }

            is BrowserUiEvent.OpenPageActionsSheet -> {
                if (!isAiWorkingNow()) {
                    updateUiState { it.copy(activeSheet = ActiveSheet.PageActions, isMenuExpanded = false) }
                }
            }

            is BrowserUiEvent.ClosePageActionsSheet -> {
                updateUiState {
                    val next = if (it.activeSheet == ActiveSheet.PageActions || it.activeSheet == ActiveSheet.Translate || it.activeSheet == ActiveSheet.Shield) {
                        ActiveSheet.None
                    } else {
                        it.activeSheet
                    }
                    it.copy(activeSheet = next)
                }
            }

            is BrowserUiEvent.RequestExitApp -> {
                updateUiState { it.copy(activeSheet = ActiveSheet.None, isZoomBannerVisible = false, isMenuExpanded = false) }
                emitNavigation(NavigationCommand.ExitApp)
            }

            is BrowserUiEvent.OnWebScroll -> {
                handleWebScroll(event.deltaY, event.scrollY, event.viewportHeight)
            }

            is BrowserUiEvent.SetBottomBarVisibility -> {
                updateUiState { it.copy(isBottomBarVisible = event.visible) }
            }

            is BrowserUiEvent.ToggleMenu -> {
                val current = getCurrentState()
                val target = event.expanded ?: !current.isMenuExpanded
                updateUiState { it.copy(isMenuExpanded = target) }
            }

            is BrowserUiEvent.SetMenuExpanded -> {
                updateUiState { it.copy(isMenuExpanded = event.expanded) }
            }

            is TogglePageFullscreen -> {
                updateUiState {
                    val next = !it.isPageFullscreen
                    it.copy(
                        isPageFullscreen = next,
                        findInPageTabId = if (next) null else it.findInPageTabId,
                        isMenuExpanded = if (next) false else it.isMenuExpanded,
                    )
                }
            }

            is SetPageFullscreen -> {
                updateUiState {
                    it.copy(
                        isPageFullscreen = event.enabled,
                        findInPageTabId = if (event.enabled) null else it.findInPageTabId,
                        isMenuExpanded = if (event.enabled) false else it.isMenuExpanded,
                    )
                }
            }

            is SetPullPillVisible -> {
                if (getCurrentState().isPullPillVisible != event.visible) {
                    updateUiState { it.copy(isPullPillVisible = event.visible) }
                }
            }

            is BrowserUiEvent.ShowLinkContextMenu -> {
                val anchor =
                    if (event.anchorX != null && event.anchorY != null) {
                        Offset(event.anchorX, event.anchorY)
                    } else {
                        null
                    }
                updateUiState {
                    it.copy(
                        linkContextMenuUrl = event.url,
                        contextMenuAnchor = anchor,
                    )
                }
            }

            is BrowserUiEvent.DismissLinkContextMenu -> {
                updateUiState {
                    it.copy(
                        linkContextMenuUrl = null,
                        contextMenuAnchor = null,
                    )
                }
            }

            is BrowserUiEvent.ShowImageContextMenu -> {
                val anchor =
                    if (event.anchorX != null && event.anchorY != null) {
                        Offset(event.anchorX, event.anchorY)
                    } else {
                        null
                    }
                updateUiState {
                    it.copy(
                        selectedImageUrl = event.imageUrl,
                        imageContextMenuLinkUrl = event.linkUrl,
                        contextMenuAnchor = anchor,
                    )
                }
            }

            is BrowserUiEvent.DismissImageContextMenu -> {
                updateUiState {
                    it.copy(
                        selectedImageUrl = null,
                        imageContextMenuLinkUrl = null,
                        contextMenuAnchor = null,
                    )
                }
            }

            is BrowserUiEvent.CopyImageUrl -> {
                updateUiState {
                    it.copy(
                        selectedImageUrl = null,
                        imageContextMenuLinkUrl = null,
                        contextMenuAnchor = null,
                    )
                }
            }

            is BrowserUiEvent.DownloadImage -> {
                updateUiState {
                    it.copy(
                        selectedImageUrl = null,
                        imageContextMenuLinkUrl = null,
                        contextMenuAnchor = null,
                    )
                }
            }

            is BrowserUiEvent.PreviewImageInNewTab -> {
                updateUiState {
                    it.copy(
                        selectedImageUrl = null,
                        imageContextMenuLinkUrl = null,
                        contextMenuAnchor = null,
                    )
                }
                dispatch(BrowserUiEvent.OpenNewTab(event.imageUrl))
            }
        }
    }

    private fun isAiWorkingNow(): Boolean =
        AiConnectorStore.sessionState.value is AiSessionState.Working &&
            !AiRunPauseController.state.value.isPaused
}
