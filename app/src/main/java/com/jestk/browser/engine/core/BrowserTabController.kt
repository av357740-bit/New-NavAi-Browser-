package com.jestk.browser.engine.core

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Engine-agnostic controller for a single browser tab.
 *
 * Pure Kotlin contract shared between Android WebView, Android GeckoView,
 * and future desktop engines (e.g., Gecko Desktop or WebView2 on Windows).
 */
interface BrowserTabController {
    val tabId: String
    val engineType: BrowserEngineType
    val isIncognito: Boolean
    val currentUrl: StateFlow<String?>
    val canGoBack: StateFlow<Boolean>
    val canGoForward: StateFlow<Boolean>
    val events: SharedFlow<BrowserTabEvent>

    fun loadUrl(url: String)
    fun reload()
    fun stop()
    fun goBack(): Boolean
    fun goForward(): Boolean

    fun applyTheme(isDark: Boolean)
    fun setDesktopMode(enabled: Boolean)
    fun setZoomPercent(percent: Int)
    fun setTextZoomPercent(percent: Int)

    fun setActive(active: Boolean)
    fun saveState(): ByteArray?
    fun restoreState(state: ByteArray): Boolean
    fun destroy()

    fun findAll(query: String)
    fun findNext()
    fun findPrevious()
    fun clearFind()

    fun exitFullscreen()
    fun setKeepVisibleForAudio(enabled: Boolean)
}
