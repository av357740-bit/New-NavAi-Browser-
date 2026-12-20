// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.ui.theme.LocalProstoTypography
import kotlin.math.roundToInt

@Composable
internal fun PageActionsZoomRow(
    pageZoom: Int,
    textZoom: Int,
    isIncognito: Boolean,
    expanded: Boolean,
    enabled: Boolean,
    onToggleExpanded: () -> Unit,
    onPageZoomChange: (Int) -> Unit,
    onTextZoomChange: (Int) -> Unit,
) {
    val snappedPage = SiteZoomPolicy.snapToStep(pageZoom)
    val pageSteps = SiteZoomPolicy.STEPS
    val pageStepIndex = pageSteps.indexOf(snappedPage).coerceAtLeast(0)
    val clampedText = clampTextZoom(textZoom)
    val hasCustomZoom = snappedPage != SiteZoomPolicy.DEFAULT_PERCENT || clampedText != PAGE_ZOOM_DEFAULT

    Column(modifier = Modifier.fillMaxWidth()) {
        PageActionsRowItem(
            icon = Icons.Outlined.ZoomIn,
            label = stringResource(R.string.page_actions_zoom),
            enabled = enabled,
            onClick = onToggleExpanded,
            trailing = {
                Text(
                    text = stringResource(R.string.tab_context_zoom_percent, snappedPage),
                    style = LocalProstoTypography.current.labelMd.copy(fontWeight = FontWeight.SemiBold),
                    color =
                        if (hasCustomZoom && enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            },
            modifier = Modifier.testTag("page_actions_zoom"),
        )
        AnimatedVisibility(visible = expanded && enabled) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ZoomSliderRow(
                    label = stringResource(R.string.page_actions_page_zoom_label),
                    percent = snappedPage,
                    value = pageStepIndex.toFloat(),
                    valueRange = 0f..pageSteps.lastIndex.toFloat(),
                    steps = pageSteps.size - 2,
                    sliderTag = "page_actions_zoom_slider",
                    resetTag = "page_actions_zoom_reset",
                    onValueChange = { raw ->
                        val idx = raw.roundToInt().coerceIn(0, pageSteps.lastIndex)
                        onPageZoomChange(pageSteps[idx])
                    },
                    onReset = { onPageZoomChange(SiteZoomPolicy.DEFAULT_PERCENT) },
                )
                ZoomSliderRow(
                    label = stringResource(R.string.page_actions_text_zoom_label),
                    percent = clampedText,
                    value = clampedText.toFloat(),
                    valueRange = PAGE_ZOOM_MIN.toFloat()..PAGE_ZOOM_MAX.toFloat(),
                    steps = ((PAGE_ZOOM_MAX - PAGE_ZOOM_MIN) / PAGE_ZOOM_STEP) - 1,
                    sliderTag = "page_actions_text_zoom_slider",
                    resetTag = "page_actions_text_zoom_reset",
                    onValueChange = { onTextZoomChange(snapTextZoom(it)) },
                    onReset = { onTextZoomChange(PAGE_ZOOM_DEFAULT) },
                )
                Text(
                    text =
                        stringResource(
                            if (isIncognito) {
                                R.string.page_actions_zoom_incognito_note
                            } else {
                                R.string.page_actions_zoom_cap_note
                            },
                        ),
                    style = LocalProstoTypography.current.labelSm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ZoomSliderRow(
    label: String,
    percent: Int,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    sliderTag: String,
    resetTag: String,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = LocalProstoTypography.current.labelMd.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.tab_context_zoom_percent, percent),
                style = LocalProstoTypography.current.labelMd.copy(fontWeight = FontWeight.SemiBold),
                color =
                    if (percent != PAGE_ZOOM_DEFAULT) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                modifier = Modifier.weight(1f).testTag(sliderTag),
            )
            TextButton(
                onClick = onReset,
                enabled = percent != PAGE_ZOOM_DEFAULT,
                modifier = Modifier.heightIn(min = 48.dp).testTag(resetTag),
            ) {
                Text(text = stringResource(R.string.page_actions_zoom_reset))
            }
        }
    }
}
