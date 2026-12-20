package com.jestk.browser.ui.views

import com.jestk.browser.ui.components.DockTopAboveNavBar
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.R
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
 * Home Screen: deliberately quiet. A fresh install shows the workspace title, one tutorial card
 * and the (empty) favorites row; everything else appears only once there is something to show.
 * Search lives in the dock, so Home carries no input of its own.
 */
@Composable
fun HomeScreen(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val scrollState = rememberScrollState()
    val activeWorkspace = uiState.activeWorkspace
    val settings = uiState.settings
    val showPrivacyCard =
        settings.isHomePrivacyCardEnabled && uiState.blockedAdsCount + uiState.blockedTrackersCount > 0
    val cardModifier = Modifier.fillMaxWidth().padding(horizontal = ScreenGutter)

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        FestiveHomeSnow(isPreview = isPreview)

        // Scrolling foreground content
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    // A miniature does not scroll: measured without a height limit, it crops the bottom instead of squeezing.
                    .then(if (isPreview) Modifier.wrapContentHeight(Alignment.Top, unbounded = true) else Modifier.verticalScroll(scrollState))
                    // Room for the dock and the swipe hint next to it, on whichever edge the dock is.
                    .padding(
                        // A preview card has no dock or swipe hint of its own, so it must not
                        // reserve that space: doing so pushed the workspace title out of the slot.
                        top = when {
                            isPreview -> 8.dp
                            settings.dockLayout.isDockAtTop -> DockTopAboveNavBar + 40.dp
                            else -> 16.dp
                        },
                        bottom = when {
                            isPreview -> 8.dp
                            settings.dockLayout.isDockAtTop -> 24.dp
                            else -> DockTopAboveNavBar + 64.dp
                        },
                    ),
        ) {
            val workspaceTitle = activeWorkspace?.let { workspaceDisplayName(it) } ?: stringResource(R.string.home_greeting)
            val accentColor = activeWorkspace?.let { workspaceAccentColor(it.color) } ?: MaterialTheme.colorScheme.primary

            // Quetta-style centered NavAI hero mark shown on every workspace home page.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ScreenGutter, vertical = if (isPreview) 4.dp else 10.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.navai_logo),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier
                        .size(if (isPreview) 32.dp else 60.dp)
                        .clip(CircleShape),
                )
                Spacer(modifier = Modifier.height(if (isPreview) 4.dp else 8.dp))
                Text(
                    text = stringResource(R.string.home_hero_wordmark),
                    style = LocalProstoTypography.current.headlineXl.copy(
                        fontSize = if (isPreview) 18.sp else 30.sp,
                        lineHeight = if (isPreview) 22.sp else 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = if (isPreview) 2.sp else 6.sp,
                    ),
                    color = accentColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                if (!isPreview) Spacer(modifier = Modifier.height(2.dp))
                if (!isPreview) Text(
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
                modifier =
                    Modifier
                        .testTag("workspace_title")
                        .clickable(
                            onClickLabel = stringResource(R.string.a11y_open_workspaces),
                            onClick = { onEvent(BrowserUiEvent.OpenWorkspacesOverview) },
                        )
                        .padding(horizontal = ScreenGutter + 4.dp, vertical = 6.dp),
            ) {
                Text(
                    text = workspaceTitle,
                    style =
                        LocalProstoTypography.current.headlineXl.copy(
                            fontSize = 36.sp,
                            lineHeight = 44.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!settings.isTutorialCompleted) {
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

            // The rating prompt waits until the tour is done so a fresh Home stays calm.
            if (settings.isTutorialCompleted && uiState.isFeedbackCardVisible) {
                Spacer(modifier = Modifier.height(SectionGap))
                FeedbackPromptCard(
                    onRateClick = { onEvent(BrowserUiEvent.OpenFeedbackSheet) },
                    onSnoozeClick = { onEvent(BrowserUiEvent.SnoozeFeedbackPrompt()) },
                    onDismissClick = { onEvent(BrowserUiEvent.DismissFeedbackPrompt) },
                    modifier = cardModifier.festiveSnowCap(HomeCardCorner, CardCap, seed = 3),
                )
            }

            Spacer(modifier = Modifier.height(SectionGap))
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

        FestiveThemeToggle(
            onEvent = onEvent,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = if (settings.dockLayout.isDockAtTop) DockTopAboveNavBar else 4.dp, end = 4.dp),
        )
    }
}
