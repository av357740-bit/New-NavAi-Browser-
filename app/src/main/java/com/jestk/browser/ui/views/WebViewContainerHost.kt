package com.jestk.browser.ui.views

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.runtime.State
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.jestk.browser.domain.model.BrowserTab
import com.jestk.browser.engine.JestkWebViewClient
import com.jestk.browser.engine.NestedWebView
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.profileNameFor
import com.jestk.browser.engine.webPrefsFor
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.ReloadTab
import com.jestk.browser.util.VibrationFeedback
import com.jestk.browser.util.findActivity

internal fun createSwipeRefreshHost(
    ctx: Context,
    tabId: String,
    targetUrl: String,
    currentTab: BrowserTab?,
    webViewPool: WebViewPool,
    isHome: Boolean,
    primaryColor: Int,
    surfaceColor: Int,
    vibration: VibrationFeedback,
    currentUiState: State<BrowserUiState>,
    currentOnEvent: State<(BrowserUiEvent) -> Unit>,
    currentActiveTabId: State<String>,
    configureWebView: (WebView, String, Context) -> Unit,
): SwipeRefreshLayout {
    webViewPool.isAdBlockerEnabled = { currentUiState.value.settings.isAdBlockerEnabled }
    webViewPool.isTrackingProtectionEnabled = { currentUiState.value.settings.isTrackingProtectionEnabled }
    webViewPool.isCleanPlayerEnabled = { currentUiState.value.settings.isCleanYouTubePlayerEnabled }
    val act = ctx.findActivity() ?: ctx
    val initialVisibility = if (isHome) View.INVISIBLE else View.VISIBLE
    val tabsContainer = FrameLayout(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        visibility = initialVisibility
    }

    val swipeRefresh = JestkSwipeRefreshLayout(ctx).apply {
        setColorSchemeColors(primaryColor)
        setProgressBackgroundColorSchemeColor(surfaceColor)
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        setOnPullRefreshListener {
            currentOnEvent.value(ReloadTab(currentActiveTabId.value))
        }
        onRefreshTriggerReached = {
            vibration.confirm()
        }
        setOnChildScrollUpCallback { _, _ ->
            val state = currentUiState.value
            val activeWv = webViewPool.getWebView(currentActiveTabId.value)
                ?: (tabsContainer.getChildAt(tabsContainer.childCount - 1) as? WebView)
            val nested = activeWv as? NestedWebView
            val isBlocked = state.isLoading ||
                state.isVideoPlaying ||
                state.isFullscreenCustomView ||
                state.fullscreenCustomView != null

            when {
                isBlocked -> true
                nested != null && !nested.isPullToRefreshEligible() -> true
                else -> activeWv?.canScrollVertically(-1) == true || (activeWv?.scrollY ?: 0) > 0
            }
        }
        addView(
            tabsContainer,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    val state = currentUiState.value
    val initialWorkspaceId = currentTab?.workspaceId ?: state.activeWorkspaceId
    val initialProfileName = profileNameFor(currentTab, state.workspaces, initialWorkspaceId)
    val initialWebPrefs = webPrefsFor(currentTab, state.workspaces, initialWorkspaceId)
    val initialWebView = webViewPool.getOrCreateWebView(tabId, act, initialProfileName, initialWebPrefs)
    (initialWebView.parent as? ViewGroup)?.removeView(initialWebView)
    configureWebView(initialWebView, tabId, act)
    tabsContainer.addView(
        initialWebView,
        ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        ),
    )
    initialWebView.visibility = initialVisibility
    initialWebView.safeResume()

    loadTabUrlIfUnloaded(
        tabId = tabId,
        targetUrl = targetUrl,
        webView = initialWebView,
        webViewPool = webViewPool,
        extractThemeIfMissing = currentTab?.themeColor == null,
    )

    return swipeRefresh
}

internal fun updateSwipeRefreshHost(
    swipeRefresh: SwipeRefreshLayout,
    tabId: String,
    targetUrl: String,
    webViewPool: WebViewPool,
    uiState: BrowserUiState,
    isHome: Boolean,
    primaryColor: Int,
    surfaceColor: Int,
    vibration: VibrationFeedback,
    configureWebView: (WebView, String, Context) -> Unit,
) {
    webViewPool.isAdBlockerEnabled = { uiState.settings.isAdBlockerEnabled }
    webViewPool.isTrackingProtectionEnabled = { uiState.settings.isTrackingProtectionEnabled }
    webViewPool.isCleanPlayerEnabled = { uiState.settings.isCleanYouTubePlayerEnabled }
    webViewPool.hiddenMedia.isEnabled = { uiState.settings.isBackgroundPlaybackEnabled }
    val isBlocked = uiState.isVideoPlaying ||
        uiState.isFullscreenCustomView ||
        uiState.fullscreenCustomView != null

    (swipeRefresh as? JestkSwipeRefreshLayout)?.syncWithPageLoading(uiState.isLoading)
    swipeRefresh.isEnabled = !isBlocked && !isHome && uiState.shownCertificateError == null

    swipeRefresh.setColorSchemeColors(primaryColor)
    swipeRefresh.setProgressBackgroundColorSchemeColor(surfaceColor)
    (swipeRefresh as? JestkSwipeRefreshLayout)?.onRefreshTriggerReached = { vibration.confirm() }

    swipeRefresh.applyPageCoverage(isPageCoveredByOverlay(uiState))
    val tabsContainer = (swipeRefresh as? JestkSwipeRefreshLayout)?.tabsContainer ?: return
    val targetVisibility = if (isHome) View.INVISIBLE else View.VISIBLE
    if (tabsContainer.visibility != targetVisibility) {
        tabsContainer.visibility = targetVisibility
    }
    val act = swipeRefresh.context.findActivity() ?: swipeRefresh.context
    val updateTab = uiState.tabs.find { it.id == tabId }
    val targetWorkspaceId = updateTab?.workspaceId ?: uiState.activeWorkspaceId
    val targetProfileName = profileNameFor(updateTab, uiState.workspaces, targetWorkspaceId)
    val targetWebPrefs = webPrefsFor(updateTab, uiState.workspaces, targetWorkspaceId)
    val targetWebView = webViewPool.getOrCreateWebView(tabId, act, targetProfileName, targetWebPrefs)

    // Hidden tabs are paused like DuckDuckGo's onTabHidden(), except one that plays audible
    // media while Background playback is on (PRO-524); the shown tab resumes.
    attachAndShowTabView(
        tabsContainer,
        targetWebView,
        isHome,
        configure = { configureWebView(targetWebView, tabId, act) },
        pause = { view ->
            val hidden = view as? WebView
            val hiddenTabId = hidden?.tag as? String
            if (hidden != null && hiddenTabId != null) {
                webViewPool.hiddenMedia.onTabHidden(hiddenTabId, hidden) { hidden.safePause() }
            } else {
                hidden?.safePause()
            }
        },
        resume = { view ->
            (view.tag as? String)?.let { webViewPool.hiddenMedia.onTabShown(it) }
            (view as? WebView)?.safeResume()
        },
    )

    val pooledWebViews = uiState.tabs.mapNotNull { webViewPool.getWebView(it.id) }.toSet()
    for (i in tabsContainer.childCount - 1 downTo 0) {
        val child = tabsContainer.getChildAt(i) as? WebView
        if (child != null && child !== targetWebView && !pooledWebViews.contains(child)) {
            tabsContainer.removeViewAt(i)
        }
    }

    loadTabUrlIfUnloaded(
        tabId = tabId,
        targetUrl = targetUrl,
        webView = targetWebView,
        webViewPool = webViewPool,
        extractThemeIfMissing = false,
    )
}

internal fun loadTabUrlIfUnloaded(
    tabId: String,
    targetUrl: String,
    webView: WebView,
    webViewPool: WebViewPool,
    extractThemeIfMissing: Boolean,
) {
    if (targetUrl.isBlank() || targetUrl == "about:blank") return
    val nestedLoadedUrl = (webView as? NestedWebView)?.loadedUrl
    val isUnloaded = nestedLoadedUrl.isNullOrEmpty() || nestedLoadedUrl == "about:blank"
    if (isUnloaded && (webView.url.isNullOrEmpty() || webView.url == "about:blank")) {
        if (!webViewPool.restoreSavedState(tabId, webView, targetUrl)) {
            webView.loadUrl(targetUrl)
        }
    } else if (extractThemeIfMissing) {
        (webView.webViewClient as? JestkWebViewClient)?.extractThemeColor(webView)
    }
}
