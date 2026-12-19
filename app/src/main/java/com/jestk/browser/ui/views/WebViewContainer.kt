package com.jestk.browser.ui.views

import android.content.Context
import android.content.MutableContextWrapper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.jestk.browser.engine.JestkWebViewClient
import com.jestk.browser.engine.NestedWebView
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.profileNameFor
import com.jestk.browser.engine.warmUp
import com.jestk.browser.engine.webPrefsFor
import com.jestk.browser.ui.components.SnapshotImage
import com.jestk.browser.ui.theme.DynamicBarColors
import com.jestk.browser.ui.theme.LocalIsDarkTheme
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.FirstPaintPlaceholder
import com.jestk.browser.ui.viewmodel.ReloadTab
import com.jestk.browser.util.LocalVibrationFeedback
import com.jestk.browser.util.findActivity

/**
 * Hosts the WebView of one tab.
 *
 * The body is deliberately split into small pieces: as a single function the generated JVM
 * method exceeded the 64 KB limit and the Kotlin back-end crashed with
 * "Couldn't transform method node". Keep every piece small when editing.
 */
@Composable
fun WebViewContainer(
    tabId: String,
    webViewPool: WebViewPool,
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    shouldInterceptForCleanPlayer: (String) -> Boolean = { false },
    liveUiState: (() -> BrowserUiState)? = null,
) {
    val isDark = LocalIsDarkTheme.current
    val vibration = LocalVibrationFeedback.current
    val currentUiState by rememberUpdatedState(uiState)
    val currentOnEvent by rememberUpdatedState(onEvent)
    val currentTab = remember(tabId, uiState.tabs) { uiState.tabs.find { it.id == tabId } }
    val targetUrl = currentTab?.url ?: (if (uiState.activeTabId == tabId) uiState.currentUrl else "")

    val scope = rememberCoroutineScope()
    val primaryColor = MaterialTheme.colorScheme.primary.toArgb()
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()

    val viewportPadding = rememberPageViewportPadding(uiState)
    HoldPageStill(viewportPadding.top) { webViewPool.getWebView(tabId) as? NestedWebView }
    RevealFocusedFieldAboveKeyboard(viewportPadding.bottom) { webViewPool.getWebView(tabId) }

    val context = LocalContext.current
    // After the first frame: spawn the renderer and prepare a spare WebView for the next tab.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        val activity = context.findActivity() ?: return@LaunchedEffect
        val workspaceId = currentTab?.workspaceId ?: currentUiState.activeWorkspaceId
        val profileName = profileNameFor(currentTab, currentUiState.workspaces, workspaceId)
        webViewPool.warmUp(activity, profileName)
    }

    val currentIsDark by rememberUpdatedState(isDark)
    val currentShouldInterceptForCleanPlayer by rememberUpdatedState(shouldInterceptForCleanPlayer)
    val clientDeps = remember(webViewPool) {
        WebViewClientDeps(
            webViewPool = webViewPool,
            // WebView callbacks run on other threads right after an event: they must read the
            // ViewModel's live state, not the last composed one (Proceed on a block page updates
            // the allowance and loads the URL in the same call).
            uiState = { liveUiState?.invoke() ?: currentUiState },
            onEvent = { currentOnEvent(it) },
            isDark = { currentIsDark },
            shouldInterceptForCleanPlayer = { currentShouldInterceptForCleanPlayer(it) },
            scope = scope,
        )
    }

    val configureWebView = remember(webViewPool) {
        webViewConfigurer(webViewPool, clientDeps, currentOnEvent)
    }

    val isHome = uiState.isHome
    val isHomeOrNeutral = isHome || uiState.isSettingsVisible || uiState.isDownloadsVisible ||
        uiState.shownCertificateError != null

    val resolvedColors = DynamicBarColors.resolve(
        isDark = isDark,
        isHomeOrNeutralScreen = isHomeOrNeutral,
        topThemeColor = uiState.activeTopThemeColor ?: currentTab?.topThemeColor,
        bottomThemeColor = uiState.activeBottomThemeColor ?: currentTab?.bottomThemeColor,
        defaultBg = MaterialTheme.colorScheme.surface,
    )

    val animatedTopBg by animateColorAsState(
        targetValue = resolvedColors.statusBarColor,
        animationSpec = tween(durationMillis = 350),
        label = "WebViewContainerTopBg",
    )
    val animatedBottomBg by animateColorAsState(
        targetValue = resolvedColors.underDockColor,
        animationSpec = tween(durationMillis = 350),
        label = "WebViewContainerBottomBg",
    )

    val contentModifier = pageViewportModifier(viewportPadding)
    val siteBackgroundBrush = remember(animatedTopBg, animatedBottomBg) {
        Brush.verticalGradient(
            0.0f to animatedTopBg,
            0.5f to animatedTopBg,
            0.5f to animatedBottomBg,
            1.0f to animatedBottomBg,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(siteBackgroundBrush),
    ) {
        Box(modifier = contentModifier) {
            PageWebViewHost(
                tabId = tabId,
                webViewPool = webViewPool,
                uiState = uiState,
                targetUrl = targetUrl,
                isHome = isHome,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor,
                configureWebView = configureWebView,
                stateProvider = { currentUiState },
                onEvent = { currentOnEvent(it) },
                onConfirmVibration = { vibration.confirm() },
            )
            FirstPaintSnapshotOverlay(
                visible = !isHome && uiState.activeTabId == tabId &&
                    uiState.firstPaintPlaceholder == FirstPaintPlaceholder.SNAPSHOT,
                snapshotPath = currentTab?.snapshotPath,
            )
        }
    }
}

