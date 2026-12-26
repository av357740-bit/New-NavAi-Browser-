package com.jestk.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiBrowserBridge
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.ui.app.AppDialogs
import com.jestk.browser.ui.app.AppNotificationPills
import com.jestk.browser.ui.app.AppOverlays
import com.jestk.browser.ui.app.AppSheetHosts
import com.jestk.browser.ui.app.DockHost
import com.jestk.browser.ui.app.DockPromptHost
import com.jestk.browser.ui.app.FindInPageHost
import com.jestk.browser.ui.app.NavigationCommandEffect
import com.jestk.browser.ui.app.WebViewPoolBindingEffects
import com.jestk.browser.ui.app.drawnChrome
import com.jestk.browser.ui.app.hasDockPrompt
import com.jestk.browser.ui.app.isDockShown
import com.jestk.browser.ui.app.rememberSystemBarsEffects
import com.jestk.browser.ui.components.AiPauseOverlay
import com.jestk.browser.ui.components.AiQuestionDialog
import com.jestk.browser.ui.components.AiTouchBlockOverlay
import com.jestk.browser.ui.components.HumanPauseBanner
import com.jestk.browser.ui.components.JsDialogHost
import com.jestk.browser.ui.components.LocalDockBottomChrome
import com.jestk.browser.ui.festive.FestiveClockState
import com.jestk.browser.ui.festive.FestiveState
import com.jestk.browser.ui.festive.LocalFestiveClock
import com.jestk.browser.ui.festive.LocalFestiveFade
import com.jestk.browser.ui.festive.LocalFestiveState
import com.jestk.browser.ui.festive.rememberFestiveClock
import com.jestk.browser.ui.festive.rememberFestiveFade
import com.jestk.browser.ui.festive.rememberFestiveState
import com.jestk.browser.ui.navigation.DockSheetState
import com.jestk.browser.ui.navigation.onPagePress
import com.jestk.browser.ui.navigation.rememberDockSheetState
import com.jestk.browser.ui.overlays.AiFormAssistantSheet
import com.jestk.browser.ui.overlays.FullscreenVideoLayer
import com.jestk.browser.ui.overlays.PageZoomBannerHost
import com.jestk.browser.ui.overlays.WORKSPACE_CARD_CORNER_RADIUS_DP
import com.jestk.browser.ui.overlays.WorkspaceSwitcherState
import com.jestk.browser.ui.overlays.rememberWorkspaceSwitcherState
import com.jestk.browser.ui.overlays.workspaceSwitcherLiveContent
import com.jestk.browser.ui.pip.FloatingVideoMiniPlayer
import com.jestk.browser.ui.theme.JestkBrowserTheme
import com.jestk.browser.ui.theme.LocalIsDarkTheme
import com.jestk.browser.ui.theme.isAppDarkTheme
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.BrowserViewModel
import com.jestk.browser.ui.views.CertificateErrorLayer
import com.jestk.browser.ui.views.HomeScreen
import com.jestk.browser.ui.views.TabSwitchPageHost
import com.jestk.browser.ui.views.WebViewClientDeps
import com.jestk.browser.ui.views.BrowserViewportHost
import com.jestk.browser.ui.views.recordHomePage
import com.jestk.browser.util.findActivity
import com.navai.browser.ui.effects.AiActionOverlay
import com.navai.browser.ui.effects.AiConnectedGlow
import com.navai.browser.ui.effects.AiStepStatusStrip
import com.navai.browser.ui.effects.NavAiIntroOverlay

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun JestkApp(
    viewModel: BrowserViewModel,
    webViewPool: WebViewPool,
    modifier: Modifier = Modifier,
    skipIntro: Boolean = false,
) {
    var showIntro by remember { mutableStateOf(!skipIntro) }
    var showExitDialog by remember { mutableStateOf(false) }
    var exitRequestedFromSheet by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val initialIsDark = isAppDarkTheme(uiState.settings.themeMode)
    val currentIsDark by rememberUpdatedState(initialIsDark)
    val clientDeps = remember(webViewPool, viewModel) {
        WebViewClientDeps(
            webViewPool = webViewPool,
            uiState = { viewModel.uiState.value },
            onEvent = viewModel::onEvent,
            isDark = { currentIsDark },
            shouldInterceptForCleanPlayer = viewModel::shouldInterceptForCleanPlayer,
            scope = coroutineScope,
        )
    }

    val currentContext = LocalContext.current
    val appContext = currentContext.applicationContext
    val appContainer = remember(appContext) {
        (appContext as? com.jestk.browser.JestkApplication)?.container
    }
    DisposableEffect(appContext, viewModel, webViewPool, appContainer) {
        AiBrowserBridge.attach(appContext, viewModel, webViewPool, appContainer?.geckoSessionPool)
        onDispose {
            val activity = currentContext as? android.app.Activity
            if (activity?.isFinishing == true) {
                AiBrowserBridge.detach(viewModel)
            }
        }
    }

    BackHandler { viewModel.onEvent(BrowserUiEvent.HandleBackPress) }
    WebViewPoolBindingEffects(uiState, webViewPool, viewModel, clientDeps)
    NavigationCommandEffect(
        viewModel = viewModel,
        webViewPool = webViewPool,
        onExitRequested = { showExitDialog = true },
    )

    JestkBrowserTheme(
        themeMode = uiState.settings.themeMode,
        workspaceColor = uiState.activeWorkspace?.color,
    ) {
        JestkAppContent(
            uiState = uiState,
            viewModel = viewModel,
            webViewPool = webViewPool,
            showIntro = showIntro,
            onIntroFinished = { showIntro = false },
            showExitDialog = showExitDialog,
            onExitFromSheet = { exitRequestedFromSheet = true },
            onDismissExit = {
                showExitDialog = false
                if (exitRequestedFromSheet) {
                    exitRequestedFromSheet = false
                    viewModel.onEvent(BrowserUiEvent.OpenPageActionsSheet)
                }
            },
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JestkAppContent(
    uiState: BrowserUiState,
    viewModel: BrowserViewModel,
    webViewPool: WebViewPool,
    showIntro: Boolean,
    onIntroFinished: () -> Unit,
    showExitDialog: Boolean,
    onExitFromSheet: () -> Unit,
    onDismissExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    LaunchedEffect(isDark) { webViewPool.updateThemeMode(isDark) }

    val (festiveState, festiveFade) = rememberFestiveFade(
        rememberFestiveState(uiState.settings.festiveThemeChoice, uiState.settings.isLoaded),
        uiState.settings.isLoaded,
    )
    val festiveClock = rememberFestiveClock(
        festiveState,
        visible = !uiState.isSettingsVisible && !uiState.isDownloadsVisible && !uiState.isFavoritesVisible,
    )
    val homeLayer = rememberGraphicsLayer()

    val systemBarColors = rememberSystemBarsEffects(uiState, isDark)
    val animatedStatusBarBg = systemBarColors.statusBar
    val animatedBottomBarBg = systemBarColors.bottomBar

    val workspaceSwitcher = rememberWorkspaceSwitcherState()
    LaunchedEffect(uiState.isWorkspacesOverviewVisible) {
        if (!uiState.isWorkspacesOverviewVisible) workspaceSwitcher.reset()
    }
    val dockSheet = rememberDockSheetState()
    val switcherCornerRadiusPx = with(LocalDensity.current) { WORKSPACE_CARD_CORNER_RADIUS_DP.dp.toPx() }
    val switcherShadowPx = with(LocalDensity.current) { 8.dp.toPx() }

    val handleUiEvent: (BrowserUiEvent) -> Unit = remember(viewModel, dockSheet) {
        { event ->
            if (event is BrowserUiEvent.OpenWorkspacesOverview) workspaceSwitcher.entryPull = dockSheet.pull
            if (event is BrowserUiEvent.RequestExitApp) onExitFromSheet()
            viewModel.onEvent(event)
        }
    }
    var pagePresses by remember { mutableIntStateOf(0) }
    val appBackgroundBrush = remember(animatedStatusBarBg, animatedBottomBarBg) {
        Brush.verticalGradient(
            0.0f to animatedStatusBarBg,
            0.5f to animatedStatusBarBg,
            0.5f to animatedBottomBarBg,
            1.0f to animatedBottomBarBg,
        )
    }

    CompositionLocalProvider(LocalDockBottomChrome provides uiState.drawnChrome().bottom) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(appBackgroundBrush)
                .onSizeChanged { workspaceSwitcher.rootSize = it },
        ) {
            if (uiState.isWorkspacesOverviewVisible || dockSheet.isPulled || workspaceSwitcher.entryPull > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = maxOf(
                                workspaceSwitcher.progress.value,
                                dockSheet.pull,
                                workspaceSwitcher.entryPull,
                            ).coerceIn(0f, 1f)
                        }
                        .background(MaterialTheme.colorScheme.surface),
                )
            }

            JestkMainViewport(
                uiState = uiState,
                viewModel = viewModel,
                webViewPool = webViewPool,
                handleUiEvent = handleUiEvent,
                workspaceSwitcher = workspaceSwitcher,
                dockSheet = dockSheet,
                switcherCornerRadiusPx = switcherCornerRadiusPx,
                switcherShadowPx = switcherShadowPx,
                appBackgroundBrush = appBackgroundBrush,
                homeLayer = homeLayer,
                festiveState = festiveState,
                festiveClock = festiveClock,
                festiveFade = festiveFade,
                animatedStatusBarBg = animatedStatusBarBg,
                animatedBottomBarBg = animatedBottomBarBg,
                onPagePress = { pagePresses++ },
            )

            JestkEdgeScrim(uiState = uiState, dockSheet = dockSheet, onEvent = viewModel::onEvent)

            // Mounted once over the page viewport and below the dock so it survives tab switches.
            AiTouchBlockOverlay()
            AiConnectedGlow()
            AiActionOverlay()
            AiStepStatusStrip(topChromeOffset = uiState.drawnChrome().top)

            val isDockShown = uiState.isDockShown()
            CompositionLocalProvider(
                LocalFestiveState provides festiveState,
                LocalFestiveClock provides festiveClock,
                LocalFestiveFade provides festiveFade,
            ) {
                DockHost(
                    uiState = uiState,
                    onEvent = handleUiEvent,
                    isShown = isDockShown,
                    workspaceSwitcher = workspaceSwitcher,
                    pagePressCount = { pagePresses },
                    sheet = dockSheet,
                )
                AppOverlays(uiState, webViewPool, handleUiEvent, workspaceSwitcher) { dockSheet.expectsWorkspaces }
            }

            FindInPageHost(uiState, handleUiEvent, webViewPool, Modifier.align(Alignment.BottomCenter))
            if (!hasDockPrompt(uiState)) {
                AppNotificationPills(uiState, handleUiEvent, isDockShown)
            }
            AppDialogs(uiState, handleUiEvent, webViewPool)
            DockPromptHost(uiState, handleUiEvent)
            JestkMediaOverlays(uiState = uiState, onEvent = viewModel::onEvent)
            JestkAiOverlays(
                uiState = uiState,
                webViewPool = webViewPool,
                onOpenAiSettings = {
                    AiConnectorStore.closeSheet()
                    viewModel.onEvent(BrowserUiEvent.OpenSettings)
                },
            )

            AppSheetHosts(
                uiState = uiState,
                webViewPool = webViewPool,
                onEvent = handleUiEvent,
            )

            if (showExitDialog) {
                JestkExitConfirmDialog(uiState = uiState, onDismiss = onDismissExit)
            }

            NavAiIntroOverlay(visible = showIntro, onFinished = onIntroFinished)
        }
    }
}

