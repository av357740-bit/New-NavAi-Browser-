package com.jestk.browser.ui.viewmodel.events

import com.google.common.truth.Truth.assertWithMessage
import com.jestk.browser.domain.model.OverlayType
import com.jestk.browser.domain.model.ScreenType
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.engine.FailedBackStep
import com.jestk.browser.engine.PageUnderneath
import com.jestk.browser.engine.reader.ReaderOverlayState
import com.jestk.browser.engine.reader.ReaderTheme
import com.jestk.browser.ui.viewmodel.ActiveSheet
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.HomeUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.CertificateError
import com.jestk.browser.ui.viewmodel.CloseActiveSheet
import com.jestk.browser.ui.viewmodel.CloseReaderOverlay
import com.jestk.browser.ui.viewmodel.CloseReaderSheet
import com.jestk.browser.ui.viewmodel.CloseZoomBanner
import com.jestk.browser.ui.viewmodel.SetPageFullscreen
import org.junit.Test

class ResolveBackPressTest {

    private data class Case(val name: String, val state: BrowserUiState, val expected: BackAction)

    private val oneTab = listOf(Tab(id = "a"))
    private val twoTabs = listOf(Tab(id = "a"), Tab(id = "b"))

    /** A single tab on a website with no web history and nothing open over it. */
    private val onWebsite = BrowserUiState(
        tabs = oneTab,
        activeTabId = "a",
        currentUrl = "https://example.com",
        activeOverlay = OverlayType.NONE,
    )

    private val overPage = mapOf("a" to CertificateError("https://bad.example", PageUnderneath("https://example.com", "")))
    private val onBlank = mapOf("a" to CertificateError("https://bad.example", pageUnderneath = null))
    private val backWithEarlier = mapOf("a" to overPage.getValue("a").copy(failedBackStep = FailedBackStep(pastIndex = 0)))
    private val backToOldest = mapOf("a" to overPage.getValue("a").copy(failedBackStep = FailedBackStep(pastIndex = null)))

    private val readerState = ReaderOverlayState(
        tabId = "a",
        pageUrl = "https://example.com",
        title = "Article",
        byline = null,
        siteName = null,
        contentHtml = "<p>Body</p>",
        theme = ReaderTheme.LIGHT,
        fontPercent = 110,
    )

