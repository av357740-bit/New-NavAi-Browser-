package com.jestk.browser.ai

import android.content.Context
import android.webkit.WebView
import com.jestk.browser.JestkApplication
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.gecko.GeckoSessionPool
import com.jestk.browser.engine.gecko.GeckoTabController
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.BrowserViewModel
import java.lang.ref.WeakReference

/**
 * Live host binding between the UI layer (BrowserViewModel + WebViewPool + GeckoSessionPool)
 * and the background WebSocket tool handlers. Uses WeakReferences to avoid leaking Activity/ViewModel
 * while remaining attached across transient recompositions and background app switches.
 */
object AiBrowserBridge {

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var viewModelRef: WeakReference<BrowserViewModel>? = null

    @Volatile
    private var webViewPoolRef: WeakReference<WebViewPool>? = null

    @Volatile
    private var geckoPoolRef: WeakReference<GeckoSessionPool>? = null

    fun attach(
        context: Context,
        viewModel: BrowserViewModel,
        webViewPool: WebViewPool,
        geckoSessionPool: GeckoSessionPool? = null,
    ) {
        appContextRef = context.applicationContext
        viewModelRef = WeakReference(viewModel)
        webViewPoolRef = WeakReference(webViewPool)
        if (geckoSessionPool != null) {
            geckoPoolRef = WeakReference(geckoSessionPool)
        } else {
            (context.applicationContext as? JestkApplication)?.container?.geckoSessionPool?.let {
                geckoPoolRef = WeakReference(it)
            }
        }
        AiConnectorStore.onBrowserAttached(context.applicationContext)
    }

    fun attachGeckoPool(pool: GeckoSessionPool) {
        geckoPoolRef = WeakReference(pool)
    }

    /** Clears references only when the matching finishing ViewModel is genuinely shutting down. */
    fun detach(viewModel: BrowserViewModel) {
        if (viewModelRef?.get() === viewModel) {
            viewModelRef = null
            webViewPoolRef = null
            geckoPoolRef = null
            AiConnectorStore.onBrowserDetached()
        }
    }

    fun appContext(): Context? = appContextRef

    fun uiState(): BrowserUiState? = viewModelRef?.get()?.uiState?.value

    fun isAttached(): Boolean = viewModelRef?.get() != null

    fun dispatchEvent(event: BrowserUiEvent): Boolean {
        val vm = viewModelRef?.get() ?: return false
        vm.onEvent(event)
        return true
    }

    fun allTabs(): List<Tab> {
        val state = uiState() ?: return emptyList()
        return if (state.allTabs.isNotEmpty()) state.allTabs else state.tabs
    }

    fun activeTab(): Tab? {
        val state = uiState() ?: return null
        return state.activeTab
            ?: state.tabs.find { it.id == state.activeTabId }
            ?: state.allTabs.find { it.id == state.activeTabId }
    }

    fun webViewFor(tabId: String?): WebView? {
        val id = tabId ?: activeTab()?.id ?: return null
        return webViewPoolRef?.get()?.getWebView(id)
    }

    fun geckoPool(): GeckoSessionPool? {
        geckoPoolRef?.get()?.let { return it }
        val resolved = (appContextRef as? JestkApplication)?.container?.geckoSessionPool ?: return null
        geckoPoolRef = WeakReference(resolved)
        return resolved
    }

    fun geckoControllerFor(tabId: String?): GeckoTabController? {
        val id = tabId ?: activeTab()?.id ?: return null
        return geckoPool()?.getGeckoController(id)
    }

    /** Ensures a live GeckoView controller exists for [tab] when GeckoView is the active engine. */
    fun ensureGeckoController(tab: Tab): GeckoTabController? {
        val existing = geckoControllerFor(tab.id)
        if (existing != null) return existing
        if (BrowserEngineType.DEFAULT != BrowserEngineType.GECKOVIEW) return null
        return runCatching {
            geckoPool()?.getOrCreate(
                tabId = tab.id,
                workspaceId = tab.workspaceId,
                isIncognito = tab.isIncognito,
            ) as? GeckoTabController
        }.getOrNull()
    }

    fun engineNameFor(tabId: String?): String = when {
        webViewFor(tabId) != null -> "webview"
        geckoControllerFor(tabId) != null -> "geckoview"
        BrowserEngineType.DEFAULT == BrowserEngineType.GECKOVIEW -> "geckoview"
        else -> "webview"
    }

    fun activeEngineName(): String = when {
        !isAttached() -> "none"
        else -> engineNameFor(activeTab()?.id)
    }

    fun tabCount(): Int = allTabs().size
}
