package com.navai.browser.desktop

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DesktopShellStateTest {

    @Test
    fun `keyboard shortcut chord decoder maps Ctrl+T W L Tab Shift+Tab R`() {
        assertThat(DesktopShortcut.fromKeyChord(true, false, "t")).isEqualTo(DesktopShortcut.NEW_TAB)
        assertThat(DesktopShortcut.fromKeyChord(true, false, "W")).isEqualTo(DesktopShortcut.CLOSE_ACTIVE_TAB)
        assertThat(DesktopShortcut.fromKeyChord(true, false, "l")).isEqualTo(DesktopShortcut.FOCUS_ADDRESS_BAR)
        assertThat(DesktopShortcut.fromKeyChord(true, false, "Tab")).isEqualTo(DesktopShortcut.NEXT_TAB)
        assertThat(DesktopShortcut.fromKeyChord(true, true, "Tab")).isEqualTo(DesktopShortcut.PREVIOUS_TAB)
        assertThat(DesktopShortcut.fromKeyChord(true, false, "r")).isEqualTo(DesktopShortcut.RELOAD_TAB)
        assertThat(DesktopShortcut.fromKeyChord(false, false, "t")).isNull()
    }

    @Test
    fun `shell manages tab creation cycling closing focus and url navigation`() {
        var state = DesktopShellState()
        assertThat(state.tabs).hasSize(1)

        state = state.applyShortcut(DesktopShortcut.NEW_TAB)
        assertThat(state.tabs).hasSize(2)
        assertThat(state.addressBarFocused).isTrue()

        state = state.navigateActiveTab("example.com")
        assertThat(state.activeTab?.url).isEqualTo("https://example.com")
        assertThat(state.addressBarFocused).isFalse()

        val secondId = state.activeTabId
        state = state.applyShortcut(DesktopShortcut.NEXT_TAB)
        assertThat(state.activeTabId).isNotEqualTo(secondId)
        state = state.applyShortcut(DesktopShortcut.PREVIOUS_TAB)
        assertThat(state.activeTabId).isEqualTo(secondId)

        state = state.applyShortcut(DesktopShortcut.RELOAD_TAB)
        assertThat(state.reloadCounter).isEqualTo(1)

        state = state.applyShortcut(DesktopShortcut.CLOSE_ACTIVE_TAB)
        assertThat(state.tabs).hasSize(1)
        state = state.applyShortcut(DesktopShortcut.CLOSE_ACTIVE_TAB)
        assertThat(state.tabs).hasSize(1)
        assertThat(state.activeTab?.url).isEqualTo("about:home")
        assertThat(DesktopTrayAction.entries).containsExactly(
            DesktopTrayAction.SHOW_WINDOW,
            DesktopTrayAction.NEW_TAB,
            DesktopTrayAction.QUIT,
        )
    }
}
