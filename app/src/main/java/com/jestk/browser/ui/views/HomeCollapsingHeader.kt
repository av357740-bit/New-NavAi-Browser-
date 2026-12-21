// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.views

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.R
import com.jestk.browser.ui.theme.LocalProstoTypography

/** Collapsed sticky header height (kept <= 52dp so top dock never feels double-stacked). */
internal const val HOME_HEADER_COLLAPSED_HEIGHT_DP = 52

/** Expanded header height covering hero mark, subtitle and workspace title. */
internal const val HOME_HEADER_EXPANDED_HEIGHT_DP = 188

/** Snap threshold: above 0.5 snaps to collapsed, otherwise back to expanded. */
internal const val HOME_HEADER_SNAP_THRESHOLD = 0.5f

/** Minimum scale applied to the full-width header container when collapsed. */
internal const val HOME_HEADER_MIN_SCALE = 0.68f

/**
 * Pure math: visible header height in pixels derived from the grid's fixed top padding
 * and scroll offset. Never changes grid padding, so scrolling causes zero relayout jitter.
 */
internal fun computeHomeHeaderHeightPx(
    expandedHeightPx: Float,
    collapsedHeightPx: Float,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
): Float {
    if (expandedHeightPx <= collapsedHeightPx) return collapsedHeightPx
    if (firstVisibleItemIndex > 0) return collapsedHeightPx
    val clampedOffset = firstVisibleItemScrollOffset.coerceAtLeast(0).toFloat()
    return (expandedHeightPx - clampedOffset).coerceIn(collapsedHeightPx, expandedHeightPx)
}

/** Normalized collapse progress: 0f = expanded, 1f = collapsed. */
internal fun computeHomeHeaderCollapseFraction(
    headerHeightPx: Float,
    expandedHeightPx: Float,
    collapsedHeightPx: Float,
): Float {
    val range = (expandedHeightPx - collapsedHeightPx).coerceAtLeast(1f)
    return ((expandedHeightPx - headerHeightPx) / range).coerceIn(0f, 1f)
}

/** Returns true when the header should snap to the collapsed state after scroll settles. */
internal fun shouldSnapHomeHeaderCollapsed(collapseFraction: Float): Boolean =
    collapseFraction > HOME_HEADER_SNAP_THRESHOLD

/** Full-width container scale factor driven purely in graphicsLayer (no fontSize shaping). */
internal fun computeHomeHeaderScale(
    collapseFraction: Float,
    minScale: Float = HOME_HEADER_MIN_SCALE,
): Float = 1f - (1f - minScale) * collapseFraction.coerceIn(0f, 1f)

/** Target scroll offset in pixels to snap the grid cleanly without bounce. */
internal fun computeHomeHeaderSnapOffsetPx(
    collapseFraction: Float,
    expandedHeightPx: Float,
    collapsedHeightPx: Float,
): Int {
    val range = (expandedHeightPx - collapsedHeightPx).coerceAtLeast(0f)
    return if (shouldSnapHomeHeaderCollapsed(collapseFraction)) range.toInt() else 0
}

/**
 * Sibling collapsing header rendered above the LazyVerticalGrid.
 * Uses graphicsLayer scale/alpha/translation on full-width containers with zero elevation
 * or extra borders when collapsed, keeping scroll passes free of text shaping and relayout.
 */
@Composable
internal fun HomeCollapsingHeader(
    workspaceTitle: String,
    accentColor: Color,
    topPadding: Dp,
    collapseFractionProvider: () -> Float,
    expandedHeightPx: Float,
    collapsedHeightPx: Float,
    onWorkspaceClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openWorkspacesLabel = stringResource(R.string.a11y_open_workspaces)
    Column(modifier = modifier.fillMaxWidth()) {
        if (topPadding > 0.dp) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topPadding)
                    .background(MaterialTheme.colorScheme.surface),
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Solid GPU-scaled backdrop: shrinks from 188dp -> 52dp with zero relayout and zero extra border/shadow.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HOME_HEADER_EXPANDED_HEIGHT_DP.dp)
                    .graphicsLayer {
                        val fraction = collapseFractionProvider()
                        val currentPx = expandedHeightPx - (expandedHeightPx - collapsedHeightPx) * fraction
                        scaleY = if (expandedHeightPx > 0f) (currentPx / expandedHeightPx).coerceIn(0f, 1f) else 1f
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .background(MaterialTheme.colorScheme.surface),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HOME_HEADER_EXPANDED_HEIGHT_DP.dp)
                    .graphicsLayer {
                        val fraction = collapseFractionProvider()
                        val heroFade = (1f - fraction * 1.8f).coerceIn(0f, 1f)
                        alpha = heroFade
                        translationY = -fraction * (expandedHeightPx - collapsedHeightPx) * 0.55f
                        scaleX = computeHomeHeaderScale(fraction, minScale = 0.86f)
                        scaleY = computeHomeHeaderScale(fraction, minScale = 0.86f)
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.navai_logo),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.home_hero_wordmark),
                    style = LocalProstoTypography.current.headlineXl.copy(
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 6.sp,
                    ),
                    color = accentColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.home_hero_subtitle),
                    style = LocalProstoTypography.current.labelSm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Workspace title stays pinned in place and shrinks smoothly via full-width container scale.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = HOME_HEADER_COLLAPSED_HEIGHT_DP.dp)
                    .graphicsLayer {
                        val fraction = collapseFractionProvider()
                        val startOffset = (expandedHeightPx - collapsedHeightPx).coerceAtLeast(0f)
                        val scale = computeHomeHeaderScale(fraction, minScale = HOME_HEADER_MIN_SCALE)
                        translationY = startOffset * (1f - fraction)
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .testTag("workspace_title")
                    .clickable(
                        onClickLabel = openWorkspacesLabel,
                        onClick = onWorkspaceClick,
                    )
                    .padding(horizontal = 24.dp),
            ) {
                Text(
                    text = workspaceTitle,
                    style = LocalProstoTypography.current.headlineXl.copy(
                        fontSize = 28.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Static non-scrolling hero + workspace title used strictly in the unbounded HomePreview path. */
@Composable
internal fun HomePreviewHeader(
    workspaceTitle: String,
    accentColor: Color,
    onWorkspaceClick: () -> Unit,
) {
    val openWorkspacesLabel = stringResource(R.string.a11y_open_workspaces)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Image(
            painter = painterResource(id = R.drawable.navai_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.home_hero_wordmark),
            style = LocalProstoTypography.current.headlineXl.copy(
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 6.sp,
            ),
            color = accentColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.home_hero_subtitle),
            style = LocalProstoTypography.current.labelSm,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .testTag("workspace_title")
            .clickable(
                onClickLabel = openWorkspacesLabel,
                onClick = onWorkspaceClick,
            )
            .padding(horizontal = 20.dp, vertical = 6.dp),
    ) {
        Text(
            text = workspaceTitle,
            style = LocalProstoTypography.current.headlineXl.copy(
                fontSize = 36.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
