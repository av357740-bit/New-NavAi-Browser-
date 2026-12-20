// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.domain.model.FavoriteItem
import com.jestk.browser.ui.components.GroupedListGap
import com.jestk.browser.ui.components.GroupedRow
import com.jestk.browser.ui.components.SiteFavicon
import com.jestk.browser.ui.theme.LocalProstoTypography
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState

/** Full-screen Favorites destination for the active workspace. */
@Composable
fun FavoritesScreen(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val favorites =
        remember(uiState.favorites, uiState.activeWorkspaceId) {
            uiState.favorites.filter { it.workspaceId == uiState.activeWorkspaceId }
        }
    val count = favorites.size

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("favorites_screen"),
    ) {
        FavoritesTopBar(
            onBack = { onEvent(BrowserUiEvent.HandleBackPress) },
            onAdd = { onEvent(BrowserUiEvent.ShowAddFavoritePrompt) },
        )

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(GroupedListGap),
            ) {
                item(key = "title") {
                    ScreenTitle(
                        title = stringResource(R.string.favorites_title),
                        note = if (count > 0) pluralStringResource(R.plurals.favorites_count, count, count) else null,
                    )
                }

                if (count == 0) {
                    item(key = "empty") {
                        FavoritesEmptyState(onAdd = { onEvent(BrowserUiEvent.ShowAddFavoritePrompt) })
                    }
                } else {
                    item(key = "spacer") { Spacer(modifier = Modifier.height(10.dp)) }

                    itemsIndexed(items = favorites, key = { _, item -> item.id }) { index, item ->
                        FavoriteItemRow(
                            item = item,
                            index = index,
                            count = count,
                            onClick = {
                                onEvent(BrowserUiEvent.LoadUrl(item.url))
                                onEvent(BrowserUiEvent.DismissOverlay)
                            },
                            onDelete = { onEvent(BrowserUiEvent.RemoveFavorite(item.id)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesTopBar(
    onBack: () -> Unit,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ScreenBackButton(onClick = onBack)
        IconButton(
            onClick = onAdd,
            modifier =
                Modifier
                    .padding(end = 16.dp, top = 12.dp, bottom = 6.dp)
                    .size(48.dp)
                    .testTag("favorites_add_button"),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.a11y_add_favorite),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun FavoriteItemRow(
    item: FavoriteItem,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val typography = LocalProstoTypography.current
    val initial = item.title.ifBlank { item.url }.firstOrNull()?.uppercaseChar()?.toString() ?: ""

    GroupedRow(
        index = index,
        count = count,
        onClick = onClick,
        modifier = Modifier.testTag("favorites_item_${item.id}"),
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            SiteFavicon(
                faviconUrl = item.iconUrl,
                imageSize = 22.dp,
                containerSize = 24.dp,
                placeholder = {
                    Text(
                        text = initial,
                        style = typography.labelMd.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title.ifBlank { item.url },
                style = typography.bodyMd.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.url,
                style = typography.bodySm,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(48.dp).testTag("favorites_delete_${item.id}"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.delete_bookmark_action),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun FavoritesEmptyState(
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 56.dp)
                .testTag("favorites_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp),
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = stringResource(R.string.favorites_empty_title),
            style = LocalProstoTypography.current.headlineMd,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.favorites_empty_summary),
            style = LocalProstoTypography.current.bodyMd,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = onAdd,
            modifier = Modifier.testTag("favorites_empty_add_button"),
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(text = stringResource(R.string.add_action))
        }
    }
}
