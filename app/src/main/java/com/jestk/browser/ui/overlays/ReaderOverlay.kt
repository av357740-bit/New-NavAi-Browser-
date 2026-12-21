// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.domain.model.WebPrefs
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.reader.ReaderFontFamily
import com.jestk.browser.engine.reader.ReaderHtmlBuilder
import com.jestk.browser.engine.reader.ReaderOverlayState
import com.jestk.browser.engine.reader.ReaderPolicy
import com.jestk.browser.engine.reader.ReaderTheme
import com.jestk.browser.ui.theme.LocalProstoTypography
import kotlinx.coroutines.CoroutineScope

/**
 * Isolated full-screen Show Reader overlay with a compact bottom appearance sheet.
 * - Uses [WebViewPool.createReaderWebView] so incognito tabs keep their isolated profile and `web_prefs` tag.
 * - JavaScript remains disabled (`loadDataWithBaseURL`).
 * - Closes immediately if AI automation starts working.
 * - Closing returns to the exact underlying page without reloading (scroll preserved).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderOverlay(
    state: ReaderOverlayState,
    isSheetVisible: Boolean,
    webViewPool: WebViewPool,
    profileName: String?,
    webPrefs: WebPrefs?,
    onOpenSheet: () -> Unit,
    onCloseSheet: () -> Unit,
    onOpenReaderSettings: () -> Unit,
    onClose: () -> Unit,
    onUpdateAppearance: (ReaderTheme, Int, ReaderFontFamily) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sessionState by AiConnectorStore.sessionState.collectAsStateWithLifecycle()
    val pauseState by AiRunPauseController.state.collectAsStateWithLifecycle()
    val aiWorking = isAiCurrentlyWorking(sessionState, pauseState.isPaused)

    LaunchedEffect(aiWorking) {
        if (aiWorking) {
            onCloseSheet()
            onClose()
        }
    }

    DisposableEffect(state.tabId, webViewPool) {
        onDispose { webViewPool.releaseReaderWebView(state.tabId) }
    }

    if (aiWorking) return

    val sheetScope = rememberCoroutineScope()

    BackHandler(onBack = {
        if (isSheetVisible) onCloseSheet() else onClose()
    })

    val forumNote = if (state.isForumMainOnly) stringResource(R.string.reader_notice_forum_main_only) else null
    val html = remember(
        state.pageUrl,
        state.title,
        state.byline,
        state.siteName,
        state.contentHtml,
        state.theme,
        state.fontPercent,
        state.fontFamily,
        forumNote,
    ) {
        ReaderHtmlBuilder.build(
            title = state.title,
            byline = state.byline,
            siteName = state.siteName,
            contentHtml = state.contentHtml,
            theme = state.theme,
            fontPercent = state.fontPercent,
            forumNote = forumNote,
            fontFamily = state.fontFamily,
        )
    }

    val (surfaceBg, surfaceFg) = when (state.theme) {
        ReaderTheme.LIGHT -> Color(0xFFFFFFFF) to Color(0xFF1F2328)
        ReaderTheme.SEPIA -> Color(0xFFF4ECD8) to Color(0xFF3B2F2F)
        ReaderTheme.DARK -> Color(0xFF121212) to Color(0xFFEAEAEA)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("reader_overlay"),
    ) {
        ReaderTopBar(
            title = state.title,
            bg = surfaceBg,
            fg = surfaceFg,
            onOpenSheet = onOpenSheet,
            onClose = onClose,
        )

        AndroidView(
            factory = { ctx ->
                webViewPool.createReaderWebView(
                    tabId = state.tabId,
                    context = ctx,
                    profileName = profileName,
                    webPrefs = webPrefs,
                )
            },
            update = { webView ->
                val tagKey = "${state.pageUrl}|${state.theme}|${state.fontPercent}|${state.fontFamily}|${state.contentHtml.hashCode()}"
                if (webView.tag != tagKey) {
                    webView.tag = tagKey
                    webView.loadDataWithBaseURL(state.pageUrl, html, "text/html", "utf-8", null)
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
    }

    if (isSheetVisible) {
        ReaderAppearanceSheet(
            theme = state.theme,
            fontPercent = state.fontPercent,
            fontFamily = state.fontFamily,
            sheetScope = sheetScope,
            onUpdateAppearance = onUpdateAppearance,
            onOpenReaderSettings = onOpenReaderSettings,
            onDismiss = onCloseSheet,
        )
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    bg: Color,
    fg: Color,
    onOpenSheet: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(color = bg, modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp).testTag("reader_close_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.reader_exit),
                        tint = fg,
                    )
                }
                Text(
                    text = title.ifBlank { stringResource(R.string.page_actions_reader) },
                    style = LocalProstoTypography.current.headlineSm.copy(fontWeight = FontWeight.SemiBold),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                IconButton(onClick = onOpenSheet, modifier = Modifier.size(48.dp).testTag("reader_appearance_button")) {
                    Icon(
                        imageVector = Icons.Outlined.TextFields,
                        contentDescription = stringResource(R.string.reader_sheet_pane_title),
                        tint = fg,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderAppearanceSheet(
    theme: ReaderTheme,
    fontPercent: Int,
    fontFamily: ReaderFontFamily,
    sheetScope: CoroutineScope,
    onUpdateAppearance: (ReaderTheme, Int, ReaderFontFamily) -> Unit,
    onOpenReaderSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val safeFont = ReaderPolicy.clampFontPercent(fontPercent)
    val paneTitleText = stringResource(R.string.reader_sheet_pane_title)
    val dismissWith = rememberSheetDismisser(
        scope = sheetScope,
        sheetState = sheetState,
        onClosed = onDismiss,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets.safeDrawing },
        dragHandle = {
            Box(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).semantics { hideFromAccessibility() },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(width = 36.dp, height = 4.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                )
            }
        },
        modifier = Modifier.semantics { paneTitle = paneTitleText }.testTag("reader_appearance_sheet"),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.reader_sheet_title),
                    style = LocalProstoTypography.current.headlineSm.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ThemeCircle(Color(0xFFFFFFFF), Color(0xFF1F2328), theme == ReaderTheme.LIGHT, stringResource(R.string.reader_theme_light)) {
                                onUpdateAppearance(ReaderTheme.LIGHT, safeFont, fontFamily)
                            }
                            ThemeCircle(Color(0xFFF4ECD8), Color(0xFF3B2F2F), theme == ReaderTheme.SEPIA, stringResource(R.string.reader_theme_sepia)) {
                                onUpdateAppearance(ReaderTheme.SEPIA, safeFont, fontFamily)
                            }
                            ThemeCircle(Color(0xFF121212), Color(0xFFEAEAEA), theme == ReaderTheme.DARK, stringResource(R.string.reader_theme_dark)) {
                                onUpdateAppearance(ReaderTheme.DARK, safeFont, fontFamily)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clickable(role = Role.Button) {
                                            onUpdateAppearance(theme, ReaderPolicy.clampFontPercent(safeFont - 10), fontFamily)
                                        }
                                        .testTag("reader_font_decrease"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("A−", style = LocalProstoTypography.current.bodyMd.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
                                }
                                VerticalDivider(modifier = Modifier.size(width = 1.dp, height = 22.dp))
                                Text(
                                    text = stringResource(R.string.tab_context_zoom_percent, safeFont),
                                    style = LocalProstoTypography.current.labelMd.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                                VerticalDivider(modifier = Modifier.size(width = 1.dp, height = 22.dp))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clickable(role = Role.Button) {
                                            onUpdateAppearance(theme, ReaderPolicy.clampFontPercent(safeFont + 10), fontFamily)
                                        }
                                        .testTag("reader_font_increase"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("A+", style = LocalProstoTypography.current.bodyMd.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable(role = Role.Button) {
                                        val next = if (fontFamily == ReaderFontFamily.SERIF) ReaderFontFamily.SANS_SERIF else ReaderFontFamily.SERIF
                                        onUpdateAppearance(theme, safeFont, next)
                                    }
                                    .padding(horizontal = 14.dp)
                                    .testTag("reader_font_family_toggle"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (fontFamily == ReaderFontFamily.SERIF) R.string.reader_font_serif else R.string.reader_font_sans,
                                    ),
                                    style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.Medium),
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(role = Role.Button) { dismissWith { onOpenReaderSettings() } }
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                            .testTag("reader_open_settings"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = stringResource(R.string.page_actions_reader_settings),
                            style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCircle(
    bg: Color,
    fg: Color,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), CircleShape),
            )
            .clickable(role = Role.RadioButton, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = label, tint = fg, modifier = Modifier.size(20.dp))
        }
    }
}
