package com.jestk.browser.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.jestk.browser.ui.components.AddressBarCapsuleHeight
import com.jestk.browser.ui.festive.festiveGarland
import com.jestk.browser.ui.festive.festivePillLift
import com.jestk.browser.ui.overlays.QuickExtensionsBarSheet
import com.jestk.browser.ui.screens.AddressBarShortcut
import com.jestk.browser.ui.screens.AddressBarShortcutStore
import com.jestk.browser.ui.screens.SettingsCategory
import com.jestk.browser.ui.theme.LocalIsDarkTheme
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.GoBackInTab
import com.jestk.browser.ui.viewmodel.OpenSettingsCategory
import com.jestk.browser.ui.viewmodel.ReloadTab
import com.jestk.browser.util.LocalVibrationFeedback

/**
 * The active tab on its own bar with the user's customizable left-corner shortcut
 * ([AddressBarShortcutStore]: Home, Back, Forward, New Tab, Refresh, Extension, Favorites).
 */
@Composable
fun AddressBar(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalIsDarkTheme.current,
) {
    val tab = uiState.activeTab ?: return
    val context = LocalContext.current
    val vibration = LocalVibrationFeedback.current
    AddressBarShortcutStore.load(context)
    val shortcut by AddressBarShortcutStore.shortcut.collectAsState()
    var showQuickExtensions by remember { mutableStateOf(false) }

    key(tab.id) {
        var menuExpanded by remember { mutableStateOf(false) }
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(AddressBarCapsuleHeight)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .semantics { testTagsAsResourceId = true }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    when (shortcut) {
                        AddressBarShortcut.HOME -> onEvent(BrowserUiEvent.LoadUrl(""))
                        AddressBarShortcut.BACK -> onEvent(GoBackInTab(tab.id))
                        AddressBarShortcut.FORWARD -> {
                            val container = (context.applicationContext as? com.jestk.browser.JestkApplication)?.container
                            if (com.jestk.browser.ui.screens.BrowserEnginePreferenceStore.load(context) ==
                                com.jestk.browser.engine.core.BrowserEngineType.GECKOVIEW
                            ) {
                                container?.geckoSessionPool?.getGeckoController(tab.id)?.goForward()
                            } else {
                                val wv = container?.webViewPool?.getWebView(tab.id)
                                if (wv != null && wv.canGoForward()) wv.goForward()
                            }
                        }
                        AddressBarShortcut.NEW_TAB -> onEvent(BrowserUiEvent.OpenNewTab(""))
                        AddressBarShortcut.REFRESH -> onEvent(ReloadTab(tab.id))
                        AddressBarShortcut.EXTENSION -> showQuickExtensions = true
                        AddressBarShortcut.FAVORITES -> onEvent(BrowserUiEvent.OpenFavorites)
                    }
                },
                modifier = Modifier.size(40.dp).testTag("address_bar_corner_shortcut"),
            ) {
                Icon(
                    imageVector = shortcut.icon,
                    contentDescription = stringResource(shortcut.labelRes),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                TabPill(
                    tab = tab,
                    uiState = uiState,
                    onEvent = onEvent,
                    isDark = isDark,
                    menuExpanded = menuExpanded,
                    onMenuDismiss = { menuExpanded = false },
                    onLongClick = {
                        vibration.confirm()
                        menuExpanded = true
                    },
                    modifier =
                        Modifier
                            .festivePillLift()
                            .fillMaxWidth()
                            .testTag("address_bar")
                            .festiveGarland(),
                )
            }
        }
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
