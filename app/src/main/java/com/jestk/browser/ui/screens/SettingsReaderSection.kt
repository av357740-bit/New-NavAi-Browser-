// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.engine.reader.ReaderPolicy
import com.jestk.browser.engine.reader.ReaderTheme
import com.jestk.browser.ui.components.GroupedRow
import com.jestk.browser.ui.theme.LocalProstoTypography
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.SetDefaultPageZoomPercent
import com.jestk.browser.ui.viewmodel.SetReaderFontPercent
import com.jestk.browser.ui.viewmodel.SetReaderTheme
import kotlin.math.roundToInt

/** Settings screen body for default Show Reader theme, font scale, and global CSS page zoom. */
@Composable
internal fun SettingsReaderSection(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val settings = uiState.settings

    SettingsSectionHeader(title = stringResource(R.string.reader_settings_theme_header))
    SettingsGroup {
        listOf(
            ReaderTheme.LIGHT to R.string.reader_theme_light,
            ReaderTheme.SEPIA to R.string.reader_theme_sepia,
            ReaderTheme.DARK to R.string.reader_theme_dark,
        ).forEach { (theme, labelRes) ->
            val selected = settings.readerTheme == theme
            row {
                val position = LocalRowPosition.current
                GroupedRow(
                    index = position.index,
                    count = position.count,
                    onClick = { onEvent(SetReaderTheme(theme)) },
                ) {
                    SettingsRowIcon(Icons.Outlined.Palette)
                    SettingsRowTexts(
                        title = stringResource(labelRes),
                        summary = null,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.translate_settings_selected),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    SettingsSectionHeader(title = stringResource(R.string.reader_settings_font_header))
    SettingsGroup {
        row {
            val position = LocalRowPosition.current
            val safeFont = ReaderPolicy.clampFontPercent(settings.readerFontPercent)
            GroupedRow(index = position.index, count = position.count) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.reader_settings_font_label),
                            style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.tab_context_zoom_percent, safeFont),
                            style = LocalProstoTypography.current.labelMd.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = safeFont.toFloat(),
                        onValueChange = { onEvent(SetReaderFontPercent((it / 10f).roundToInt() * 10)) },
                        valueRange = ReaderPolicy.MIN_FONT_PERCENT.toFloat()..ReaderPolicy.MAX_FONT_PERCENT.toFloat(),
                        steps = ((ReaderPolicy.MAX_FONT_PERCENT - ReaderPolicy.MIN_FONT_PERCENT) / 10) - 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    SettingsSectionHeader(title = stringResource(R.string.reader_settings_default_zoom_header))
    SettingsGroup {
        row {
            val position = LocalRowPosition.current
            val steps = SiteZoomPolicy.STEPS
            val currentIdx = steps.indexOf(SiteZoomPolicy.snapToStep(settings.defaultPageZoomPercent)).coerceAtLeast(0)
            GroupedRow(index = position.index, count = position.count) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.page_actions_page_zoom_label),
                            style = LocalProstoTypography.current.bodyMd.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.tab_context_zoom_percent, steps[currentIdx]),
                                style = LocalProstoTypography.current.labelMd.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            TextButton(
                                onClick = { onEvent(SetDefaultPageZoomPercent(SiteZoomPolicy.DEFAULT_PERCENT)) },
                                enabled = steps[currentIdx] != SiteZoomPolicy.DEFAULT_PERCENT,
                            ) {
                                Text(text = stringResource(R.string.page_actions_zoom_reset))
                            }
                        }
                    }
                    Slider(
                        value = currentIdx.toFloat(),
                        onValueChange = { raw ->
                            val idx = raw.roundToInt().coerceIn(0, steps.lastIndex)
                            onEvent(SetDefaultPageZoomPercent(steps[idx]))
                        },
                        valueRange = 0f..steps.lastIndex.toFloat(),
                        steps = steps.size - 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    SettingsRowNote(text = stringResource(R.string.reader_settings_note))
}
