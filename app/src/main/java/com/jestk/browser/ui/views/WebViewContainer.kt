package com.jestk.browser.ui.views

import android.content.Context
import android.content.MutableContextWrapper
import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.engine.NestedWebView
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.profileNameFor
import com.jestk.browser.engine.warmUp
import com.jestk.browser.ui.components.SnapshotImage
import com.jestk.browser.ui.theme.DynamicBarColors
import com.jestk.browser.ui.theme.LocalIsDarkTheme
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.FirstPaintPlaceholder
import com.jestk.browser.ui.viewmodel.ReloadTab
import com.jestk.browser.ui.viewmodel.SetPullPillVisible
import com.jestk.browser.ui.viewmodel.TogglePageFullscreen
import com.jestk.browser.ui.viewmodel.ToggleTabFavorite
import com.jestk.browser.ui.viewmodel.favoritablePageUrl
import com.jestk.browser.ui.viewmodel.favoriteOf
import com.jestk.browser.util.LocalVibrationFeedback
import com.jestk.browser.util.VibrationFeedback
import com.jestk.browser.util.findActivity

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
    val currentUiState = rememberUpdatedState(uiState)
    val currentOnEvent = rememberUpdatedState(onEvent)
    val currentActiveTabId = rememberUpdatedState(tabId)
    val currentIsDark = rememberUpdatedState(isDark)
    val currentShouldIntercept = rememberUpdatedState(shouldInterceptForCleanPlayer)
    val currentTab = remember(tabId, uiState.tabs) {
        uiState.tabs.find { it.id == tabId }
    }
    val targetUrl = currentTab?.url ?: (if (uiState.activeTabId == tabId) uiState.currentUrl else "")

    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    val isAiLocked = sessionState is AiSessionState.Working && !pauseState.isPaused

    var pillState by remember { mutableStateOf(PullPillState.IDLE) }
    var pillSelectedIndex by remember { mutableIntStateOf(PullPillAction.REFRESH.index) }

    val canBookmark = currentTab != null && uiState.favoritablePageUrl(currentTab) != null
    val isBookmarked = currentTab != null && canBookmark && uiState.favoriteOf(currentTab) != null
    val isPullAllowed = !uiState.isHome &&
        !uiState.isVideoPlaying &&
        uiState.cleanPlayerVideoId == null &&
        !uiState.isFullscreenCustomView &&
        uiState.fullscreenCustomView == null &&
        uiState.shownCertificateError == null &&
        !isPageCoveredByOverlay(uiState) &&
        !isAiLocked

    LaunchedEffect(tabId, isPullAllowed) {
        if (!isPullAllowed || pillState != PullPillState.IDLE) {
            pillState = PullPillState.IDLE
            pillSelectedIndex = PullPillAction.REFRESH.index
        }
    }

    LaunchedEffect(pillState) {
        currentOnEvent.value(SetPullPillVisible(pillState != PullPillState.IDLE))
    }

    DisposableEffect(Unit) {
        onDispose {
            currentOnEvent.value(SetPullPillVisible(false))
        }
    }

    val onPillStateChanged = rememberUpdatedState<(PullPillState, Int) -> Unit> { nextState, nextIndex ->
        pillState = nextState
        pillSelectedIndex = nextIndex
    }
    val onPillAction = rememberUpdatedState<(PullPillAction) -> Unit> { action ->
        val activeId = currentActiveTabId.value
        val state = currentUiState.value
        val tab = state.tabs.find { it.id == activeId }
        when (action) {
            PullPillAction.BOOKMARK -> {
                if (tab != null && state.favoritablePageUrl(tab) != null) {
                    currentOnEvent.value(ToggleTabFavorite(activeId))
                }
            }
            PullPillAction.REFRESH -> currentOnEvent.value(ReloadTab(activeId))
            PullPillAction.FULLSCREEN -> currentOnEvent.value(TogglePageFullscreen)
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary.toArgb()
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()

    val viewportPadding = rememberPageViewportPadding(uiState)
    HoldPageStill(viewportPadding.top) { webViewPool.getWebView(tabId) as? NestedWebView }
    RevealFocusedFieldAboveKeyboard(viewportPadding.bottom) { webViewPool.getWebView(tabId) }

    WarmUpWebViewEffect(
        currentTab = currentTab,
        currentUiState = currentUiState,
        webViewPool = webViewPool,
    )

    val clientDeps = rememberWebViewClientDeps(
        webViewPool = webViewPool,
        currentUiState = currentUiState,
        currentOnEvent = currentOnEvent,
        currentIsDark = currentIsDark,
        currentShouldIntercept = currentShouldIntercept,
        liveUiState = liveUiState,
    )
    val configureWebView = rememberWebViewConfigurer(
        clientDeps = clientDeps,
        currentOnEvent = currentOnEvent,
    )

    val siteBackgroundBrush = rememberSiteBackgroundBrush(
        uiState = uiState,
        currentTab = currentTab,
        isDark = isDark,
    )
    val contentModifier = pageViewportModifier(viewportPadding)
    val isHome = currentUiState.value.isHome

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(siteBackgroundBrush),
    ) {
        Box(modifier = contentModifier) {
            WebViewHostContent(
                tabId = tabId,
                targetUrl = targetUrl,
                currentTab = currentTab,
                webViewPool = webViewPool,
                uiState = uiState,
                isHome = isHome,
                isAiLocked = isAiLocked,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor,
                vibration = vibration,
                currentUiState = currentUiState,
                currentOnPillStateChanged = onPillStateChanged,
                currentOnPillAction = onPillAction,
                configureWebView = configureWebView,
            )
            WebViewSnapshotOverlay(
                visible = !isHome && uiState.activeTabId == tabId &&
                    uiState.firstPaintPlaceholder == FirstPaintPlaceholder.SNAPSHOT,
                snapshotPath = currentTab?.snapshotPath,
            )
        }
        PullActionPill(
            state = if (isPullAllowed) pillState else PullPillState.IDLE,
            selectedIndex = pillSelectedIndex,
            canBookmark = canBookmark,
            isBookmarked = isBookmarked,
            isPageFullscreen = uiState.isPageFullscreenActive,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = viewportPadding.top + 28.dp, start = 24.dp, end = 24.dp),
        )
    }
}

