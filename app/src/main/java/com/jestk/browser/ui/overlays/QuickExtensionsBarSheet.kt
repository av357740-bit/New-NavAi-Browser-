package com.jestk.browser.ui.overlays

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.JestkApplication
import com.jestk.browser.R
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.gecko.extensions.GeckoExtensionManager
import com.jestk.browser.engine.gecko.extensions.StarterExtensionCatalog
import com.jestk.browser.ui.components.ExtensionIconView
import com.jestk.browser.ui.screens.SettingsCategory
import com.jestk.browser.ui.theme.LocalProstoTypography
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.OpenSettingsCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** State machine matching the user's Extensions Panel specification (`closed -> list -> popup`). */
internal sealed interface ExtensionsPanelState {
    data object List : ExtensionsPanelState
    data class Popup(val extensionId: String) : ExtensionsPanelState
}

/** Formats badge text per spec: hides blank values and truncates text longer than 2 chars with `…`. */
internal fun formatExtensionBadgeText(raw: String?): String? {
    val clean = raw?.trim().orEmpty()
    if (clean.isEmpty()) return null
    return if (clean.length <= 2) clean else "${clean.take(2)}…"
}

/**
 * Root-level host that always pins the slim Extensions strip to the **very bottom** of the screen
 * regardless of whether the user uses a top or bottom address bar.
 */
@Composable
internal fun QuickExtensionsBarHost(
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isVisible by QuickExtensionsPanelController.isVisible.collectAsState()
    if (!isVisible) return

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = slideInVertically(tween(180)) { it } + fadeIn(tween(150)),
            exit = slideOutVertically(tween(150)) { it } + fadeOut(tween(120)),
        ) {
            QuickExtensionsBarSheet(
                onManageExtensions = {
                    QuickExtensionsPanelController.dismiss()
                    onEvent(OpenSettingsCategory(SettingsCategory.EXTENSIONS))
                },
                onDismiss = QuickExtensionsPanelController::dismiss,
            )
        }
    }
}

/**
 * Slim bottom Extensions strip matching the user's reference screenshot:
 * - Single compact `52.dp` row pinned flush to the bottom edge (above system nav bar).
 * - Left outward-arrows icon (`OpenInFull`) collapses the strip back into the Extensions button.
 * - Center horizontally scrollable row of genuine decoded extension icons with badge counters.
 * - Right sliders icon (`Tune`) opens the Manage Extensions screen.
 */
