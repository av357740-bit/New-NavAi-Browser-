package com.jestk.browser.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jestk.browser.JestkApplication
import com.jestk.browser.R
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.gecko.extensions.GeckoExtensionManager
import com.jestk.browser.ui.theme.LocalProstoTypography
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Compact bottom extensions bar opened from the Address Bar corner puzzle-piece button
 * (matching user reference screenshots 3 & 4): shows installed extensions with live badge counts
 * and a quick gear icon opening the full Extensions Manager.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickExtensionsBarSheet(
    onManageExtensions: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val manager = remember(context) {
        (context.applicationContext as? JestkApplication)?.container?.extensionManager
    }
    val geckoManager = manager as? GeckoExtensionManager
    val fallback = remember { MutableStateFlow(emptyList<BrowserExtensionSummary>()) }
    val installed by (manager?.extensions ?: fallback).collectAsState()
    com.jestk.browser.ui.screens.BrowserEnginePreferenceStore.load(context)
    val activeEngine by com.jestk.browser.ui.screens.BrowserEnginePreferenceStore.engine.collectAsState()

    LaunchedEffect(geckoManager) {
        geckoManager?.loadCachedFromRepository()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.extensions_title),
                    style = LocalProstoTypography.current.headlineSm,
                )
                IconButton(onClick = onManageExtensions) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.extensions_quick_bar_manage),
                    )
                }
            }
            if (activeEngine != com.jestk.browser.engine.core.BrowserEngineType.GECKOVIEW) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        com.jestk.browser.ui.screens.BrowserEnginePreferenceStore.save(
                            context,
                            com.jestk.browser.engine.core.BrowserEngineType.GECKOVIEW,
                        )
                    },
                ) {
                    Text(stringResource(R.string.extensions_switch_to_gecko))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (installed.isEmpty()) {
                Text(
                    text = stringResource(R.string.extensions_quick_bar_empty),
                    style = LocalProstoTypography.current.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onManageExtensions) {
                    Text(stringResource(R.string.extensions_quick_bar_manage))
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    installed.forEach { ext ->
                        Column(
                            modifier = Modifier
                                .widthIn(min = 64.dp, max = 88.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button) {
                                    onDismiss()
                                    val optionsUrl = geckoManager?.resolveOptionsUrl(ext.id)
                                    if (!optionsUrl.isNullOrBlank()) {
                                        (context.applicationContext as? JestkApplication)
                                            ?.container?.extensionInstallCoordinator?.resolveTabOpener(optionsUrl)
                                    } else {
                                        onManageExtensions()
                                    }
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BadgedBox(
                                badge = {
                                    val badgeText = ext.action?.badgeText
                                    if (!badgeText.isNullOrBlank()) {
                                        Badge { Text(badgeText, maxLines = 1) }
                                    }
                                },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Extension,
                                        contentDescription = ext.name,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = ext.name,
                                style = LocalProstoTypography.current.labelSm.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = onManageExtensions,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.extensions_quick_bar_manage),
                        )
                    }
                }
            }
        }
    }
}