@Composable
private fun JestkMainViewport(
    uiState: BrowserUiState,
    viewModel: BrowserViewModel,
    webViewPool: WebViewPool,
    handleUiEvent: (BrowserUiEvent) -> Unit,
    workspaceSwitcher: WorkspaceSwitcherState,
    dockSheet: DockSheetState,
    switcherCornerRadiusPx: Float,
    switcherShadowPx: Float,
    appBackgroundBrush: Brush,
    homeLayer: GraphicsLayer,
    festiveState: FestiveState,
    festiveClock: FestiveClockState,
    festiveFade: State<Float>,
    animatedStatusBarBg: Color,
    animatedBottomBarBg: Color,
    onPagePress: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPagePress(onPagePress)
            .workspaceSwitcherLiveContent(
                state = workspaceSwitcher,
                cornerRadiusPx = switcherCornerRadiusPx,
                shadowElevationPx = switcherShadowPx,
                dockPull = { dockSheet.pull },
            )
            .background(appBackgroundBrush),
    ) {
        uiState.activeTabId?.let { activeId ->
            BrowserViewportHost(
                tabId = activeId,
                webViewPool = webViewPool,
                uiState = uiState,
                onEvent = viewModel::onEvent,
                shouldInterceptForCleanPlayer = viewModel::shouldInterceptForCleanPlayer,
                liveUiState = { viewModel.uiState.value },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (uiState.isHomeContentVisible) {
            CompositionLocalProvider(
                LocalFestiveState provides festiveState,
                LocalFestiveClock provides festiveClock,
                LocalFestiveFade provides festiveFade,
            ) {
                HomeScreen(
                    uiState = uiState,
                    onEvent = handleUiEvent,
                    modifier = Modifier
                        .fillMaxSize()
                        .recordHomePage(homeLayer)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {},
                )
            }
        }

        CertificateErrorLayer(uiState, handleUiEvent)
        PageZoomBannerHost(
            uiState = uiState,
            webViewPool = webViewPool,
            onEvent = handleUiEvent,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        TabSwitchPageHost(uiState, webViewPool, homeLayer, animatedStatusBarBg, animatedBottomBarBg)
    }
}

@Composable
private fun JestkEdgeScrim(
    uiState: BrowserUiState,
    dockSheet: DockSheetState,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val isScrimTappable = uiState.isMenuExpanded || uiState.isSearchEngineSwitcherEditExpanded
    if (!isScrimTappable && !dockSheet.isRaised) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val dim = if (uiState.isSearchEngineSwitcherEditExpanded) 1f else dockSheet.menuFraction
                drawRect(Color.Black, alpha = 0.25f * dim)
            }
            .then(
                if (isScrimTappable) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (uiState.isMenuExpanded) onEvent(BrowserUiEvent.SetMenuExpanded(false))
                        if (uiState.isSearchEngineSwitcherEditExpanded) {
                            onEvent(BrowserUiEvent.SetSearchEngineSwitcherEditExpanded(false))
                        }
                    }
                } else {
                    Modifier
                },
            ),
    )
}