/**
 * Wires a freshly created WebView: context rebinding, long-press menu, scroll events and the
 * client binder. Kept out of the composable body so the generated method stays small.
 */
private fun webViewConfigurer(
    webViewPool: WebViewPool,
    clientDeps: WebViewClientDeps,
    onEvent: (BrowserUiEvent) -> Unit,
): (WebView, String, Context) -> Unit = { wv, forTabId, act ->
    (wv.context as? MutableContextWrapper)?.baseContext = act
    wv.isFocusable = true
    wv.isFocusableInTouchMode = true
    wv.installLongClickContextMenu { onEvent(it) }

    wv.setOnScrollChangeListener { v, _, scrollY, _, oldScrollY ->
        val dy = scrollY - oldScrollY
        if ((v as? NestedWebView)?.isUnaskedScroll(dy) == true) return@setOnScrollChangeListener
        val viewportHeight = if (v.height > 0) v.height else v.resources.displayMetrics.heightPixels
        val scrollThreshold = viewportHeight / 2
        val crossedThreshold = (oldScrollY > scrollThreshold && scrollY <= scrollThreshold) ||
            (oldScrollY <= scrollThreshold && scrollY > scrollThreshold)
        if (kotlin.math.abs(dy) > 8 || scrollY <= 0 || crossedThreshold) {
            onEvent(
                BrowserUiEvent.OnWebScroll(
                    deltaY = dy.toFloat(),
                    scrollY = scrollY,
                    viewportHeight = viewportHeight,
                ),
            )
        }
    }

    if (wv.tag != forTabId || wv.webChromeClient == null) {
        bindWebViewClients(wv, forTabId, clientDeps)
    }
}

/** The pull-to-refresh host that owns the tab's WebView. */
@Composable
private fun PageWebViewHost(
    tabId: String,
    webViewPool: WebViewPool,
    uiState: BrowserUiState,
    targetUrl: String,
    isHome: Boolean,
    primaryColor: Int,
    surfaceColor: Int,
    configureWebView: (WebView, String, Context) -> Unit,
    stateProvider: () -> BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    onConfirmVibration: () -> Unit,
) {
    AndroidView<SwipeRefreshLayout>(
        factory = { ctx ->
            createPageSwipeRefresh(
                ctx = ctx,
                tabId = tabId,
                webViewPool = webViewPool,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor,
                isHome = isHome,
                targetUrl = targetUrl,
                configureWebView = configureWebView,
                stateProvider = stateProvider,
                onEvent = onEvent,
                onConfirmVibration = onConfirmVibration,
            )
        },
        update = { swipeRefresh ->
            updatePageSwipeRefresh(
                swipeRefresh = swipeRefresh,
                uiState = uiState,
                tabId = tabId,
                webViewPool = webViewPool,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor,
                isHome = isHome,
                targetUrl = targetUrl,
                configureWebView = configureWebView,
                onConfirmVibration = onConfirmVibration,
            )
        },
        onReset = { swipeRefresh ->
            (swipeRefresh as? JestkSwipeRefreshLayout)?.onRefreshTriggerReached = null
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Last-frame snapshot that covers the viewport until Chromium paints again. */
@Composable
private fun FirstPaintSnapshotOverlay(visible: Boolean, snapshotPath: String?) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(durationMillis = 150)),
        modifier = Modifier.fillMaxSize(),
    ) {
        SnapshotImage(
            path = snapshotPath,
            contentDescription = null,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        ) {}
    }
}

/**
 * Builds the pull-to-refresh container and attaches the tab's first WebView.
 * Plain function (not a composable) so the generated bytecode stays well under the JVM limit.
 */
