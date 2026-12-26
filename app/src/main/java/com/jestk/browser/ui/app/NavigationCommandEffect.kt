package com.jestk.browser.ui.app

import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.jestk.browser.engine.JestkWebChromeClient
import com.jestk.browser.engine.JestkWebViewClient
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.applyWebPrefs
import com.jestk.browser.engine.profileNameFor
import com.jestk.browser.engine.webPrefsFor
import com.jestk.browser.engine.adblock.goBackPastBlockPages
import com.jestk.browser.ui.launchExternalApp
import com.jestk.browser.ui.pinSiteShortcut
import com.jestk.browser.ui.viewmodel.BrowserViewModel
import com.jestk.browser.ui.viewmodel.NavigationCommand
import com.jestk.browser.util.findActivity

@Composable
internal fun NavigationCommandEffect(
    viewModel: BrowserViewModel,
    webViewPool: WebViewPool,
    onExitRequested: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    // Handle navigation commands targeting WebView & Application
    LaunchedEffect(viewModel) {
        viewModel.navigationCommands.collect { command ->
            if (command is NavigationCommand.ExitApp) {
                if (onExitRequested != null) onExitRequested() else context.findActivity()?.finish()
                return@collect
            }
            if (command is NavigationCommand.ReturnToCallerApp) {
                context.findActivity()?.moveTaskToBack(true)
                return@collect
            }
            if (command is NavigationCommand.OpenStorePage) {
                context.launchExternalApp(command.prompt)
                return@collect
            }
            if (command is NavigationCommand.PinShortcut) {
                context.pinSiteShortcut(command.url, command.title, command.faviconUrl)
                return@collect
            }
            val appContainer = (context.applicationContext as? com.jestk.browser.JestkApplication)?.container
            val isGecko = com.jestk.browser.ui.screens.BrowserEnginePreferenceStore.load(context) ==
                com.jestk.browser.engine.core.BrowserEngineType.GECKOVIEW
            if (isGecko && appContainer != null) {
                val geckoPool = appContainer.geckoSessionPool
                val state = viewModel.uiState.value
                when (command) {
                    is NavigationCommand.DropWebView -> {
                        geckoPool.remove(command.tabId, keepState = false)
                        return@collect
                    }
                    is NavigationCommand.GoBackInTab -> {
                        geckoPool.getGeckoController(command.tabId)?.goBack()
                        return@collect
                    }
                    is NavigationCommand.ReloadTab -> {
                        val existing = geckoPool.getGeckoController(command.tabId)
                        if (existing != null) {
                            val current = existing.currentUrl.value.orEmpty()
                            if (current.isNotBlank() && !current.equals("about:blank", ignoreCase = true)) {
                                existing.reload()
                            } else {
                                val tab = state.allTabs.find { it.id == command.tabId } ?: state.tabs.find { it.id == command.tabId }
                                if (tab != null && tab.url.isNotBlank() && tab.url != "about:blank") {
                                    existing.loadUrl(tab.url)
                                }
                            }
                        } else {
                            val tab = state.allTabs.find { it.id == command.tabId } ?: state.tabs.find { it.id == command.tabId }
                            if (tab != null && tab.url.isNotBlank() && tab.url != "about:blank") {
                                val created = geckoPool.getOrCreate(tab.id, tab.workspaceId, tab.isIncognito)
                                created.setDesktopMode(webPrefsFor(tab, state.workspaces, tab.workspaceId).desktopUa)
                                created.loadUrl(tab.url)
                            }
                        }
                        return@collect
                    }
                    else -> Unit
                }
                val activeId = state.activeTabId ?: return@collect
                val currentTab = state.allTabs.find { it.id == activeId } ?: state.tabs.find { it.id == activeId }
                val activeWorkspaceId = currentTab?.workspaceId ?: state.activeWorkspaceId
                when (command) {
                    is NavigationCommand.LoadUrl -> {
                        val targetTab = currentTab?.let { if (it.url == command.url) it else it.copy(url = command.url) }
                        val targetPrefs = webPrefsFor(targetTab, state.workspaces, activeWorkspaceId)
                        val controller = geckoPool.getOrCreate(activeId, activeWorkspaceId, currentTab?.isIncognito ?: false)
                        controller.setDesktopMode(targetPrefs.desktopUa)
                        controller.loadUrl(command.url)
                    }
                    is NavigationCommand.GoBack -> geckoPool.getGeckoController(activeId)?.goBack()
                    is NavigationCommand.StopLoading -> geckoPool.getGeckoController(activeId)?.stop()
                    is NavigationCommand.ExitFullscreen -> geckoPool.getGeckoController(activeId)?.exitFullscreen()
                    else -> Unit
                }
                return@collect
            }
            if (command is NavigationCommand.DropWebView) {
                dropWebView(webViewPool, command.tabId)
                return@collect
            }
            if (command is NavigationCommand.GoBackInTab) {
                webViewPool.getWebView(command.tabId)?.goBackPastBlockPages()
                return@collect
            }
            if (command is NavigationCommand.ReloadTab) {
                val state = viewModel.uiState.value
                // A tab closed since the request has nothing to reload.
                val tab = state.allTabs.find { it.id == command.tabId } ?: state.tabs.find { it.id == command.tabId } ?: return@collect
                val failedUrl = state.certificateErrorsByTab[command.tabId]?.failedUrl
                val isActive = command.tabId == state.activeTabId
                reloadTab(webViewPool, command.tabId, tab.url, isActive, failedUrl, isIncognito = tab.isIncognito) {
                    val profile = profileNameFor(tab, state.workspaces, tab.workspaceId)
                    webViewPool.getOrCreateWebView(command.tabId, context, profile, webPrefsFor(tab, state.workspaces, tab.workspaceId))
                }
                return@collect
            }
            val activeId = viewModel.uiState.value.activeTabId ?: return@collect
            val currentTab = viewModel.uiState.value.allTabs.find { it.id == activeId } ?: viewModel.uiState.value.tabs.find { it.id == activeId }
            val activeWorkspaceId = currentTab?.workspaceId ?: viewModel.uiState.value.activeWorkspaceId
            val profileName = profileNameFor(currentTab, viewModel.uiState.value.workspaces, activeWorkspaceId)
            when (command) {
                is NavigationCommand.LoadUrl -> {
                    val targetTab = currentTab?.let { if (it.url == command.url) it else it.copy(url = command.url) }
                    val targetPrefs = webPrefsFor(targetTab, viewModel.uiState.value.workspaces, activeWorkspaceId)
                    val existing = webViewPool.getWebView(activeId)
                    val webView = if (existing != null) {
                        webViewPool.applyWebPrefs(existing, targetPrefs)
                        existing
                    } else {
                        webViewPool.getOrCreateWebView(activeId, context, profileName, targetPrefs)
                    }
                    val isFresh = (webView as? com.jestk.browser.engine.NestedWebView)?.loadedUrl.isNullOrEmpty()
                    if (!(isFresh && webViewPool.restoreSavedState(activeId, webView, command.url))) {
                        com.jestk.browser.engine.JestkWebViewClient.loadUrlOrHandleExternal(webView, command.url)
                    }
                }

                is NavigationCommand.GoBack -> {
                    webViewPool.getWebView(activeId)?.goBackPastBlockPages()
                }

                is NavigationCommand.StopLoading -> {
                    webViewPool.getWebView(activeId)?.stopLoading()
                }

                is NavigationCommand.ExitFullscreen -> {
                    val activeId = viewModel.uiState.value.activeTabId
                    val webView = activeId?.let { webViewPool.getWebView(it) }
                    (webView?.webChromeClient as? JestkWebChromeClient)?.onHideCustomView()
                    try {
                        webView?.evaluateJavascript(
                            "(function(){ if (document.exitFullscreen) document.exitFullscreen(); else if (document.webkitExitFullscreen) document.webkitExitFullscreen(); })()",
                            null,
                        )
                    } catch (_: Exception) {
                    }
                }

                is NavigationCommand.DropWebView, is NavigationCommand.ReloadTab, is NavigationCommand.GoBackInTab,
                is NavigationCommand.ExitApp, NavigationCommand.ReturnToCallerApp, is NavigationCommand.OpenStorePage,
                is NavigationCommand.PinShortcut -> {
                    Unit
                }
            }
        }
    }
}
