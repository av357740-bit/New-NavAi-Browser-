package com.jestk.browser.ui.screens.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.core.ExtensionInstallError
import com.jestk.browser.engine.gecko.extensions.StarterExtensionCatalog
import com.jestk.browser.engine.gecko.extensions.StarterExtensionEntry
import com.jestk.browser.ui.components.ProstoSwitchRow
import com.jestk.browser.ui.screens.ScreenBackButton
import com.jestk.browser.ui.screens.ScreenTitle

/**
 * Full-screen Material 3 Extensions Manager (Phase 4.3).
 *
 * Uses flexible wrapping layouts with zero fixed heights around text so `fontScale 1.3` and
 * dark/light themes stay crisp without blur effects.
 */
@Composable
fun ExtensionsScreen(
    installedExtensions: List<BrowserExtensionSummary>,
    activeEngine: BrowserEngineType,
    onBack: () -> Unit,
    onInstallFromCatalog: (StarterExtensionEntry) -> Unit,
    onInstallFromXpiPicker: () -> Unit,
    onBrowseAmo: (String) -> Unit,
    onToggleEnabled: (extensionId: String, enabled: Boolean) -> Unit,
    onTogglePrivate: (extensionId: String, allowed: Boolean) -> Unit,
    onTogglePin: (extensionId: String, pinned: Boolean) -> Unit,
    onOpenOptions: (extensionId: String) -> Unit,
    onCheckUpdate: (extensionId: String) -> Unit,
    onUninstall: (extensionId: String) -> Unit,
    modifier: Modifier = Modifier,
    catalogEntries: List<StarterExtensionEntry> = StarterExtensionCatalog.TOP_EXTENSIONS,
    activePageUrl: String? = null,
    lastInstallError: ExtensionInstallError? = null,
    onDismissError: () -> Unit = {},
    onSwitchToGeckoView: (() -> Unit)? = null,
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(searchQuery, installedExtensions, catalogEntries) {
        filterExtensions(searchQuery, installedExtensions, catalogEntries)
    }
    val installedIds = remember(installedExtensions) {
        installedExtensions.map { it.id }.toSet()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ScreenBackButton(onClick = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenTitle(
                    title = stringResource(R.string.extensions_title),
                    note = stringResource(R.string.extensions_count_label, installedExtensions.size),
                )
            }

            if (activeEngine != BrowserEngineType.GECKOVIEW) {
                item {
                    InfoBannerCard(
                        text = stringResource(R.string.extensions_engine_note),
                        isError = false,
                        actionLabel = if (onSwitchToGeckoView != null) stringResource(R.string.extensions_switch_to_gecko) else null,
                        onDismiss = onSwitchToGeckoView,
                    )
                }
            }

            if (isChromeWebStoreUrl(activePageUrl)) {
                item {
                    ChromeWebStoreHelperCard(
                        onSearchAmo = { onBrowseAmo(StarterExtensionCatalog.amoSearchUrl(searchQuery)) },
                    )
                }
            }

            if (lastInstallError != null) {
                item {
                    InfoBannerCard(
                        text = stringResource(lastInstallError.messageRes()),
                        isError = true,
                        onDismiss = onDismissError,
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.extensions_search_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onBrowseAmo(StarterExtensionCatalog.amoSearchUrl(searchQuery)) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.extensions_browse_amo))
                    }
                    OutlinedButton(
                        onClick = onInstallFromXpiPicker,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.extensions_install_xpi))
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.extensions_section_installed),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (filtered.installed.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.extensions_empty_installed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                items(filtered.installed, key = { it.id }) { ext ->
                    InstalledExtensionCard(
                        extension = ext,
                        onToggleEnabled = { onToggleEnabled(ext.id, it) },
                        onTogglePrivate = { onTogglePrivate(ext.id, it) },
                        onTogglePin = { onTogglePin(ext.id, it) },
                        onOpenOptions = { onOpenOptions(ext.id) },
                        onCheckUpdate = { onCheckUpdate(ext.id) },
                        onUninstall = { onUninstall(ext.id) },
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.extensions_section_catalog),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            items(filtered.catalog, key = { "catalog_${it.id}" }) { entry ->
                CatalogExtensionCard(
                    entry = entry,
                    isInstalled = entry.id in installedIds,
                    onInstall = { onInstallFromCatalog(entry) },
                )
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledExtensionCard(
    extension: BrowserExtensionSummary,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePrivate: (Boolean) -> Unit,
    onTogglePin: (Boolean) -> Unit,
    onOpenOptions: () -> Unit,
    onCheckUpdate: () -> Unit,
    onUninstall: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProstoSwitchRow(
                checked = extension.enabled,
                onCheckedChange = onToggleEnabled,
            ) {
                ExtensionAvatar(name = extension.name)
                Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = extension.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (extension.isBuiltIn) {
                            BadgePill(text = stringResource(R.string.extensions_builtin_badge))
                        }
                    }
                    Text(
                        text = extension.version,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!extension.isBuiltIn) {
                ProstoSwitchRow(
                    checked = extension.allowPrivateBrowsing,
                    onCheckedChange = onTogglePrivate,
                ) {
                    Text(
                        text = stringResource(R.string.extensions_allow_private),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = { onTogglePin(!extension.pinnedToMenu) }) {
                    Text(
                        stringResource(
                            if (extension.pinnedToMenu) R.string.extensions_unpin_menu
                            else R.string.extensions_pin_menu,
                        ),
                    )
                }
                TextButton(onClick = onOpenOptions) {
                    Text(stringResource(R.string.extensions_options))
                }
                if (!extension.isBuiltIn) {
                    TextButton(onClick = onCheckUpdate) {
                        Text(stringResource(R.string.extensions_update))
                    }
                    TextButton(onClick = onUninstall) {
                        Text(
                            text = stringResource(R.string.extensions_uninstall),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogExtensionCard(
    entry: StarterExtensionEntry,
    isInstalled: Boolean,
    onInstall: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExtensionAvatar(name = entry.name)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = entry.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isInstalled) {
                BadgePill(text = stringResource(R.string.extensions_installed_badge))
            } else {
                OutlinedButton(onClick = onInstall) {
                    Text(stringResource(R.string.extensions_install_button))
                }
            }
        }
    }
}

@Composable
private fun ChromeWebStoreHelperCard(
    onSearchAmo: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.extensions_chrome_store_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = stringResource(R.string.extensions_chrome_store_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            TextButton(onClick = onSearchAmo) {
                Text(stringResource(R.string.extensions_chrome_store_action))
            }
        }
    }
}

@Composable
private fun InfoBannerCard(
    text: String,
    isError: Boolean,
    actionLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.surfaceContainerHighest
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f),
            )
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text(actionLabel ?: stringResource(R.string.extensions_popup_close), color = fg)
                }
            }
        }
    }
}

@Composable
private fun ExtensionAvatar(name: String) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun BadgePill(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
