package com.jestk.browser.ui.overlays

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Root-level visibility state for the bottom Extensions strip.
 *
 * Keeping this outside `AddressBarShortcutButton` ensures the strip always mounts at
 * `Alignment.BottomCenter` of the screen root even when the user uses a top address bar.
 */
internal object QuickExtensionsPanelController {
    private val _isVisible = MutableStateFlow(false)
    val isVisible: StateFlow<Boolean> = _isVisible.asStateFlow()

    fun toggle() {
        _isVisible.value = !_isVisible.value
    }

    fun show() {
        _isVisible.value = true
    }

    fun dismiss() {
        _isVisible.value = false
    }
}
