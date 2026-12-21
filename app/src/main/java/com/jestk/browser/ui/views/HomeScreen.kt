// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.views

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.ui.components.DockTopAboveNavBar
import com.jestk.browser.ui.components.workspaceDisplayName
import com.jestk.browser.ui.festive.FestiveHomeSnow
import com.jestk.browser.ui.festive.FestiveThemeToggle
import com.jestk.browser.ui.festive.festiveSnowCap
import com.jestk.browser.ui.theme.LocalProstoTypography
import com.jestk.browser.ui.theme.workspaceAccentColor
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import com.jestk.browser.ui.viewmodel.HomeUiEvent

private val ScreenGutter = 16.dp
private val CardGap = 12.dp
private val SectionGap = 24.dp
private val CardCap = 7.dp

/**
 * Home Screen: deliberately quiet.
 * Live mode uses a single LazyVerticalGrid with full-span items, fixed top contentPadding,
 * and a sibling collapsing header driven by graphicsLayer scale (zero relayout jitter).
 * Preview mode retains the unbounded non-scrolling Column path for miniatures.
 */
@Composable
fun HomeScreen(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val activeWorkspace = uiState.activeWorkspace
    val settings = uiState.settings
    val showPrivacyCard =
        settings.isHomePrivacyCardEnabled && uiState.blockedAdsCount + uiState.blockedTrackersCount > 0
    val workspaceTitle = activeWorkspace?.let { workspaceDisplayName(it) } ?: stringResource(R.string.home_greeting)
    val accentColor = activeWorkspace?.let { workspaceAccentColor(it.color) } ?: MaterialTheme.colorScheme.primary
    val topBarOffset = if (settings.dockLayout.isDockAtTop) DockTopAboveNavBar + 40.dp else 16.dp
    val bottomClearance = if (settings.dockLayout.isDockAtTop) 24.dp else DockTopAboveNavBar + 64.dp
    val openWorkspaces: () -> Unit = { onEvent(BrowserUiEvent.OpenWorkspacesOverview) }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        FestiveHomeSnow(isPreview = isPreview)

        if (isPreview) {
            // Unbounded miniature path: never wraps a LazyVerticalGrid in an unbounded parent.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    // A miniature has no dock or swipe hint of its own, so it must not reserve that
                    // space: doing so pushed the workspace name below the card (180dp in a 175dp slot).
                    .padding(top = 8.dp, bottom = 8.dp),
            ) {
                HomePreviewHeader(workspaceTitle, accentColor, openWorkspaces)
                Spacer(modifier = Modifier.height(14.dp))
                HomeBodySections(uiState, showPrivacyCard, onEvent, Modifier.fillMaxWidth().padding(horizontal = ScreenGutter))
            }
        } else {
            HomeScrollableContent(
                uiState = uiState,
                workspaceTitle = workspaceTitle,
                accentColor = accentColor,
                showPrivacyCard = showPrivacyCard,
                topBarOffset = topBarOffset,
                bottomClearance = bottomClearance,
                onWorkspaceClick = openWorkspaces,
                onEvent = onEvent,
            )
        }

        FestiveThemeToggle(
            onEvent = onEvent,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = if (settings.dockLayout.isDockAtTop) DockTopAboveNavBar else 4.dp, end = 4.dp),
        )
    }
}

