package com.jestk.browser.engine.webview

import android.os.Bundle
import android.os.Parcel
import com.jestk.browser.engine.NestedWebView
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabController
import com.jestk.browser.engine.core.BrowserTabEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Adapter implementing [BrowserTabController] over an existing [NestedWebView]
 * with zero change to WebView behavior or client callback ordering.
 */
class WebViewTabController(
    override val tabId: String,
    val webView: NestedWebView,
    private val pool: WebViewPool,
    override val isIncognito: Boolean,
) : BrowserTabController {
    override val engineType: BrowserEngineType = BrowserEngineType.WEBVIEW

    private val _currentUrl = MutableStateFlow(webView.loadedUrl ?: webView.url)
    override val currentUrl: StateFlow<String?> = _currentUrl.asStateFlow()

    private val _canGoBack = MutableStateFlow(webView.canGoBack())
    override val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(webView.canGoForward())
    override val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private val _events = MutableSharedFlow<BrowserTabEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<BrowserTabEvent> = _events.asSharedFlow()

    /** Forwards a lifecycle or navigation event to engine-agnostic observers. */
    fun emitEvent(event: BrowserTabEvent) {
        when (event) {
            is BrowserTabEvent.PageStarted -> {
                _currentUrl.value = event.url
                _canGoBack.value = webView.canGoBack()
                _canGoForward.value = webView.canGoForward()
            }
            is BrowserTabEvent.PageFinished -> {
                _currentUrl.value = event.url
                _canGoBack.value = webView.canGoBack()
                _canGoForward.value = webView.canGoForward()
            }
            else -> syncNavigationFlags()
        }
        _events.tryEmit(event)
    }

    /** Refreshes URL and back/forward snapshots from the underlying [NestedWebView]. */
    fun syncNavigationFlags() {
        _currentUrl.value = webView.loadedUrl ?: webView.url
        _canGoBack.value = webView.canGoBack()
        _canGoForward.value = webView.canGoForward()
    }

    override fun loadUrl(url: String) {
        _currentUrl.value = url
        webView.loadUrl(url)
        syncNavigationFlags()
    }

    override fun reload() {
        webView.reload()
    }

    override fun stop() {
        webView.stopLoading()
    }

    override fun goBack(): Boolean {
        if (!webView.canGoBack()) return false
        webView.goBack()
        syncNavigationFlags()
        return true
    }

    override fun goForward(): Boolean {
        if (!webView.canGoForward()) return false
        webView.goForward()
        syncNavigationFlags()
        return true
    }

    override fun applyTheme(isDark: Boolean) {
        pool.updateThemeMode(isDark)
    }

    override fun setDesktopMode(enabled: Boolean) {
        // Phase 2.4 routes UI desktop toggles through PageDesktopOverrides + applyWebPrefs.
    }

    override fun setZoomPercent(percent: Int) {
        // Managed centrally by SiteZoomEngine / SiteZoomStore; wired per-tab in Phase 2.4.
    }

    override fun setTextZoomPercent(percent: Int) {
        val clamped = percent.coerceIn(50, 200)
        if (webView.settings.textZoom != clamped) {
            webView.settings.textZoom = clamped
        }
    }

    override fun setActive(active: Boolean) {
        if (active) {
            pool.onTabActivated(tabId)
            webView.onResume()
        } else {
            webView.onPause()
        }
    }

    override fun saveState(): ByteArray? {
        val bundle = Bundle()
        webView.saveState(bundle) ?: return null
        val parcel = Parcel.obtain()
        return try {
            bundle.writeToParcel(parcel, 0)
            parcel.marshall()
        } finally {
            parcel.recycle()
        }
    }

    override fun restoreState(state: ByteArray): Boolean {
        if (state.isEmpty()) return false
        val parcel = Parcel.obtain()
        return try {
            parcel.unmarshall(state, 0, state.size)
            parcel.setDataPosition(0)
            val bundle = Bundle.CREATOR.createFromParcel(parcel)
            bundle.classLoader = WebViewTabController::class.java.classLoader
            val restored = webView.restoreState(bundle) != null
            syncNavigationFlags()
            restored
        } catch (_: Throwable) {
            false
        } finally {
            parcel.recycle()
        }
    }

    override fun destroy() {
        pool.removeWebView(tabId, keepState = false)
    }

    override fun findAll(query: String) {
        webView.findAllAsync(query)
    }

    override fun findNext() {
        webView.findNext(true)
    }

    override fun findPrevious() {
        webView.findNext(false)
    }

    override fun clearFind() {
        webView.clearMatches()
    }

    override fun exitFullscreen() {
        webView.webChromeClient?.onHideCustomView()
    }

    override fun setKeepVisibleForAudio(enabled: Boolean) {
        webView.setKeepPageVisible(enabled, appInForeground = false)
    }
}
