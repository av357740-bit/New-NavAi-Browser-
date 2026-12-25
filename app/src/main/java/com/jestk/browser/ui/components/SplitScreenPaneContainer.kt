package com.jestk.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jestk.browser.domain.model.SplitOrientation
import com.jestk.browser.domain.model.SplitPane
import com.jestk.browser.domain.model.SplitScreenState

/**
 * Dual-pane split-screen container with draggable divider, double-tap 50/50 reset, active-pane
 * border highlight, and automatic single-pane fallback below 320dp (Phase 16).
 */
@Composable
fun SplitScreenPaneContainer(
    state: SplitScreenState,
    onFocusPane: (SplitPane) -> Unit,
    onRatioChange: (Float) -> Unit,
    onResetRatio: () -> Unit,
    dividerContentDescription: String,
    primaryContent: @Composable () -> Unit,
    secondaryContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val availableWidthDp = maxWidth.value.toInt()
        val density = LocalDensity.current

        if (!state.isShowingDualPanes(availableWidthDp)) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (state.activePane) {
                    SplitPane.PRIMARY -> primaryContent()
                    SplitPane.SECONDARY -> secondaryContent()
                }
            }
            return@BoxWithConstraints
        }

        val ratio = SplitScreenState.clampRatio(state.splitRatio)
        val totalAxisPx = with(density) {
            if (state.orientation == SplitOrientation.HORIZONTAL) maxWidth.toPx() else maxHeight.toPx()
        }.coerceAtLeast(1f)

        val primaryBorder = if (state.activePane == SplitPane.PRIMARY) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        }
        val secondaryBorder = if (state.activePane == SplitPane.SECONDARY) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        }

        if (state.orientation == SplitOrientation.HORIZONTAL) {
            Row(modifier = Modifier.fillMaxSize()) {
                PaneBox(
                    border = primaryBorder,
                    onTap = { onFocusPane(SplitPane.PRIMARY) },
                    modifier = Modifier.weight(ratio).fillMaxHeight(),
                    content = primaryContent,
                )
                SplitDividerHandle(
                    isHorizontalSplit = true,
                    contentDescription = dividerContentDescription,
                    onDragDeltaPx = { delta -> onRatioChange(ratio + (delta / totalAxisPx)) },
                    onDoubleTapReset = onResetRatio,
                )
                PaneBox(
                    border = secondaryBorder,
                    onTap = { onFocusPane(SplitPane.SECONDARY) },
                    modifier = Modifier.weight(1f - ratio).fillMaxHeight(),
                    content = secondaryContent,
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                PaneBox(
                    border = primaryBorder,
                    onTap = { onFocusPane(SplitPane.PRIMARY) },
                    modifier = Modifier.weight(ratio).fillMaxWidth(),
                    content = primaryContent,
                )
                SplitDividerHandle(
                    isHorizontalSplit = false,
                    contentDescription = dividerContentDescription,
                    onDragDeltaPx = { delta -> onRatioChange(ratio + (delta / totalAxisPx)) },
                    onDoubleTapReset = onResetRatio,
                )
                PaneBox(
                    border = secondaryBorder,
                    onTap = { onFocusPane(SplitPane.SECONDARY) },
                    modifier = Modifier.weight(1f - ratio).fillMaxWidth(),
                    content = secondaryContent,
                )
            }
        }
    }
}

@Composable
private fun PaneBox(
    border: BorderStroke,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .border(border, shape)
            .pointerInput(onTap) {
                detectTapGestures(onTap = { onTap() })
            },
    ) {
        content()
    }
}

@Composable
private fun SplitDividerHandle(
    isHorizontalSplit: Boolean,
    contentDescription: String,
    onDragDeltaPx: (Float) -> Unit,
    onDoubleTapReset: () -> Unit,
) {
    val containerModifier = if (isHorizontalSplit) {
        Modifier.width(16.dp).fillMaxHeight()
    } else {
        Modifier.height(16.dp).fillMaxWidth()
    }
    val pillModifier = if (isHorizontalSplit) {
        Modifier.width(4.dp).height(44.dp)
    } else {
        Modifier.width(44.dp).height(4.dp)
    }

    Box(
        modifier = containerModifier
            .semantics { this.contentDescription = contentDescription }
            .pointerInput(isHorizontalSplit, onDragDeltaPx) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val delta = if (isHorizontalSplit) dragAmount.x else dragAmount.y
                    onDragDeltaPx(delta)
                }
            }
            .pointerInput(onDoubleTapReset) {
                detectTapGestures(onDoubleTap = { onDoubleTapReset() })
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = pillModifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.outline),
        )
    }
}