@Composable
private fun HomeScrollableContent(
    uiState: BrowserUiState,
    workspaceTitle: String,
    accentColor: androidx.compose.ui.graphics.Color,
    showPrivacyCard: Boolean,
    topBarOffset: androidx.compose.ui.unit.Dp,
    bottomClearance: androidx.compose.ui.unit.Dp,
    onWorkspaceClick: () -> Unit,
    onEvent: (BrowserUiEvent) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val density = LocalDensity.current
    val expandedHeightPx = with(density) { HOME_HEADER_EXPANDED_HEIGHT_DP.dp.toPx() }
    val collapsedHeightPx = with(density) { HOME_HEADER_COLLAPSED_HEIGHT_DP.dp.toPx() }
    val collapseFraction by remember(expandedHeightPx, collapsedHeightPx) {
        derivedStateOf {
            val headerPx = computeHomeHeaderHeightPx(
                expandedHeightPx = expandedHeightPx,
                collapsedHeightPx = collapsedHeightPx,
                firstVisibleItemIndex = gridState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = gridState.firstVisibleItemScrollOffset,
            )
            computeHomeHeaderCollapseFraction(headerPx, expandedHeightPx, collapsedHeightPx)
        }
    }

    // Snap cleanly at the 0.5 threshold once scrolling settles (zero bounce). It may run only once
    // per scroll stop: without the guard the animation itself flipped isScrollInProgress back to
    // false, the effect re-ran, and the header animated forever (that hung a UI test for 240s).
    var snappedForThisStop by remember { mutableStateOf(false) }
    LaunchedEffect(gridState.isScrollInProgress, expandedHeightPx, collapsedHeightPx) {
        if (gridState.isScrollInProgress) {
            snappedForThisStop = false
            return@LaunchedEffect
        }
        if (snappedForThisStop) return@LaunchedEffect
        val fraction = collapseFraction
        if (fraction > 0.01f && fraction < 0.99f) {
            snappedForThisStop = true
            val targetOffset = computeHomeHeaderSnapOffsetPx(fraction, expandedHeightPx, collapsedHeightPx)
            gridState.animateScrollToItem(index = 0, scrollOffset = targetOffset)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(1),
            state = gridState,
            contentPadding = PaddingValues(
                top = topBarOffset + HOME_HEADER_EXPANDED_HEIGHT_DP.dp + 14.dp,
                bottom = bottomClearance,
                start = ScreenGutter,
                end = ScreenGutter,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (!uiState.settings.isTutorialCompleted) {
                item(key = "tutorial", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        TutorialCard(
                            onStartClick = { onEvent(HomeUiEvent.OpenTutorial) },
                            onDismissClick = { onEvent(HomeUiEvent.DismissTutorialCard) },
                            modifier = Modifier.fillMaxWidth().festiveSnowCap(HomeCardCorner, CardCap, seed = 1),
                        )
                        Spacer(modifier = Modifier.height(CardGap))
                    }
                }
            }
            if (showPrivacyCard) {
                item(key = "privacy", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        PrivacyProtectionCard(
                            blockedAdsCount = uiState.blockedAdsCount,
                            blockedTrackersCount = uiState.blockedTrackersCount,
                            modifier = Modifier.fillMaxWidth().festiveSnowCap(HomeCardCorner, CardCap, seed = 2),
                        )
                        Spacer(modifier = Modifier.height(CardGap))
                    }
                }
            }
            item(key = "favorites", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Spacer(modifier = Modifier.height(CardGap))
                    FavoritesSection(
                        favorites = uiState.favorites,
                        isExpanded = uiState.isFavoritesExpanded,
                        canBookmarkCurrent = uiState.currentUrl.isNotEmpty() && !uiState.currentUrl.startsWith("about:"),
                        workspaces = uiState.workspaces,
                        activeWorkspaceId = uiState.activeWorkspaceId,
                        onSelectUrl = { url -> onEvent(BrowserUiEvent.LoadUrl(url)) },
                        onDeleteFavorite = { id -> onEvent(BrowserUiEvent.RemoveFavorite(id)) },
                        onMoveFavoriteToWorkspace = { favId, targetWsId ->
                            onEvent(BrowserUiEvent.MoveFavoriteToWorkspace(favId, targetWsId))
                        },
                        onBookmarkCurrent = { onEvent(BrowserUiEvent.AddCurrentTabToFavorites) },
                        onToggleExpand = { onEvent(BrowserUiEvent.ToggleFavoritesExpanded) },
                        onAddClick = { onEvent(BrowserUiEvent.ShowAddFavoritePrompt) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (uiState.settings.isTutorialCompleted && uiState.isFeedbackCardVisible) {
                item(key = "feedback", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Spacer(modifier = Modifier.height(SectionGap))
                        FeedbackPromptCard(
                            onRateClick = { onEvent(BrowserUiEvent.OpenFeedbackSheet) },
                            onSnoozeClick = { onEvent(BrowserUiEvent.SnoozeFeedbackPrompt()) },
                            onDismissClick = { onEvent(BrowserUiEvent.DismissFeedbackPrompt) },
                            modifier = Modifier.fillMaxWidth().festiveSnowCap(HomeCardCorner, CardCap, seed = 3),
                        )
                    }
                }
            }
            item(key = "credit", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Spacer(modifier = Modifier.height(SectionGap))
                    HomeFooterCredit()
                }
            }
        }

        // Sibling header outside the grid so collapsing never re-measures grid items.
        HomeCollapsingHeader(
            workspaceTitle = workspaceTitle,
            accentColor = accentColor,
            topPadding = topBarOffset,
            collapseFractionProvider = { collapseFraction },
            expandedHeightPx = expandedHeightPx,
            collapsedHeightPx = collapsedHeightPx,
            onWorkspaceClick = onWorkspaceClick,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun HomeBodySections(
    uiState: BrowserUiState,
    showPrivacyCard: Boolean,
    onEvent: (BrowserUiEvent) -> Unit,
    cardModifier: Modifier,
) {
    if (!uiState.settings.isTutorialCompleted) {
        TutorialCard(
            onStartClick = { onEvent(HomeUiEvent.OpenTutorial) },
            onDismissClick = { onEvent(HomeUiEvent.DismissTutorialCard) },
            modifier = cardModifier.festiveSnowCap(HomeCardCorner, CardCap, seed = 1),
        )
        Spacer(modifier = Modifier.height(CardGap))
    }
    if (showPrivacyCard) {
        PrivacyProtectionCard(
            blockedAdsCount = uiState.blockedAdsCount,
            blockedTrackersCount = uiState.blockedTrackersCount,
            modifier = cardModifier.festiveSnowCap(HomeCardCorner, CardCap, seed = 2),
        )
        Spacer(modifier = Modifier.height(CardGap))
    }
    Spacer(modifier = Modifier.height(CardGap))
    FavoritesSection(
        favorites = uiState.favorites,
        isExpanded = uiState.isFavoritesExpanded,
        canBookmarkCurrent = uiState.currentUrl.isNotEmpty() && !uiState.currentUrl.startsWith("about:"),
        workspaces = uiState.workspaces,
        activeWorkspaceId = uiState.activeWorkspaceId,
        onSelectUrl = { url -> onEvent(BrowserUiEvent.LoadUrl(url)) },
        onDeleteFavorite = { id -> onEvent(BrowserUiEvent.RemoveFavorite(id)) },
        onMoveFavoriteToWorkspace = { favId, targetWsId ->
            onEvent(BrowserUiEvent.MoveFavoriteToWorkspace(favId, targetWsId))
        },
        onBookmarkCurrent = { onEvent(BrowserUiEvent.AddCurrentTabToFavorites) },
        onToggleExpand = { onEvent(BrowserUiEvent.ToggleFavoritesExpanded) },
        onAddClick = { onEvent(BrowserUiEvent.ShowAddFavoritePrompt) },
        modifier = cardModifier,
    )
    if (uiState.settings.isTutorialCompleted && uiState.isFeedbackCardVisible) {
        Spacer(modifier = Modifier.height(SectionGap))
        FeedbackPromptCard(
            onRateClick = { onEvent(BrowserUiEvent.OpenFeedbackSheet) },
            onSnoozeClick = { onEvent(BrowserUiEvent.SnoozeFeedbackPrompt()) },
            onDismissClick = { onEvent(BrowserUiEvent.DismissFeedbackPrompt) },
            modifier = cardModifier.festiveSnowCap(HomeCardCorner, CardCap, seed = 3),
        )
    }
    Spacer(modifier = Modifier.height(SectionGap))
    HomeFooterCredit()
}

@Composable
private fun HomeFooterCredit() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenGutter, vertical = 8.dp),
    ) {
        Image(
            painter = painterResource(id = R.drawable.navai_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.credit_powered_by),
            style = LocalProstoTypography.current.labelSm,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
