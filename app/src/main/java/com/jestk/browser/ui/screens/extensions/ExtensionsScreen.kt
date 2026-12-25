package com.jestk.browser.ui.screens.extensions

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.R
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.core.ExtensionInstallError
import com.jestk.browser.engine.gecko.extensions.StarterExtensionCatalog
import com.jestk.browser.engine.gecko.extensions.StarterExtensionEntry
import com.jestk.browser.ui.components.ExtensionIconView

/**
 * Full-screen Manage Extensions screen styled after the user's reference screenshots:
 * clean centered header with `Beta` pill, pill search bar, single grouped card listing installed
 * extensions (`icon | name | On/Off | handle`), and tapping a row opens [ExtensionActionBottomSheet].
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
    installedIcons: Map<String, Bitmap> = emptyMap(),
    catalogEntries: List<StarterExtensionEntry> = StarterExtensionCatalog.TOP_EXTENSIONS,
    activePageUrl: String? = null,
    lastInstallError: ExtensionInstallError? = null,
    onDismissError: () -> Unit = {},
    onSwitchToGeckoView: (() -> Unit)? = null,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedExtensionId by remember { mutableStateOf<String?>(null) }
    val filtered = remember(searchQuery, installedExtensions, catalogEntries) {
        filterExtensions(searchQuery, installedExtensions, catalogEntries)
    }
    val installedIds = remember(installedExtensions) {
        installedExtensions.map { it.id }.toSet()
    }
    val selectedExtension = selectedExtensionId?.let { id ->
        installedExtensions.firstOrNull { it.id == id }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.extensions_popup_close),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.extensions_manage_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.size(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = stringResource(R.string.extensions_beta_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.size(44.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.extensions_search_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (activeEngine != BrowserEngineType.GECKOVIEW) {
                item {
                    InfoBannerCard(
                        text = stringResource(R.string.extensions_engine_note),
                        isError = false,
                        actionLabel = if (onSwitchToGeckoView != null) {
                            stringResource(R.string.extensions_switch_to_gecko)
                        } else null,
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
                    text = stringResource(R.string.extensions_section_installed).uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.6.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                )
            }

            if (filtered.installed.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.extensions_empty_installed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            filtered.installed.forEachIndexed { index, ext ->
                                InstalledExtensionRow(
                                    extension = ext,
                                    iconBitmap = installedIcons[ext.id],
                                    onClick = { selectedExtensionId = ext.id },
                                )
                                if (index < filtered.installed.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.extensions_experimental_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }

            item {
                Text(
                    text = stringResource(R.string.extensions_section_catalog).uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.6.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, top = 10.dp),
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

    if (selectedExtension != null) {
        ExtensionActionBottomSheet(
            extension = selectedExtension,
            iconBitmap = installedIcons[selectedExtension.id],
            onDismiss = { selectedExtensionId = null },
            onToggleEnabled = { onToggleEnabled(selectedExtension.id, it) },
            onTogglePrivate = { onTogglePrivate(selectedExtension.id, it) },
            onTogglePin = { onTogglePin(selectedExtension.id, it) },
            onOpenOptions = { onOpenOptions(selectedExtension.id) },
            onCheckUpdate = { onCheckUpdate(selectedExtension.id) },
            onUninstall = { onUninstall(selectedExtension.id) },
        )
    }
}

@Composable
private fun InstalledExtensionRow(
    extension: BrowserExtensionSummary,
    iconBitmap: Bitmap?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExtensionIconView(
            extensionId = extension.id,
            extensionName = extension.name,
            bitmap = iconBitmap,
            size = 28.dp,
        )
        Text(
            text = extension.name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(
                if (extension.enabled) R.string.extensions_status_on
                else R.string.extensions_status_off,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = if (extension.enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.DragIndicator,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExtensionIconView(
                extensionId = entry.id,
                extensionName = entry.name,
                size = 34.dp,
            )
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
private fun ChromeWebStoreHelperCard(onSearchAmo: () -> Unit) {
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
