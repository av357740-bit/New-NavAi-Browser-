// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.jestk.browser.R
import com.jestk.browser.engine.reader.ReaderHtmlBuilder
import com.jestk.browser.engine.reader.ReaderOverlayState
import com.jestk.browser.engine.reader.ReaderPolicy
import com.jestk.browser.engine.reader.ReaderTheme
import com.jestk.browser.ui.theme.LocalProstoTypography
import kotlin.math.roundToInt

/**
 * Isolated full-screen Show Reader overlay.
 * - Renders inside its own WebView with `javaScriptEnabled = false` and `loadDataWithBaseURL`.
 * - Never injects `position: fixed` elements into `document.body`.
 * - Closing returns to the exact underlying page without reloading (scroll preserved).
 * - Excluded from in-page translation.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ReaderOverlay(
    state: ReaderOverlayState,
    onClose: () -> Unit,
    onUpdateAppearance: (ReaderTheme, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    val forumNote = if (state.isForumMainOnly) stringResource(R.string.reader_notice_forum_main_only) else null
    val html = remember(state.pageUrl, state.title, state.byline, state.siteName, state.contentHtml, state.theme, state.fontPercent, forumNote) {
        ReaderHtmlBuilder.build(
            title = state.title,
            byline = state.byline,
            siteName = state.siteName,
            contentHtml = state.contentHtml,
            theme = state.theme,
            fontPercent = state.fontPercent,
            forumNote = forumNote,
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
            onClose = onClose,
        )

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.domStorageEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.loadsImagesAutomatically = true
                    isVerticalScrollBarEnabled = true
                }
            },
            update = { webView ->
                val tagKey = "${state.pageUrl}|${state.theme}|${state.fontPercent}|${state.contentHtml.hashCode()}"
                if (webView.tag != tagKey) {
                    webView.tag = tagKey
                    webView.loadDataWithBaseURL(state.pageUrl, html, "text/html", "utf-8", null)
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )

        ReaderBottomControls(
            theme = state.theme,
            fontPercent = state.fontPercent,
            bg = surfaceBg,
            fg = surfaceFg,
            onUpdateAppearance = onUpdateAppearance,
        )
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    bg: Color,
    fg: Color,
    onClose: () -> Unit,
) {
    Surface(color = bg, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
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
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                }
            }
            HorizontalDivider(color = fg.copy(alpha = 0.12f))
        }
    }
}

@Composable
private fun ReaderBottomControls(
    theme: ReaderTheme,
    fontPercent: Int,
    bg: Color,
    fg: Color,
    onUpdateAppearance: (ReaderTheme, Int) -> Unit,
) {
    val safeFont = ReaderPolicy.clampFontPercent(fontPercent)
    Surface(color = bg, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = fg.copy(alpha = 0.12f))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(
                            ReaderTheme.LIGHT to R.string.reader_theme_light,
                            ReaderTheme.SEPIA to R.string.reader_theme_sepia,
                            ReaderTheme.DARK to R.string.reader_theme_dark,
                        ).forEach { (item, labelRes) ->
                            FilterChip(
                                selected = theme == item,
                                onClick = { onUpdateAppearance(item, safeFont) },
                                label = { Text(text = stringResource(labelRes), maxLines = 1) },
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.tab_context_zoom_percent, safeFont),
                            style = LocalProstoTypography.current.labelMd.copy(fontWeight = FontWeight.SemiBold),
                            color = fg,
                        )
                    }
                    Slider(
                        value = safeFont.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 10f).roundToInt() * 10)
                            onUpdateAppearance(theme, ReaderPolicy.clampFontPercent(snapped))
                        },
                        valueRange = ReaderPolicy.MIN_FONT_PERCENT.toFloat()..ReaderPolicy.MAX_FONT_PERCENT.toFloat(),
                        steps = ((ReaderPolicy.MAX_FONT_PERCENT - ReaderPolicy.MIN_FONT_PERCENT) / 10) - 1,
                        modifier = Modifier.fillMaxWidth().testTag("reader_font_slider"),
                    )
                }
            }
        }
    }
}
