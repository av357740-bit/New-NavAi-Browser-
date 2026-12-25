package com.jestk.browser.ui.navigation

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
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
    onToggleQuickExtensions: () -> Unit,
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
        AddressBarShortcut.EXTENSION -> onToggleQuickExtensions()
        AddressBarShortcut.FAVORITES -> onEvent(BrowserUiEvent.OpenFavorites)
    }
}

/**
 * Customizable right-corner shortcut icon shared by both [UnifiedBottomBar] and [AddressBar].
 * Displays outlined puzzle when closed and accent-filled highlight when the Extensions Panel is open.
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

    val isExtensionsOpen = showQuickExtensions && shortcut == AddressBarShortcut.EXTENSION
    val displayIcon = when (shortcut) {
        AddressBarShortcut.EXTENSION ->
            if (isExtensionsOpen) Icons.Filled.Extension else Icons.Outlined.Extension
        else -> shortcut.icon
    }
    val iconTint = if (isExtensionsOpen) MaterialTheme.colorScheme.onPrimary else tint
    val bgModifier = if (isExtensionsOpen) {
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
    } else {
        Modifier
    }

    IconButton(
        onClick = {
            executeAddressBarShortcut(
                shortcut = shortcut,
                tabId = tabId,
                context = context,
                onEvent = onEvent,
                onToggleQuickExtensions = { showQuickExtensions = !showQuickExtensions },
            )
        },
        modifier = modifier
            .size(48.dp)
            .then(bgModifier)
            .semantics {
                if (shortcut == AddressBarShortcut.EXTENSION) {
                    stateDescription = if (isExtensionsOpen) "expanded" else "collapsed"
                }
            }
            .testTag("address_bar_corner_shortcut"),
    ) {
        Icon(
            imageVector = displayIcon,
            contentDescription = stringResource(shortcut.labelRes),
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
    }

    if (showQuickExtensions) {
        Popup(
            alignment = Alignment.BottomCenter,
            onDismissRequest = { showQuickExtensions = false },
            properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true),
        ) {
            QuickExtensionsBarSheet(
                onManageExtensions = {
                    showQuickExtensions = false
                    onEvent(OpenSettingsCategory(SettingsCategory.EXTENSIONS))
                },
                onDismiss = { showQuickExtensions = false },
            )
        }
    }
}
