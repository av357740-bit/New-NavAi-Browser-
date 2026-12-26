package com.jestk.browser.ui.views

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.JestkApplication
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.AiSessionState
import com.jestk.browser.engine.PageDesktopOverrides
import com.jestk.browser.engine.SiteDesktopMode
import com.jestk.browser.engine.SiteZoomStore
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabEvent
import com.jestk.browser.engine.gecko.GeckoRuntimeHolder
import com.jestk.browser.engine.gecko.GeckoTabController
import com.jestk.browser.engine.gecko.GeckoViewHost
import com.jestk.browser.engine.gecko.extensions.GeckoExtensionManager
import com.jestk.browser.engine.webPrefsFor
import com.jestk.browser.ui.overlays.ExtensionInstallPromptDialog
import com.jestk.browser.ui.screens.BrowserEnginePreferenceStore
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.ReloadTab
import com.jestk.browser.ui.viewmodel.SetPageFullscreen
import com.jestk.browser.ui.viewmodel.SetPullPillVisible
import com.jestk.browser.ui.viewmodel.TogglePageFullscreen
import com.jestk.browser.ui.viewmodel.ToggleTabFavorite
import com.jestk.browser.ui.viewmodel.favoritablePageUrl
import com.jestk.browser.ui.viewmodel.favoriteOf
import com.jestk.browser.util.LocalVibrationFeedback
import com.jestk.browser.util.findActivity
import kotlinx.coroutines.flow.combine

/**
 * Returns true ONLY when a brand-new session has not loaded anything yet and [targetUrl] is a real
 * non-blank address. Prevents infinite redirect/reload loops when Google/DuckDuckGo/Brave append
 * query parameters (`&sei=...`, `&t=h_`, trailing slashes) after `onPageStart`.
 */
internal fun shouldLoadInitialGeckoUrl(currentSessionUrl: String?, targetUrl: String): Boolean {
    val cleanCurrent = currentSessionUrl?.trim().orEmpty()
    if (cleanCurrent.isNotEmpty() && !cleanCurrent.equals("about:blank", ignoreCase = true)) {
        return false
    }
    val cleanTarget = targetUrl.trim()
    return cleanTarget.isNotEmpty() && !cleanTarget.equals("about:blank", ignoreCase = true)
}

/** Returns true when [event] means GeckoView is ready to replace the Home/snapshot placeholder. */
internal fun shouldReleaseGeckoFirstPaint(event: BrowserTabEvent): Boolean =
    when (event) {
        BrowserTabEvent.FirstFrameRendered -> true
        is BrowserTabEvent.PageFinished -> true
        is BrowserTabEvent.ProcessCrashed -> true
        is BrowserTabEvent.ProgressChanged -> event.progressPercent >= 20
        else -> false
    }

/**
 * Selects the active browser viewport between lightweight [WebViewContainer] and extension-capable
 * [GeckoTabContainer] based on [BrowserEnginePreferenceStore.engine].
 */
@Composable
internal fun BrowserViewportHost(
    tabId: String,
    webViewPool: WebViewPool,
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    shouldInterceptForCleanPlayer: (String) -> Boolean,
    liveUiState: (() -> BrowserUiState)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    BrowserEnginePreferenceStore.load(context)
    val activeEngine by BrowserEnginePreferenceStore.engine.collectAsState()
    if (activeEngine == BrowserEngineType.GECKOVIEW) {
        GeckoTabContainer(
            tabId = tabId,
            webViewPool = webViewPool,
            uiState = uiState,
            onEvent = onEvent,
            modifier = modifier,
        )
    } else {
        WebViewContainer(
            tabId = tabId,
            webViewPool = webViewPool,
            uiState = uiState,
            onEvent = onEvent,
            shouldInterceptForCleanPlayer = shouldInterceptForCleanPlayer,
            liveUiState = liveUiState,
            modifier = modifier,
        )
    }
}

/**
 * Live Mozilla GeckoView 153 tab viewport with parity for per-site Zoom, reactive Desktop/Mobile
 * switching, the 3-action pull-down pill (Bookmark / Refresh / Fullscreen), and background audio
 * keep-alive across tab switches.
 */