@Composable
private fun WarmUpWebViewEffect(
    currentTab: Tab?,
    currentUiState: State<BrowserUiState>,
    webViewPool: WebViewPool,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        withFrameNanos { }
        val activity = context.findActivity() ?: return@LaunchedEffect
        val state = currentUiState.value
        val workspaceId = currentTab?.workspaceId ?: state.activeWorkspaceId
        val profileName = profileNameFor(currentTab, state.workspaces, workspaceId)
        webViewPool.warmUp(activity, profileName)
    }
}

@Composable
private fun rememberWebViewClientDeps(
    webViewPool: WebViewPool,
    currentUiState: State<BrowserUiState>,
    currentOnEvent: State<(BrowserUiEvent) -> Unit>,
    currentIsDark: State<Boolean>,
    currentShouldIntercept: State<(String) -> Boolean>,
    liveUiState: (() -> BrowserUiState)?,
): WebViewClientDeps {
    val scope = rememberCoroutineScope()
    return remember(webViewPool) {
        WebViewClientDeps(
            webViewPool = webViewPool,
            uiState = { liveUiState?.invoke() ?: currentUiState.value },
            onEvent = { currentOnEvent.value(it) },
            isDark = { currentIsDark.value },
            shouldInterceptForCleanPlayer = { currentShouldIntercept.value(it) },
            scope = scope,
        )
    }
}