@Composable
internal fun QuickExtensionsBarSheet(
    onManageExtensions: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = remember(context) {
        (context.applicationContext as? JestkApplication)?.container
    }
    val manager = container?.extensionManager
    val geckoManager = manager as? GeckoExtensionManager
    val fallback = remember { MutableStateFlow(emptyList<BrowserExtensionSummary>()) }
    val fallbackIcons = remember { MutableStateFlow(emptyMap<String, Bitmap>()) }
    val installed by (manager?.extensions ?: fallback).collectAsState()
    val icons by (geckoManager?.icons ?: fallbackIcons).collectAsState()
    var panelState by remember { mutableStateOf<ExtensionsPanelState>(ExtensionsPanelState.List) }

    LaunchedEffect(geckoManager) {
        geckoManager?.loadCachedFromRepository()
    }

    BackHandler {
        when (panelState) {
            is ExtensionsPanelState.Popup -> panelState = ExtensionsPanelState.List
            ExtensionsPanelState.List -> onDismiss()
        }
    }

    LaunchedEffect(installed, panelState) {
        val currentPopup = panelState as? ExtensionsPanelState.Popup ?: return@LaunchedEffect
        if (installed.none { it.id == currentPopup.extensionId }) {
            panelState = ExtensionsPanelState.List
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        AnimatedContent(
            targetState = panelState,
            transitionSpec = {
                (slideInVertically(tween(200)) { it / 2 } + fadeIn(tween(160))) togetherWith
                    (slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(130)))
            },
            label = "ExtensionsPanelTransition",
        ) { state ->
            when (state) {
                ExtensionsPanelState.List -> {
                    ExtensionsPanelStrip(
                        installed = installed,
                        icons = icons,
                        onCollapseStrip = onDismiss,
                        onOpenManager = {
                            onDismiss()
                            onManageExtensions()
                        },
                        onSelectExtension = { ext ->
                            panelState = ExtensionsPanelState.Popup(ext.id)
                        },
                        onOpenStore = {
                            onDismiss()
                            container?.extensionInstallCoordinator?.resolveTabOpener(
                                StarterExtensionCatalog.amoSearchUrl(""),
                            ) ?: onManageExtensions()
                        },
                    )
                }

                is ExtensionsPanelState.Popup -> {
                    val ext = installed.firstOrNull { it.id == state.extensionId }
                    if (ext != null) {
                        ExtensionPopupSheetView(
                            extension = ext,
                            iconBitmap = icons[ext.id],
                            optionsUrl = geckoManager?.resolveOptionsUrl(ext.id),
                            onBackToList = { panelState = ExtensionsPanelState.List },
                            onOpenInTab = { url ->
                                onDismiss()
                                container?.extensionInstallCoordinator?.resolveTabOpener(url)
                                    ?: onManageExtensions()
                            },
                            onEnableExtension = {
                                scope.launch { manager?.setEnabled(ext.id, true) }
                            },
                            onManageExtensions = {
                                onDismiss()
                                onManageExtensions()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtensionsPanelStrip(
    installed: List<BrowserExtensionSummary>,
    icons: Map<String, Bitmap>,
    onCollapseStrip: () -> Unit,
    onOpenManager: () -> Unit,
    onSelectExtension: (BrowserExtensionSummary) -> Unit,
    onOpenStore: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onCollapseStrip,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInFull,
                        contentDescription = stringResource(R.string.extensions_popup_close),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (installed.isEmpty()) {
                    Row(
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.extensions_panel_empty_title),
                            style = LocalProstoTypography.current.bodySm,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onOpenStore) {
                            Text(
                                text = stringResource(R.string.extensions_panel_open_store),
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        installed.forEach { ext ->
                            val badgeText = formatExtensionBadgeText(ext.action?.badgeText)
                            val badgeColor = ext.action?.badgeBackgroundColorArgb?.let { Color(it) }
                                ?: MaterialTheme.colorScheme.error
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .alpha(if (ext.enabled) 1f else 0.4f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) { onSelectExtension(ext) },
                                contentAlignment = Alignment.Center,
                            ) {
                                ExtensionIconView(
                                    extensionId = ext.id,
                                    extensionName = ext.name,
                                    bitmap = icons[ext.id],
                                    size = 28.dp,
                                )
                                if (badgeText != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 2.dp, end = 2.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor)
                                            .padding(horizontal = 4.dp, vertical = 0.5.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = badgeText,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                IconButton(
                    onClick = onOpenManager,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.extensions_quick_bar_manage),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtensionPopupSheetView(
    extension: BrowserExtensionSummary,
    iconBitmap: Bitmap?,
    optionsUrl: String?,
    onBackToList: () -> Unit,
    onOpenInTab: (String) -> Unit,
    onEnableExtension: () -> Unit,
    onManageExtensions: () -> Unit,
) {
    var isLoading by remember(extension.id) { mutableStateOf(extension.enabled) }
    LaunchedEffect(extension.id, extension.enabled) {
        if (extension.enabled) {
            delay(350)
            isLoading = false
        }
    }

    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.87f),
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExtensionIconView(
                    extensionId = extension.id,
                    extensionName = extension.name,
                    bitmap = iconBitmap,
                    size = 28.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = extension.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        if (!optionsUrl.isNullOrBlank()) {
                            onOpenInTab(optionsUrl)
                        } else {
                            onManageExtensions()
                        }
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = stringResource(R.string.extensions_panel_open_in_tab),
                    )
                }
            }
            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!extension.enabled) {
                    Text(
                        text = stringResource(R.string.extensions_panel_disabled_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onEnableExtension) {
                        Text(stringResource(R.string.extensions_panel_enable))
                    }
                } else {
                    Text(
                        text = stringResource(R.string.extensions_panel_popup_fallback),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onBackToList) {
                            Text(stringResource(R.string.extensions_popup_close))
                        }
                        Button(
                            onClick = {
                                if (!optionsUrl.isNullOrBlank()) {
                                    onOpenInTab(optionsUrl)
                                } else {
                                    onManageExtensions()
                                }
                            },
                        ) {
                            Text(stringResource(R.string.extensions_panel_open_in_tab))
                        }
                    }
                }
            }
        }
    }
}
