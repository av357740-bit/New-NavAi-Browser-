// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.views

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.height
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.domain.model.FavoriteItem
import com.jestk.browser.domain.model.ThemeMode
import com.jestk.browser.domain.model.Workspace
import com.jestk.browser.ui.theme.JestkBrowserTheme
import com.jestk.browser.ui.viewmodel.BrowserUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class HomeHeaderStateRestorationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeHeader_restoresWorkspaceTitleAfterStateRecreation() {
        val workspace = Workspace(id = "ws_1", name = "Work", color = 0xFF2196F3.toInt(), position = 0)
        val favorites = (1..12).map { i ->
            FavoriteItem(id = i.toLong(), title = "Site $i", url = "https://site$i.example", workspaceId = "ws_1")
        }
        val state = BrowserUiState(
            workspaces = listOf(workspace),
            activeWorkspaceId = "ws_1",
            favorites = favorites,
            isFavoritesExpanded = true,
        )
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            JestkBrowserTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(uiState = state, onEvent = {})
            }
        }
        composeRule.waitForIdle()
        val before = composeRule.onNodeWithTag("workspace_title").getBoundsInRoot()
        assertThat(before.height.value).isGreaterThan(0f)

        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        val after = composeRule.onNodeWithTag("workspace_title").getBoundsInRoot()
        assertThat(after.top.value).isWithin(1f).of(before.top.value)
        assertThat(after.height.value).isWithin(1f).of(before.height.value)
    }
}
