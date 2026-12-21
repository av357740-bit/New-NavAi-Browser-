// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.ui.overlays.PageActionsSheetHost
import com.jestk.browser.ui.overlays.ShieldSheetHost
import com.jestk.browser.ui.overlays.TranslateSheetHost
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.util.DefaultBrowserHelper

/**
 * Screen-level host for modal sheets sharing a single coroutine scope that outlives
 * individual sheet compositions so auto-dismiss animations finish cleanly before
 * opening the next sheet or navigating.
 */
@Composable
internal fun AppSheetHosts(
    uiState: BrowserUiState,
    webViewPool: WebViewPool,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val sheetScope = rememberCoroutineScope()
    val launcherContext = LocalContext.current
    val defaultBrowserLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            onEvent(
                BrowserUiEvent.UpdateDefaultBrowserStatus(
                    DefaultBrowserHelper.isDefaultBrowser(launcherContext),
                ),
            )
        }

    PageActionsSheetHost(
        uiState = uiState,
        webViewPool = webViewPool,
        sheetScope = sheetScope,
        onSetDefaultBrowser = {
            DefaultBrowserHelper.openDefaultBrowserSettings(launcherContext, defaultBrowserLauncher)
        },
        onEvent = onEvent,
    )
    TranslateSheetHost(
        uiState = uiState,
        webViewPool = webViewPool,
        sheetScope = sheetScope,
        onEvent = onEvent,
    )
    ShieldSheetHost(
        uiState = uiState,
        sheetScope = sheetScope,
        onEvent = onEvent,
    )
}
