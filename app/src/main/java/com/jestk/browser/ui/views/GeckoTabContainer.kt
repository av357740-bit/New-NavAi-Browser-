package com.jestk.browser.ui.views

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.jestk.browser.JestkApplication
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
import com.jestk.browser.ui.viewmodel.SetPageFullscreen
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
 * Live Mozilla GeckoView 153 tab viewport.
 *
 * Uses replay-safe [GeckoTabController.hasPainted] / [GeckoTabController.isLoading] StateFlows so
 * no first-paint or finish event is ever missed, never re-triggers `loadUrl` on server redirects,
 * and avoids rebinding the `Activity` delegate on every progress recomposition.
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
    val appContainer = remember(context) {
        (context.applicationContext as? JestkApplication)?.container
    }
    val geckoPool = appContainer?.geckoSessionPool ?: return
    val geckoManager = appContainer.extensionManager as? GeckoExtensionManager
    val installCoordinator = appContainer.extensionInstallCoordinator
    val currentOnEvent = rememberUpdatedState(onEvent)

    val currentTab = remember(tabId, uiState.tabs) {
        uiState.tabs.find { it.id == tabId }
    }
    val workspaceId = currentTab?.workspaceId ?: uiState.activeWorkspaceId
    val targetUrl = currentTab?.url ?: (if (uiState.activeTabId == tabId) uiState.currentUrl else "")
    val currentTargetUrl = rememberUpdatedState(targetUrl)
    val desktopUa = remember(currentTab, uiState.workspaces, workspaceId) {
        webPrefsFor(currentTab, uiState.workspaces, workspaceId).desktopUa
    }
    val viewportPadding = rememberPageViewportPadding(uiState)
    val contentModifier = pageViewportModifier(viewportPadding)

    val controller = remember(geckoPool, tabId, workspaceId, currentTab?.isIncognito) {
        geckoPool.getOrCreate(
            tabId = tabId,
            workspaceId = workspaceId,
            isIncognito = currentTab?.isIncognito ?: false,
        ) as? GeckoTabController
    } ?: return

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
    }

    LaunchedEffect(controller, desktopUa) {
        controller.setDesktopMode(desktopUa)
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
        controller.events.collect { event ->
            if (shouldReleaseGeckoFirstPaint(event)) {
                webViewPool.markFirstPaint(tabId)
            }
            when (event) {
                is BrowserTabEvent.PageStarted ->
                    currentOnEvent.value(BrowserUiEvent.OnPageStarted(tabId, event.url))
                is BrowserTabEvent.PageFinished ->
                    currentOnEvent.value(
                        BrowserUiEvent.OnPageFinished(
                            tabId,
                            event.url.ifBlank { currentTargetUrl.value },
                            lastTitle,
                        ),
                    )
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
            runCatching {
                GeckoRuntimeHolder.peek()?.webExtensionController?.setTabActive(controller.session, false)
            }
            controller.setActive(false)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { viewCtx ->
                GeckoViewHost(viewCtx).apply {
                    rebind { viewCtx.findActivity() }
                    attachSession(controller.session)
                }
            },
            update = { host ->
                if (host.geckoView.session !== controller.session) {
                    host.rebind { context.findActivity() }
                    host.attachSession(controller.session)
                }
            },
            onRelease = { host ->
                host.detachSession()
            },
            modifier = contentModifier,
        )
    }

    pendingPrompt?.let { prompt ->
        ExtensionInstallPromptDialog(prompt = prompt)
    }
}