    private val cases = listOf(
        Case(
            "clean player closes first",
            onWebsite.copy(cleanPlayerVideoId = "v", isMenuExpanded = true, canGoBack = true),
            BackAction.Dispatch(BrowserUiEvent.CloseCleanPlayer),
        ),
        Case(
            "reader sheet closes before reader overlay",
            onWebsite.copy(readerOverlayState = readerState, isReaderSheetVisible = true),
            BackAction.Dispatch(CloseReaderSheet),
        ),
        Case(
            "reader overlay closes before feedback/folder/translate/shield",
            onWebsite.copy(readerOverlayState = readerState, activeSheet = ActiveSheet.Translate),
            BackAction.Dispatch(CloseReaderOverlay),
        ),
        Case(
            "tutorial stories",
            onWebsite.copy(isTutorialVisible = true),
            BackAction.Dispatch(HomeUiEvent.CloseTutorial),
        ),
        Case(
            "feedback sheet",
            onWebsite.copy(activeSheet = ActiveSheet.Feedback),
            BackAction.Dispatch(BrowserUiEvent.CloseFeedbackSheet),
        ),
        Case(
            "folder sheet",
            onWebsite.copy(activeSheet = ActiveSheet.Folder),
            BackAction.Dispatch(BrowserUiEvent.DismissFolderSheet),
        ),
        Case(
            "translate sheet closes with CloseActiveSheet",
            onWebsite.copy(activeSheet = ActiveSheet.Translate, isZoomBannerVisible = true),
            BackAction.Dispatch(CloseActiveSheet),
        ),
        Case(
            "shield sheet closes with CloseActiveSheet",
            onWebsite.copy(activeSheet = ActiveSheet.Shield, isZoomBannerVisible = true),
            BackAction.Dispatch(CloseActiveSheet),
        ),
        Case(
            "search engine switcher edit popup",
            onWebsite.copy(isSearchEngineSwitcherEditExpanded = true),
            BackAction.CloseSearchEngineSwitcherEdit,
        ),
        Case(
            "add/edit search engine dialog",
            onWebsite.copy(showAddEditSearchEnginePrompt = true),
            BackAction.CloseAddEditSearchEnginePrompt,
        ),
        Case(
            "add favorite dialog",
            onWebsite.copy(showAddFavoritePrompt = true),
            BackAction.CloseAddFavoritePrompt,
        ),
        Case(
            "image context menu wins over link context menu",
            onWebsite.copy(selectedImageUrl = "https://example.com/a.png", linkContextMenuUrl = "https://x"),
            BackAction.CloseImageContextMenu,
        ),
        Case(
            "settings or downloads screen",
            onWebsite.copy(activeScreen = ScreenType.entries.first { it != ScreenType.NONE }),
            BackAction.CloseScreen,
        ),
        Case(
            "link context menu",
            onWebsite.copy(linkContextMenuUrl = "https://x"),
            BackAction.CloseLinkContextMenu,
        ),
        Case(
            "fullscreen video wins over the menu",
            onWebsite.copy(isFullscreenCustomView = true, isMenuExpanded = true),
            BackAction.Dispatch(BrowserUiEvent.ExitFullscreen),
        ),
        Case(
            "page fullscreen exits before menu and web history",
            onWebsite.copy(isPageFullscreen = true, isMenuExpanded = true, canGoBack = true),
            BackAction.Dispatch(SetPageFullscreen(false)),
        ),
        Case(
            "stale page fullscreen on Home does not swallow Back",
            onWebsite.copy(isPageFullscreen = true, activeOverlay = OverlayType.HOME),
            BackAction.ExitApp,
        ),
        Case(
            "stale page fullscreen under tab grid closes the overlay",
            onWebsite.copy(isPageFullscreen = true, activeOverlay = OverlayType.TAB_GRID),
            BackAction.CloseOverlay,
        ),
        Case(
            "expanded dock menu",
            onWebsite.copy(isMenuExpanded = true),
            BackAction.CollapseMenu,
        ),
        Case(
            "expanded search history wins over the search overlay",
            onWebsite.copy(isSearchHistoryExpanded = true, activeOverlay = OverlayType.entries.first { it != OverlayType.NONE && it != OverlayType.HOME }),
            BackAction.CollapseSearchHistory,
        ),
        Case(
            "dismissible overlay wins over web history",
            onWebsite.copy(activeOverlay = OverlayType.entries.first { it != OverlayType.NONE && it != OverlayType.HOME }, canGoBack = true),
            BackAction.CloseOverlay,
        ),
        Case(
            "web history",
            onWebsite.copy(canGoBack = true),
            BackAction.GoBack,
        ),
        Case(
            "link from another app returns to that app even with other tabs",
            onWebsite.copy(tabs = twoTabs, externalAppTabIds = setOf("a")),
            BackAction.ReturnToCallerApp("a"),
        ),
        Case(
            "several tabs: the active one closes",
            onWebsite.copy(tabs = twoTabs),
            BackAction.CloseTab("a"),
        ),
        Case(
            "only tab on a website becomes Home",
            onWebsite,
            BackAction.ResetToHome("a"),
        ),
        Case(
            "only tab already Home exits",
            onWebsite.copy(activeOverlay = OverlayType.HOME),
            BackAction.ExitApp,
        ),
        Case(
            "only tab blank exits",
            onWebsite.copy(currentUrl = "about:blank"),
            BackAction.ExitApp,
        ),
        Case(
            "no active tab does nothing",
            onWebsite.copy(activeTabId = null, tabs = twoTabs),
            BackAction.Nothing,
        ),
        Case(
            "overlays close before a certificate error screen",
            onWebsite.copy(certificateErrorsByTab = overPage, isMenuExpanded = true),
            BackAction.CollapseMenu,
        ),
        Case(
            "certificate error over a page is dismissed, not web history",
            onWebsite.copy(certificateErrorsByTab = overPage, canGoBack = true, tabs = twoTabs),
            BackAction.DismissCertificateError("a"),
        ),
        Case(
            "certificate error without a page ignores web history and closes the tab",
            onWebsite.copy(certificateErrorsByTab = onBlank, canGoBack = true, tabs = twoTabs),
            BackAction.CloseTab("a"),
        ),
        Case(
            "certificate error without a page in the only tab resets it to Home",
            onWebsite.copy(certificateErrorsByTab = onBlank),
            BackAction.ResetToHome("a"),
        ),
        Case(
            "certificate error without a page in an external app tab returns there",
            onWebsite.copy(certificateErrorsByTab = onBlank, externalAppTabIds = setOf("a")),
            BackAction.ReturnToCallerApp("a"),
        ),
        Case(
            "certificate error reached by Back skips the failed entry",
            onWebsite.copy(certificateErrorsByTab = backWithEarlier, tabs = twoTabs, externalAppTabIds = setOf("a")),
            BackAction.SkipFailedBackEntry("a", toIndex = 0),
        ),
        Case(
            "overlays close before a certificate error reached by Back",
            onWebsite.copy(certificateErrorsByTab = backWithEarlier, isMenuExpanded = true),
            BackAction.CollapseMenu,
        ),
        Case(
            "Back reached the oldest entry: return to the caller app",
            onWebsite.copy(certificateErrorsByTab = backToOldest, canGoBack = true, externalAppTabIds = setOf("a")),
            BackAction.ReturnToCallerApp("a"),
        ),
        Case(
            "Back reached the oldest entry: close the tab",
            onWebsite.copy(certificateErrorsByTab = backToOldest, canGoBack = true, tabs = twoTabs),
            BackAction.CloseTab("a"),
        ),
        Case(
            "Back reached the oldest entry: reset the only tab to Home",
            onWebsite.copy(certificateErrorsByTab = backToOldest, canGoBack = true),
            BackAction.ResetToHome("a"),
        ),
        Case(
            "Back reached the oldest entry: the only blank tab exits",
            onWebsite.copy(certificateErrorsByTab = backToOldest, currentUrl = "about:blank"),
            BackAction.ExitApp,
        ),
        Case(
            "another tab's certificate error changes nothing",
            onWebsite.copy(certificateErrorsByTab = mapOf("b" to overPage.getValue("a")), canGoBack = true),
            BackAction.GoBack,
        ),
        Case(
            "page actions sheet closes before zoom banner, dock menu, and web history",
            onWebsite.copy(activeSheet = ActiveSheet.PageActions, isZoomBannerVisible = true, isMenuExpanded = true, canGoBack = true),
            BackAction.Dispatch(BrowserUiEvent.ClosePageActionsSheet),
        ),
        Case(
            "zoom banner closes before dock menu and web history",
            onWebsite.copy(isZoomBannerVisible = true, isMenuExpanded = true, canGoBack = true),
            BackAction.Dispatch(CloseZoomBanner),
        ),
    )

    @Test
    fun resolveBackPress_followsTheLayerOrder() {
        for (case in cases) {
            assertWithMessage(case.name).that(resolveBackPress(case.state)).isEqualTo(case.expected)
        }
    }

    @Test
    fun resolveBackAction_matchesResolveBackPress() {
        val state = onWebsite.copy(activeSheet = ActiveSheet.PageActions, canGoBack = true)
        assertWithMessage("resolveBackAction delegates").that(resolveBackAction(state)).isEqualTo(resolveBackPress(state))
    }
}