@Composable
private fun BoxScope.JestkMediaOverlays(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val customView = uiState.fullscreenCustomView
    FullscreenVideoLayer(
        customView = customView,
        isFullscreen = uiState.isFullscreenCustomView,
        onExitFullscreen = { onEvent(BrowserUiEvent.ExitFullscreen) },
    )
    if (uiState.isVideoPlaying && customView != null && !uiState.isFullscreenCustomView) {
        FloatingVideoMiniPlayer(
            customView = customView,
            onClose = {
                onEvent(BrowserUiEvent.SetVideoPlaying(false))
                onEvent(BrowserUiEvent.SetFullscreenCustomView(null, false))
            },
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.JestkAiOverlays(
    uiState: BrowserUiState,
    webViewPool: WebViewPool,
    onOpenAiSettings: () -> Unit,
) {
    HumanPauseBanner(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding(),
    )
    AiPauseOverlay(isVisible = !uiState.isSettingsVisible, modifier = Modifier.fillMaxSize())
    AiQuestionDialog()
    JsDialogHost()
    val isAiSheetVisible by AiConnectorStore.isSheetVisible.collectAsStateWithLifecycle()
    val activeTab = uiState.activeTab
    if (isAiSheetVisible && activeTab != null) {
        ModalBottomSheet(
            onDismissRequest = { AiConnectorStore.closeSheet() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            AiFormAssistantSheet(
                url = activeTab.url,
                isIncognito = activeTab.isIncognito,
                webView = webViewPool.getWebView(activeTab.id),
                onDismiss = { AiConnectorStore.closeSheet() },
                onOpenAiSettings = onOpenAiSettings,
            )
        }
    }
}

@Composable
private fun JestkExitConfirmDialog(
    uiState: BrowserUiState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val onlyIncognitoTabs = uiState.allTabs.isNotEmpty() && uiState.allTabs.all { it.isIncognito }
    val exitMessage = if (onlyIncognitoTabs) {
        stringResource(R.string.exit_confirm_message) + "\n\n" +
            stringResource(R.string.exit_confirm_incognito_warning)
    } else {
        stringResource(R.string.exit_confirm_message)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.exit_confirm_title)) },
        text = { Text(text = exitMessage) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    context.findActivity()?.finish()
                },
            ) {
                Text(text = stringResource(R.string.exit_confirm_exit))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.exit_confirm_stay))
            }
        },
    )
}
