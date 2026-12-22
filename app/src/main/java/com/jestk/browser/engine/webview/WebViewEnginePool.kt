package com.jestk.browser.engine.webview

import android.webkit.CookieManager
import android.webkit.WebStorage
import com.jestk.browser.engine.IncognitoProfile
import com.jestk.browser.engine.NestedWebView
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.core.BrowserClearDataFlag
import com.jestk.browser.engine.core.BrowserEnginePool
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabController
import com.jestk.browser.engine.onTrimMemory
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Adapter implementing [BrowserEnginePool] around the existing [WebViewPool]
 * with zero change to WebView lifecycle, memory trimming, or tab profiles.
 */
class WebViewEnginePool(
    val webViewPool: WebViewPool,
) : BrowserEnginePool {
    override val engineType: BrowserEngineType = BrowserEngineType.WEBVIEW
    override val loadedTabIds: StateFlow<Set<String>> = webViewPool.loadedTabIds

    private val controllers = ConcurrentHashMap<String, WebViewTabController>()
    private val cookieBridge = WebViewCookieBridge()
    val scriptBridge = WebViewPageScriptBridge(webViewPool)

    override fun getOrCreate(
        tabId: String,
        workspaceId: String?,
        isIncognito: Boolean,
    ): BrowserTabController {
        val profileName = if (isIncognito) IncognitoProfile.name else workspaceId
        val webView = webViewPool.getOrCreateWebView(
            tabId = tabId,
            context = null,
            profileName = profileName,
        ) as NestedWebView
        val existing = controllers[tabId]
        if (existing != null && existing.webView === webView) {
            return existing
        }
        return WebViewTabController(
            tabId = tabId,
            webView = webView,
            pool = webViewPool,
            isIncognito = isIncognito,
        ).also { controllers[tabId] = it }
    }

    override fun get(tabId: String): BrowserTabController? {
        val existing = controllers[tabId]
        val live = webViewPool.getWebView(tabId)
        if (existing != null && existing.webView === live) return existing
        if (live == null) {
            controllers.remove(tabId)
            return null
        }
        val nested = live as? NestedWebView ?: return null
        val isIncognito = IncognitoProfile.isIncognito(webViewPool.getProfileForTab(tabId))
        return WebViewTabController(tabId, nested, webViewPool, isIncognito)
            .also { controllers[tabId] = it }
    }

    override fun remove(tabId: String, keepState: Boolean) {
        controllers.remove(tabId)
        webViewPool.removeWebView(tabId, keepState = keepState)
    }

    override fun trimMemory(level: Int) {
        webViewPool.onTrimMemory(level)
    }

    override fun saveAllStates() {
        webViewPool.saveAllStates()
    }

    override fun clearAll() {
        controllers.clear()
        webViewPool.clearAll()
    }

    override suspend fun clearBrowsingData(flags: Set<BrowserClearDataFlag>) {
        if (BrowserClearDataFlag.COOKIES in flags) {
            cookieBridge.clearCookies(isIncognito = false)
            runCatching { CookieManager.getInstance().flush() }
        }
        if (BrowserClearDataFlag.SITE_STORAGE in flags) {
            runCatching { WebStorage.getInstance().deleteAllData() }
        }
        if (BrowserClearDataFlag.CACHE in flags) {
            controllers.values.firstOrNull()?.webView?.let { wv ->
                runCatching { wv.clearCache(true) }
            }
        }
    }
}
