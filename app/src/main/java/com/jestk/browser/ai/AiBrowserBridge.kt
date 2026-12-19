package com.jestk.browser.ai

import android.content.Context
import android.webkit.WebView
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.BrowserViewModel
import java.lang.ref.WeakReference

/**
 * Live host binding between the UI layer (BrowserViewModel + WebViewPool) and the
 * background WebSocket tool handlers. Uses WeakReference to avoid leaking Activity/ViewModel.
 */
object AiBrowserBridge {

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var viewModelRef: WeakReference<BrowserViewModel>? = null

    @Volatile
    private var webViewPoolRef: WeakReference<WebViewPool>? = null

    fun attach(context: Context, viewModel: BrowserViewModel, webViewPool: WebViewPool) {
        appContextRef = context.applicationContext
        viewModelRef = WeakReference(viewModel)
        webViewPoolRef = WeakReference(webViewPool)
    }

    fun detach(viewModel: BrowserViewModel) {
        if (viewModelRef?.get() === viewModel) {
            viewModelRef = null
            webViewPoolRef = null
        }
    }

    fun appContext(): Context? = appContextRef

    fun uiState(): BrowserUiState? = viewModelRef?.get()?.uiState?.value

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
        return state.activeTab ?: state.tabs.find { it.id == state.activeTabId }
    }

    fun webViewFor(tabId: String?): WebView? {
        val id = tabId ?: activeTab()?.id ?: return null
        return webViewPoolRef?.get()?.getWebView(id)
    }
}
