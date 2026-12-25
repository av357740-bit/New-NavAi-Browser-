package com.jestk.browser.ui.screens.extensions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.jestk.browser.JestkApplication
import com.jestk.browser.engine.core.ExtensionInstallError
import com.jestk.browser.engine.core.ExtensionInstallResult
import com.jestk.browser.engine.gecko.extensions.GeckoExtensionManager
import com.jestk.browser.ui.screens.BrowserEnginePreferenceStore
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Connects [ExtensionsScreen] to the app's lazy [GeckoExtensionManager], Android `.xpi` picker,
 * and tab navigation so the Extensions option works end-to-end inside the Android APK.
 */
@Composable
internal fun SettingsExtensionsHost(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) {
        (context.applicationContext as? JestkApplication)?.container?.extensionManager
    }
    val geckoManager = manager as? GeckoExtensionManager
    val fallbackFlow = remember { MutableStateFlow(emptyList<com.jestk.browser.engine.core.BrowserExtensionSummary>()) }
    val fallbackIcons = remember { MutableStateFlow(emptyMap<String, android.graphics.Bitmap>()) }
    val installed by (manager?.extensions ?: fallbackFlow).collectAsState()
    val installedIcons by (geckoManager?.icons ?: fallbackIcons).collectAsState()
    BrowserEnginePreferenceStore.load(context)
    val activeEngine by BrowserEnginePreferenceStore.engine.collectAsState()
    var lastError by remember { mutableStateOf<ExtensionInstallError?>(null) }

    LaunchedEffect(geckoManager) {
        geckoManager?.loadCachedFromRepository()
    }

    val xpiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null && manager != null) {
            scope.launch {
                val result = manager.installFromFile(uri.toString())
                lastError = (result as? ExtensionInstallResult.Failure)?.reason
            }
        }
    }

    ExtensionsScreen(
        installedExtensions = installed,
        installedIcons = installedIcons,
        activeEngine = activeEngine,
        onBack = onBack,
        onInstallFromCatalog = { entry ->
            if (manager == null) {
                lastError = ExtensionInstallError.UNSUPPORTED_PLATFORM
            } else {
                scope.launch {
                    val result = manager.installFromUrl(entry.downloadUrl)
                    lastError = (result as? ExtensionInstallResult.Failure)?.reason
                }
            }
        },
        onInstallFromXpiPicker = {
            xpiPicker.launch(arrayOf("application/x-xpinstall", "application/octet-stream", "*/*"))
        },
        onBrowseAmo = { url ->
            onEvent(BrowserUiEvent.DismissOverlay)
            onEvent(BrowserUiEvent.OpenNewTab(url = url))
        },
        onToggleEnabled = { id, enabled ->
            scope.launch { manager?.setEnabled(id, enabled) }
        },
        onTogglePrivate = { id, allowed ->
            scope.launch { manager?.setAllowedInPrivateBrowsing(id, allowed) }
        },
        onTogglePin = { id, pinned ->
            scope.launch { geckoManager?.setPinnedToMenu(id, pinned) }
        },
        onOpenOptions = { id ->
            val optionsUrl = geckoManager?.resolveOptionsUrl(id)
            if (!optionsUrl.isNullOrBlank()) {
                onEvent(BrowserUiEvent.DismissOverlay)
                onEvent(BrowserUiEvent.OpenNewTab(url = optionsUrl))
            } else {
                manager?.openOptions(id)
            }
        },
        onCheckUpdate = { id ->
            scope.launch {
                val result = manager?.checkForUpdate(id)
                lastError = (result as? ExtensionInstallResult.Failure)?.reason
            }
        },
        onUninstall = { id ->
            scope.launch { manager?.uninstall(id) }
        },
        activePageUrl = uiState.activeTab?.url,
        lastInstallError = lastError,
        onDismissError = { lastError = null },
        onSwitchToGeckoView = {
            BrowserEnginePreferenceStore.save(
                context,
                com.jestk.browser.engine.core.BrowserEngineType.GECKOVIEW,
            )
        },
        modifier = modifier,
    )
}
