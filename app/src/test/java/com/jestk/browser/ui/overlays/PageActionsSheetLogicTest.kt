// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.domain.model.ScreenType
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.events.BackAction
import com.jestk.browser.ui.viewmodel.events.resolveBackAction
import org.junit.Test

class PageActionsSheetLogicTest {
    @Test
    fun clampTextZoom_respectsSupportedBounds() {
        assertThat(clampTextZoom(10)).isEqualTo(50)
        assertThat(clampTextZoom(100)).isEqualTo(100)
        assertThat(clampTextZoom(320)).isEqualTo(250)
    }

    @Test
    fun snapTextZoom_roundsToTenPercentSteps() {
        assertThat(snapTextZoom(104f)).isEqualTo(100)
        assertThat(snapTextZoom(106f)).isEqualTo(110)
        assertThat(snapTextZoom(40f)).isEqualTo(50)
        assertThat(snapTextZoom(260f)).isEqualTo(250)
    }

    @Test
    fun isAiCurrentlyWorking_onlyBlocksWhenWorkingAndNotPaused() {
        assertThat(isAiCurrentlyWorking(AiSessionState.Disconnected, isPaused = false)).isFalse()
        assertThat(isAiCurrentlyWorking(AiSessionState.ConnectedIdle, isPaused = false)).isFalse()
        assertThat(isAiCurrentlyWorking(AiSessionState.Working, isPaused = false)).isTrue()
        assertThat(isAiCurrentlyWorking(AiSessionState.Working, isPaused = true)).isFalse()
    }

    @Test
    fun favoritesScreen_clearsPageFullscreenAndClosesOnBack() {
        val state =
            BrowserUiState(
                tabs = listOf(Tab(id = "t1", url = "https://example.com")),
                activeTabId = "t1",
                currentUrl = "https://example.com",
                activeScreen = ScreenType.FAVORITES,
                isPageFullscreen = true,
            )
        assertThat(state.isFavoritesVisible).isTrue()
        assertThat(state.isPageFullscreenActive).isFalse()
        assertThat(resolveBackAction(state)).isEqualTo(BackAction.CloseScreen)
    }

    @Test
    fun pageActionsSheet_closesBeforeMenuAndWebBack() {
        val state =
            BrowserUiState(
                tabs = listOf(Tab(id = "t1", url = "https://example.com")),
                activeTabId = "t1",
                currentUrl = "https://example.com",
                isPageActionsSheetVisible = true,
                isMenuExpanded = true,
                canGoBack = true,
            )
        assertThat(resolveBackAction(state)).isEqualTo(BackAction.Dispatch(BrowserUiEvent.ClosePageActionsSheet))
    }
}