@Composable
private fun rememberWebViewConfigurer(
    clientDeps: WebViewClientDeps,
    currentOnEvent: State<(BrowserUiEvent) -> Unit>,
): (WebView, String, Context) -> Unit = remember(clientDeps) {
    { wv, forTabId, act ->
        (wv.context as? MutableContextWrapper)?.baseContext = act
        wv.isFocusable = true
        wv.isFocusableInTouchMode = true
        wv.installLongClickContextMenu { currentOnEvent.value(it) }

        wv.setOnScrollChangeListener { v, _, scrollY, _, oldScrollY ->
            val dy = scrollY - oldScrollY
            if ((v as? NestedWebView)?.isUnaskedScroll(dy) == true) return@setOnScrollChangeListener
            val viewportHeight = if (v.height > 0) v.height else v.resources.displayMetrics.heightPixels
            val scrollThreshold = viewportHeight / 2
            val crossedThreshold = (oldScrollY > scrollThreshold && scrollY <= scrollThreshold) ||
                (oldScrollY <= scrollThreshold && scrollY > scrollThreshold)
            if (kotlin.math.abs(dy) > 8 || scrollY <= 0 || crossedThreshold) {
                currentOnEvent.value(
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
}

@Composable
private fun rememberSiteBackgroundBrush(
    uiState: BrowserUiState,
    currentTab: Tab?,
    isDark: Boolean,
): Brush {
    val resolvedTopColor = uiState.activeTopThemeColor ?: currentTab?.themeColor
    val resolvedBottomColor = uiState.activeBottomThemeColor ?: currentTab?.bottomThemeColor
    val isHomeOrNeutral = uiState.isHome ||
        uiState.isSettingsVisible ||
        uiState.isDownloadsVisible ||
        uiState.isFavoritesVisible ||
        uiState.shownCertificateError != null

    val resolvedColors = DynamicBarColors.resolve(
        isDark = isDark,
        isHomeOrNeutralScreen = isHomeOrNeutral,
        topThemeColor = resolvedTopColor,
        bottomThemeColor = resolvedBottomColor,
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

    return remember(animatedTopBg, animatedBottomBg) {
        Brush.verticalGradient(
            0.0f to animatedTopBg,
            0.5f to animatedTopBg,
            0.5f to animatedBottomBg,
            1.0f to animatedBottomBg,
        )
    }
}

@Composable
private fun WebViewHostContent(
    tabId: String,
    targetUrl: String,
    currentTab: Tab?,
    webViewPool: WebViewPool,
    uiState: BrowserUiState,
    isHome: Boolean,
    isAiLocked: Boolean,
    primaryColor: Int,
    surfaceColor: Int,
    vibration: VibrationFeedback,
    currentUiState: State<BrowserUiState>,
    currentOnPillStateChanged: State<(PullPillState, Int) -> Unit>,
    currentOnPillAction: State<(PullPillAction) -> Unit>,
    configureWebView: (WebView, String, Context) -> Unit,
) {
    AndroidView<SwipeRefreshLayout>(
        factory = { ctx ->
            createSwipeRefreshHost(
                ctx = ctx,
                tabId = tabId,
                targetUrl = targetUrl,
                currentTab = currentTab,
                webViewPool = webViewPool,
                isHome = isHome,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor,
                vibration = vibration,
                currentUiState = currentUiState,
                currentOnPillStateChanged = currentOnPillStateChanged,
                currentOnPillAction = currentOnPillAction,
                configureWebView = configureWebView,
            )
        },
        update = { swipeRefresh ->
            updateSwipeRefreshHost(
                swipeRefresh = swipeRefresh,
                tabId = tabId,
                targetUrl = targetUrl,
                webViewPool = webViewPool,
                uiState = uiState,
                isHome = isHome,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor,
                vibration = vibration,
                isAiLocked = isAiLocked,
                onPillStateChanged = { state, index -> currentOnPillStateChanged.value(state, index) },
                onPillAction = { action -> currentOnPillAction.value(action) },
                configureWebView = configureWebView,
            )
        },
        onReset = { swipeRefresh ->
            (swipeRefresh as? JestkSwipeRefreshLayout)?.apply {
                resetPullPill()
                onRefreshTriggerReached = null
                onPillStateChanged = null
                onPillAction = null
                isPullBlocked = null
            }
            currentOnPillStateChanged.value(PullPillState.IDLE, PullPillAction.REFRESH.index)
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun WebViewSnapshotOverlay(
    visible: Boolean,
    snapshotPath: String?,
) {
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
