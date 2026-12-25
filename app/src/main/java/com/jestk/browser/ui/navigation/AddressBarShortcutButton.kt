package com.jestk.browser.ui.navigation

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jestk.browser.JestkApplication
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.ui.overlays.QuickExtensionsBarSheet
import com.jestk.browser.ui.screens.AddressBarShortcut
import com.jestk.browser.ui.screens.AddressBarShortcutStore
import com.jestk.browser.ui.screens.BrowserEnginePreferenceStore
import com.jestk.browser.ui.screens.SettingsCategory
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.GoBackInTab
import com.jestk.browser.ui.viewmodel.OpenSettingsCategory
import com.jestk.browser.ui.viewmodel.ReloadTab

/** Dispatches the user's selected address-bar corner shortcut action for [tabId]. */
internal fun executeAddressBarShortcut(
    shortcut: AddressBarShortcut,
    tabId: String?,
    context: Context,
    onEvent: (BrowserUiEvent) -> Unit,
    onOpenQuickExtensions: () -> Unit,
) {
    when (shortcut) {
        AddressBarShortcut.HOME -> onEvent(BrowserUiEvent.LoadUrl(""))
        AddressBarShortcut.BACK -> tabId?.let { onEvent(GoBackInTab(it)) }
        AddressBarShortcut.FORWARD -> {
            if (tabId == null) return
            val container = (context.applicationContext as? JestkApplication)?.container
            if (BrowserEnginePreferenceStore.load(context) == BrowserEngineType.GECKOVIEW) {
                container?.geckoSessionPool?.getGeckoController(tabId)?.goForward()
            } else {
                val wv = container?.webViewPool?.getWebView(tabId)
                if (wv != null && wv.canGoForward()) wv.goForward()
            }
        }
        AddressBarShortcut.NEW_TAB -> onEvent(BrowserUiEvent.OpenNewTab(""))
        AddressBarShortcut.REFRESH -> tabId?.let { onEvent(ReloadTab(it)) }
        AddressBarShortcut.EXTENSION -> onOpenQuickExtensions()
        AddressBarShortcut.FAVORITES -> onEvent(BrowserUiEvent.OpenFavorites)
    }
}

/**
 * Customizable right-corner shortcut icon shared by both [UnifiedBottomBar] (top/bottom dock strip)
 * and [AddressBar], so the chosen shortcut is always visible regardless of dock layout.
 */
@Composable
internal fun AddressBarShortcutButton(
    tabId: String?,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val context = LocalContext.current
    AddressBarShortcutStore.load(context)
    val shortcut by AddressBarShortcutStore.shortcut.collectAsState()
    var showQuickExtensions by remember { mutableStateOf(false) }

    IconButton(
        onClick = {
            executeAddressBarShortcut(
                shortcut = shortcut,
                tabId = tabId,
                context = context,
                onEvent = onEvent,
                onOpenQuickExtensions = { showQuickExtensions = true },
            )
        },
        modifier = modifier.size(40.dp).testTag("address_bar_corner_shortcut"),
    ) {
        Icon(
            imageVector = shortcut.icon,
            contentDescription = stringResource(shortcut.labelRes),
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }

    if (showQuickExtensions) {
        QuickExtensionsBarSheet(
            onManageExtensions = {
                showQuickExtensions = false
                onEvent(OpenSettingsCategory(SettingsCategory.EXTENSIONS))
            },
            onDismiss = { showQuickExtensions = false },
        )
    }
}