private fun createPageSwipeRefresh(
    ctx: Context,
    tabId: String,
    webViewPool: WebViewPool,
    primaryColor: Int,
    surfaceColor: Int,
    isHome: Boolean,
    targetUrl: String,
    configureWebView: (WebView, String, Context) -> Unit,
    stateProvider: () -> BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    onConfirmVibration: () -> Unit,
): SwipeRefreshLayout {
    webViewPool.isAdBlockerEnabled = { stateProvider().settings.isAdBlockerEnabled }
    webViewPool.isTrackingProtectionEnabled = { stateProvider().settings.isTrackingProtectionEnabled }
    webViewPool.isCleanPlayerEnabled = { stateProvider().settings.isCleanYouTubePlayerEnabled }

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
        setOnPullRefreshListener { onEvent(ReloadTab(tabId)) }
        onRefreshTriggerReached = { onConfirmVibration() }
        setOnChildScrollUpCallback { _, _ ->
            canChildScrollUp(webViewPool, tabId, tabsContainer, stateProvider())
        }
        addView(
            tabsContainer,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    val state = stateProvider()
    val currentTab = state.tabs.find { it.id == tabId }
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

    loadTargetUrlIfNeeded(webViewPool, tabId, initialWebView, targetUrl, currentTab?.themeColor)
    return swipeRefresh
}

/** Mirrors the composed state onto the container and keeps exactly one WebView attached. */
private fun updatePageSwipeRefresh(
    swipeRefresh: SwipeRefreshLayout,
    uiState: BrowserUiState,
    tabId: String,
    webViewPool: WebViewPool,
    primaryColor: Int,
    surfaceColor: Int,
    isHome: Boolean,
    targetUrl: String,
    configureWebView: (WebView, String, Context) -> Unit,
    onConfirmVibration: () -> Unit,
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
    (swipeRefresh as? JestkSwipeRefreshLayout)?.onRefreshTriggerReached = { onConfirmVibration() }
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
        pause = { view -> pauseHiddenTab(webViewPool, view) },
        resume = { view -> resumeShownTab(webViewPool, view) },
    )

    val pooledWebViews = uiState.tabs.mapNotNull { webViewPool.getWebView(it.id) }.toSet()
    for (i in tabsContainer.childCount - 1 downTo 0) {
        val child = tabsContainer.getChildAt(i) as? WebView
        if (child != null && child !== targetWebView && !pooledWebViews.contains(child)) {
            tabsContainer.removeViewAt(i)
        }
    }

    loadTargetUrlIfNeeded(webViewPool, tabId, targetWebView, targetUrl, null)
}

/** True when the visible page cannot be pulled down (loading, media, fullscreen, scrolled). */
private fun canChildScrollUp(
    webViewPool: WebViewPool,
    tabId: String,
    tabsContainer: FrameLayout,
    state: BrowserUiState,
): Boolean {
    val activeWv = webViewPool.getWebView(tabId)
        ?: (tabsContainer.getChildAt(tabsContainer.childCount - 1) as? WebView)
    val nested = activeWv as? NestedWebView
    val isBlocked = state.isLoading ||
        state.isVideoPlaying ||
        state.isFullscreenCustomView ||
        state.fullscreenCustomView != null
    return when {
        isBlocked -> true
        nested != null && !nested.isPullToRefreshEligible() -> true
        else -> activeWv?.canScrollVertically(-1) == true || (activeWv?.scrollY ?: 0) > 0
    }
}

/** Restores a saved page state, otherwise loads the URL, and refreshes the theme colour. */
private fun loadTargetUrlIfNeeded(
    webViewPool: WebViewPool,
    tabId: String,
    webView: WebView,
    targetUrl: String,
    themeColor: Int?,
) {
    if (targetUrl.isBlank() || targetUrl == "about:blank") return
    val nested = webView as? NestedWebView
    val loadedUrl = nested?.loadedUrl
    val isUnloaded = loadedUrl.isNullOrEmpty() || loadedUrl == "about:blank"
    if (isUnloaded && (webView.url.isNullOrEmpty() || webView.url == "about:blank")) {
        if (!webViewPool.restoreSavedState(tabId, webView, targetUrl)) {
            webView.loadUrl(targetUrl)
        }
    } else if (themeColor == null) {
        (webView.webViewClient as? JestkWebViewClient)?.extractThemeColor(webView)
    }
}

/** Pauses a tab that just went to the background, keeping audible media alive. */
private fun pauseHiddenTab(webViewPool: WebViewPool, view: View) {
    val hidden = view as? WebView
    val hiddenTabId = hidden?.tag as? String
    if (hidden != null && hiddenTabId != null) {
        webViewPool.hiddenMedia.onTabHidden(hiddenTabId, hidden) { hidden.safePause() }
    } else {
        hidden?.safePause()
    }
}

/** Resumes the tab that came back to the foreground. */
private fun resumeShownTab(webViewPool: WebViewPool, view: View) {
    (view.tag as? String)?.let { webViewPool.hiddenMedia.onTabShown(it) }
    (view as? WebView)?.safeResume()
}
