package com.navai.browser.desktop

import java.util.UUID

/** Single tab representation in the Windows desktop shell (W-PR #3). */
data class DesktopTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "about:home",
    val title: String = "New Tab",
    val isPinned: Boolean = false,
)

/** Keyboard shortcuts supported by the Windows `.exe` shell (`Ctrl+T/W/L/Tab/R`). */
enum class DesktopShortcut {
    NEW_TAB,
    CLOSE_ACTIVE_TAB,
    FOCUS_ADDRESS_BAR,
    NEXT_TAB,
    PREVIOUS_TAB,
    RELOAD_TAB,
    ;

    companion object {
        fun fromKeyChord(ctrlPressed: Boolean, shiftPressed: Boolean, key: String): DesktopShortcut? {
            if (!ctrlPressed) return null
            return when (key.trim().uppercase()) {
                "T" -> NEW_TAB
                "W" -> CLOSE_ACTIVE_TAB
                "L" -> FOCUS_ADDRESS_BAR
                "R" -> RELOAD_TAB
                "TAB" -> if (shiftPressed) PREVIOUS_TAB else NEXT_TAB
                else -> null
            }
        }
    }
}

/** System tray actions available when running on Windows desktop. */
enum class DesktopTrayAction {
    SHOW_WINDOW,
    NEW_TAB,
    QUIT,
}

/** Pure JVM state machine driving window tabs, address bar focus, shortcuts, and tray actions. */
data class DesktopShellState(
    val windowConfig: DesktopWindowConfig = DesktopBootstrap.defaultWindowConfig(),
    val tabs: List<DesktopTab> = listOf(DesktopTab(id = "tab-1")),
    val activeTabId: String = "tab-1",
    val addressBarFocused: Boolean = false,
    val reloadCounter: Int = 0,
) {
    val activeTab: DesktopTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    fun applyShortcut(shortcut: DesktopShortcut): DesktopShellState = when (shortcut) {
        DesktopShortcut.NEW_TAB -> {
            val next = DesktopTab(id = "tab-${tabs.size + 1}-${reloadCounter}")
            copy(tabs = tabs + next, activeTabId = next.id, addressBarFocused = true)
        }
        DesktopShortcut.CLOSE_ACTIVE_TAB -> {
            if (tabs.size <= 1) {
                val fresh = DesktopTab(id = "tab-1")
                copy(tabs = listOf(fresh), activeTabId = fresh.id, addressBarFocused = true)
            } else {
                val idx = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
                val remaining = tabs.filterNot { it.id == activeTabId }
                val nextActive = remaining[idx.coerceAtMost(remaining.lastIndex)].id
                copy(tabs = remaining, activeTabId = nextActive)
            }
        }
        DesktopShortcut.FOCUS_ADDRESS_BAR -> copy(addressBarFocused = true)
        DesktopShortcut.NEXT_TAB -> cycleTab(step = 1)
        DesktopShortcut.PREVIOUS_TAB -> cycleTab(step = -1)
        DesktopShortcut.RELOAD_TAB -> copy(reloadCounter = reloadCounter + 1)
    }

    fun navigateActiveTab(rawUrl: String): DesktopShellState {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return this
        val normalized = if (clean.contains("://") || clean.startsWith("about:")) clean else "https://$clean"
        return copy(
            tabs = tabs.map { tab -> if (tab.id == activeTabId) tab.copy(url = normalized, title = normalized) else tab },
            addressBarFocused = false,
        )
    }

    private fun cycleTab(step: Int): DesktopShellState {
        if (tabs.size <= 1) return this
        val current = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
        val next = (current + step + tabs.size) % tabs.size
        return copy(activeTabId = tabs[next].id)
    }
}
