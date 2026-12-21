package com.jestk.browser.ui.views

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.runtime.State
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.engine.JestkWebViewClient
import com.jestk.browser.engine.NestedWebView
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.profileNameFor
import com.jestk.browser.engine.webPrefsFor
import com.jestk.browser.ui.viewmodel.ActiveSheet
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.util.VibrationFeedback
import com.jestk.browser.util.findActivity

internal fun isAiTouchLockActive(): Boolean =
    AiConnectorStore.sessionState.value is AiSessionState.Working &&
        !AiRunPauseController.state.value.isPaused

private fun isPullPillBlockedFor(uiState: BrowserUiState, isHome: Boolean): Boolean =
    isHome ||
        uiState.isVideoPlaying ||
        uiState.cleanPlayerVideoId != null ||
        uiState.isFullscreenCustomView ||
        uiState.fullscreenCustomView != null ||
        uiState.shownCertificateError != null ||
        uiState.isReaderVisible ||
        uiState.isReaderSheetVisible ||
        uiState.isZoomBannerVisible ||
        uiState.activeSheet != ActiveSheet.None ||
        isPageCoveredByOverlay(uiState) ||
        isAiTouchLockActive()

internal fun createSwipeRefreshHost(
    ctx: Context,
    tabId: String,
    targetUrl: String,
    currentTab: Tab?,
    webViewPool: WebViewPool,
    isHome: Boolean,
    primaryColor: Int,
    surfaceColor: Int,
    vibration: VibrationFeedback,
    currentUiState: State<BrowserUiState>,
    currentOnPillStateChanged: State<(PullPillState, Int) -> Unit>,
    currentOnPillAction: State<(PullPillAction) -> Unit>,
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
        installPullPillCallbacks(
            vibration = vibration,
            isBlocked = { isPullPillBlockedFor(currentUiState.value, currentUiState.value.isHome) },
            onStateChanged = { state, index -> currentOnPillStateChanged.value(state, index) },
            onAction = { action -> currentOnPillAction.value(action) },
        )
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
    isAiLocked: Boolean,
    onPillStateChanged: (PullPillState, Int) -> Unit,
    onPillAction: (PullPillAction) -> Unit,
    configureWebView: (WebView, String, Context) -> Unit,
) {
    webViewPool.isAdBlockerEnabled = { uiState.settings.isAdBlockerEnabled }
    webViewPool.isTrackingProtectionEnabled = { uiState.settings.isTrackingProtectionEnabled }
    webViewPool.isCleanPlayerEnabled = { uiState.settings.isCleanYouTubePlayerEnabled }
    webViewPool.hiddenMedia.isEnabled = { uiState.settings.isBackgroundPlaybackEnabled }
    val blocked = isPullPillBlockedFor(uiState, isHome) || isAiLocked

    (swipeRefresh as? JestkSwipeRefreshLayout)?.apply {
        syncWithPageLoading(uiState.isLoading)
        installPullPillCallbacks(
            vibration = vibration,
            isBlocked = { blocked || isAiTouchLockActive() },
            onStateChanged = onPillStateChanged,
            onAction = onPillAction,
        )
        if (blocked) resetPullPill()
    }
    swipeRefresh.isEnabled = !blocked

    swipeRefresh.setColorSchemeColors(primaryColor)
    swipeRefresh.setProgressBackgroundColorSchemeColor(surfaceColor)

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

private fun JestkSwipeRefreshLayout.installPullPillCallbacks(
    vibration: VibrationFeedback,
    isBlocked: () -> Boolean,
    onStateChanged: (PullPillState, Int) -> Unit,
    onAction: (PullPillAction) -> Unit,
) {
    setOnPullRefreshListener { }
    isPullBlocked = isBlocked
    onRefreshTriggerReached = { vibration.confirm() }
    onPillStateChanged = onStateChanged
    onPillAction = onAction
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