@Composable
internal fun GeckoTabContainer(
    tabId: String,
    webViewPool: WebViewPool,
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val vibration = LocalVibrationFeedback.current
    val appContainer = remember(context) {
        (context.applicationContext as? JestkApplication)?.container
    }
    val geckoPool = appContainer?.geckoSessionPool ?: return
    val geckoManager = appContainer.extensionManager as? GeckoExtensionManager
    val installCoordinator = appContainer.extensionInstallCoordinator
    val currentOnEvent = rememberUpdatedState(onEvent)
    val currentUiState = rememberUpdatedState(uiState)
    val currentActiveTabId = rememberUpdatedState(tabId)

    val currentTab = remember(tabId, uiState.tabs) {
        uiState.tabs.find { it.id == tabId }
    }
    val workspaceId = currentTab?.workspaceId ?: uiState.activeWorkspaceId
    val targetUrl = currentTab?.url ?: (if (uiState.activeTabId == tabId) uiState.currentUrl else "")
    val currentTargetUrl = rememberUpdatedState(targetUrl)

    val desktopSiteVersion by SiteDesktopMode.shared.version.collectAsState()
    val pageDesktopVersion by PageDesktopOverrides.version.collectAsState()
    val persistedZooms by SiteZoomStore.shared.persistedFlow.collectAsState()
    val incognitoZooms by SiteZoomStore.shared.incognitoFlow.collectAsState()

    val controller = remember(geckoPool, tabId, workspaceId, currentTab?.isIncognito) {
        geckoPool.getOrCreate(
            tabId = tabId,
            workspaceId = workspaceId,
            isIncognito = currentTab?.isIncognito ?: false,
        ) as? GeckoTabController
    } ?: return

    val liveUrl by controller.currentUrl.collectAsState()
    val effectiveUrl = liveUrl?.takeIf { it.isNotBlank() && !it.equals("about:blank", ignoreCase = true) } ?: targetUrl
    val isIncognito = currentTab?.isIncognito ?: false
    val desktopUa = remember(currentTab, effectiveUrl, uiState.workspaces, workspaceId, desktopSiteVersion, pageDesktopVersion) {
        val tabForPrefs = currentTab?.let { if (effectiveUrl.isNotBlank()) it.copy(url = effectiveUrl) else it }
        webPrefsFor(tabForPrefs, uiState.workspaces, workspaceId).desktopUa
    }
    val resolvedZoom = remember(effectiveUrl, isIncognito, persistedZooms, incognitoZooms) {
        SiteZoomStore.shared.resolveForUrl(effectiveUrl, isIncognito)
    }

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
    val currentIsPullAllowed = rememberUpdatedState(isPullAllowed)

    LaunchedEffect(tabId, isPullAllowed) {
        if (!isPullAllowed && pillState != PullPillState.IDLE) {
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

    val viewportPadding = rememberPageViewportPadding(uiState)
    val contentModifier = pageViewportModifier(viewportPadding)
    val pendingPrompt by installCoordinator.pendingPrompt.collectAsState()
    val hasPainted by controller.hasPainted.collectAsState()
    val isLoading by controller.isLoading.collectAsState()
    var lastTitle by remember(tabId) { mutableStateOf(currentTab?.title.orEmpty()) }

    DisposableEffect(installCoordinator) {
        installCoordinator.setTabOpener { url ->
            currentOnEvent.value(BrowserUiEvent.OpenNewTab(url = url))
        }
        onDispose {
            installCoordinator.setTabOpener(null)
        }
    }

    LaunchedEffect(geckoManager, installCoordinator) {
        val runtimeController = runCatching {
            GeckoRuntimeHolder.getOrCreate(context.applicationContext).webExtensionController
        }.getOrNull() ?: return@LaunchedEffect
        installCoordinator.attachTo(runtimeController)
        runCatching { geckoManager?.syncFromRuntime() }
        // Start built-in navai-bridge eagerly so BOTH built-in ad blocking and per-site zoom work
        // immediately from page #1 — even when no external AI connector is active.
        runCatching { com.jestk.browser.ai.AiGeckoBridgeHost.ensureReady(context.applicationContext) }
    }

    LaunchedEffect(controller, desktopUa) {
        controller.setDesktopMode(desktopUa, reloadIfChanged = true)
    }

    LaunchedEffect(controller, resolvedZoom, effectiveUrl) {
        if (controller.appliedZoomPercent != resolvedZoom) {
            controller.setZoomPercent(resolvedZoom)
        }
    }

    // Load only once for a brand-new blank session; subsequent navigations come from NavigationCommandEffect.
    LaunchedEffect(controller) {
        if (shouldLoadInitialGeckoUrl(controller.currentUrl.value, currentTargetUrl.value)) {
            controller.loadUrl(currentTargetUrl.value)
        }
    }

    // Replay-safe first-paint release so Home never stays stuck over a loaded webpage.
    LaunchedEffect(hasPainted, tabId, webViewPool) {
        if (hasPainted) {
            webViewPool.markFirstPaint(tabId)
        }
    }

    // Ensure spinner stops even if onPageStop arrived before the SharedFlow collector attached.
    LaunchedEffect(isLoading, tabId) {
        val currentUrl = controller.currentUrl.value.orEmpty().ifBlank { currentTargetUrl.value }
        if (!isLoading && currentUrl.isNotBlank() && currentUrl != "about:blank") {
            webViewPool.markFirstPaint(tabId)
            currentOnEvent.value(BrowserUiEvent.OnPageFinished(tabId, currentUrl, lastTitle))
        }
    }

    LaunchedEffect(controller, tabId, webViewPool) {
        fun dispatchDownload(event: BrowserTabEvent.DownloadRequested) {
            if (event.url.isBlank()) return
            val referer = controller.currentUrl.value
                ?.takeIf { it.isNotBlank() && !it.equals("about:blank", ignoreCase = true) }
                ?: currentTargetUrl.value.takeIf { it.isNotBlank() && !it.equals("about:blank", ignoreCase = true) }
            val userAgent = event.userAgent?.takeIf { it.isNotBlank() }
            webViewPool.downloads.handleDownload(
                url = event.url,
                userAgent = userAgent,
                contentDisposition = event.contentDisposition,
                mimeType = event.mimeType,
                contentLength = event.contentLength,
                webView = null,
                referer = referer,
            )
        }
        com.jestk.browser.engine.gecko.GeckoDownloadBridge.drainPending(tabId).forEach(::dispatchDownload)
        controller.events.collect { event ->
            if (shouldReleaseGeckoFirstPaint(event)) {
                webViewPool.markFirstPaint(tabId)
            }
            when (event) {
                is BrowserTabEvent.PageStarted ->
                    currentOnEvent.value(BrowserUiEvent.OnPageStarted(tabId, event.url))
                is BrowserTabEvent.PageFinished -> {
                    val finishedUrl = event.url.ifBlank { currentTargetUrl.value }
                    val siteZoom = SiteZoomStore.shared.resolveForUrl(finishedUrl, isIncognito)
                    controller.setZoomPercent(siteZoom)
                    currentOnEvent.value(BrowserUiEvent.OnPageFinished(tabId, finishedUrl, lastTitle))
                }
                is BrowserTabEvent.ProgressChanged ->
                    currentOnEvent.value(BrowserUiEvent.OnProgressChanged(tabId, event.progressPercent))
                is BrowserTabEvent.TitleChanged -> {
                    lastTitle = event.title
                    currentOnEvent.value(BrowserUiEvent.OnTitleReceived(tabId, event.title))
                }
                is BrowserTabEvent.NewTabRequested ->
                    if (event.url.isNotBlank()) {
                        currentOnEvent.value(BrowserUiEvent.OpenNewTab(url = event.url))
                    }
                is BrowserTabEvent.DownloadRequested -> dispatchDownload(event)
                is BrowserTabEvent.FullscreenChanged ->
                    currentOnEvent.value(SetPageFullscreen(event.isFullscreen))
                else -> Unit
            }
        }
    }

    LaunchedEffect(controller, tabId) {
        combine(controller.canGoBack, controller.canGoForward) { back, forward -> back to forward }
            .collect { (back, forward) ->
                currentOnEvent.value(BrowserUiEvent.OnNavigationStateChanged(tabId, back, forward))
            }
    }

    DisposableEffect(controller) {
        controller.setActive(true)
        runCatching {
            GeckoRuntimeHolder.peek()?.webExtensionController?.setTabActive(controller.session, true)
        }
        onDispose {
            val keepAliveForMedia = controller.mediaBridge.state.value.shouldKeepAliveInBackground
            if (!keepAliveForMedia) {
                runCatching {
                    GeckoRuntimeHolder.peek()?.webExtensionController?.setTabActive(controller.session, false)
                }
                controller.setActive(false)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView<GeckoPullToRefreshFrameLayout>(
            factory = { viewCtx ->
                val geckoHost = GeckoViewHost(viewCtx).apply {
                    rebind { viewCtx.findActivity() }
                    attachSession(controller.session)
                }
                GeckoPullToRefreshFrameLayout(viewCtx).also { wrapper ->
                    wrapper.addView(
                        geckoHost,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    wrapper.isPullAllowed = { currentIsPullAllowed.value }
                    wrapper.isAtTop = { controller.scrollY.value <= GeckoPullGestureMath.TOP_SCROLL_EPSILON_PX }
                    wrapper.onTriggerReached = { vibration.confirm() }
                    wrapper.onPillStateChanged = { nextState, nextIndex -> onPillStateChanged.value(nextState, nextIndex) }
                    wrapper.onPillAction = { action -> onPillAction.value(action) }
                }
            },
            update = { wrapper ->
                val host = wrapper.getChildAt(0) as? GeckoViewHost
                if (host != null && host.geckoView.session !== controller.session) {
                    host.rebind { context.findActivity() }
                    host.attachSession(controller.session)
                }
                wrapper.isPullAllowed = { currentIsPullAllowed.value }
                wrapper.isAtTop = { controller.scrollY.value <= GeckoPullGestureMath.TOP_SCROLL_EPSILON_PX }
                wrapper.onTriggerReached = { vibration.confirm() }
                wrapper.onPillStateChanged = { nextState, nextIndex -> onPillStateChanged.value(nextState, nextIndex) }
                wrapper.onPillAction = { action -> onPillAction.value(action) }
            },
            onRelease = { wrapper ->
                wrapper.resetPullPill()
                (wrapper.getChildAt(0) as? GeckoViewHost)?.detachSession()
            },
            modifier = contentModifier,
        )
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

    pendingPrompt?.let { prompt ->
        ExtensionInstallPromptDialog(prompt = prompt)
    }
}
