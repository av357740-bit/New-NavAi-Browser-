// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.R
import com.jestk.browser.ui.theme.LocalProstoTypography

/** Pure condition: show the Default browser row only when OS status is explicitly known false. */
internal fun shouldShowDefaultBrowserRow(isDefaultBrowser: Boolean?): Boolean =
    isDefaultBrowser == false

@Composable
internal fun PageActionsTopCard(
    showDefaultBrowserRow: Boolean,
    favoritesFocusRequester: FocusRequester,
    onFavorites: () -> Unit,
    onHistory: () -> Unit,
    onDownloads: () -> Unit,
    onWorkspaces: () -> Unit,
    onExtensions: () -> Unit,
    onSetDefaultBrowser: () -> Unit,
    onSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PageActionsTile(
                    icon = Icons.Outlined.FavoriteBorder,
                    label = stringResource(R.string.favorites_title),
                    onClick = onFavorites,
                    modifier = Modifier.width(72.dp).focusRequester(favoritesFocusRequester).testTag("page_actions_tile_favorites"),
                )
                PageActionsTile(
                    icon = Icons.Outlined.History,
                    label = stringResource(R.string.menu_history),
                    onClick = onHistory,
                    modifier = Modifier.width(72.dp).testTag("page_actions_tile_history"),
                )
                PageActionsTile(
                    icon = Icons.Outlined.Download,
                    label = stringResource(R.string.downloads_title),
                    onClick = onDownloads,
                    modifier = Modifier.width(72.dp).testTag("page_actions_tile_downloads"),
                )
                PageActionsTile(
                    icon = Icons.Outlined.Layers,
                    label = stringResource(R.string.workspaces_title),
                    onClick = onWorkspaces,
                    modifier = Modifier.width(78.dp).testTag("page_actions_tile_workspaces"),
                )
                PageActionsTile(
                    icon = Icons.Outlined.Extension,
                    label = stringResource(R.string.extensions_title),
                    onClick = onExtensions,
                    modifier = Modifier.width(78.dp).testTag("page_actions_tile_extensions"),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            if (showDefaultBrowserRow) {
                Spacer(modifier = Modifier.height(8.dp))
                DefaultBrowserSheetRow(onClick = onSetDefaultBrowser)
                Spacer(modifier = Modifier.height(4.dp))
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            PageActionsRowItem(
                icon = Icons.Outlined.Settings,
                label = stringResource(R.string.settings),
                enabled = true,
                onClick = onSettings,
                modifier = Modifier.testTag("page_actions_settings"),
            )
        }
    }
}

@Composable
private fun DefaultBrowserSheetRow(onClick: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("page_actions_default_browser"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Language,
            contentDescription = stringResource(R.string.default_browser_tile_title),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.page_actions_set_default_browser),
            style = LocalProstoTypography.current.bodyMd.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PageActionsTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .heightIn(min = 72.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = LocalProstoTypography.current.labelMd.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PageActionsSiteRow(
    siteLabel: String,
    isHttpPage: Boolean,
    isSiteAllowlisted: Boolean,
    onToggleShield: () -> Unit,
    onShare: () -> Unit,
) {
    val shieldDescription =
        stringResource(
            if (isSiteAllowlisted) R.string.page_actions_shield_off else R.string.page_actions_shield_on,
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = siteLabel,
            style = LocalProstoTypography.current.headlineSm.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(
            onClick = onToggleShield,
            enabled = isHttpPage,
            modifier = Modifier.size(48.dp).testTag("page_actions_shield"),
        ) {
            Icon(
                imageVector = if (isSiteAllowlisted) Icons.Outlined.Shield else Icons.Filled.Shield,
                contentDescription = shieldDescription,
                tint =
                    when {
                        !isHttpPage -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        isSiteAllowlisted -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(
            onClick = onShare,
            enabled = isHttpPage,
            modifier = Modifier.size(48.dp).testTag("page_actions_share"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = stringResource(R.string.share_link),
                tint =
                    if (isHttpPage) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
internal fun PageActionsFeatureRows(
    isHttpPage: Boolean,
    isIncognito: Boolean,
    desktopUa: Boolean,
    pageZoom: Int,
    textZoom: Int,
    translateLabel: String,
    translateSubtitle: String?,
    zoomExpanded: Boolean,
    onToggleZoomExpanded: () -> Unit,
    onPageZoomChange: (Int) -> Unit,
    onTextZoomChange: (Int) -> Unit,
    onTranslateClick: () -> Unit,
    onTranslateGear: () -> Unit,
    onReaderClick: () -> Unit,
    onReaderGear: () -> Unit,
    onFindOnPage: () -> Unit,
    onToggleDesktopUa: () -> Unit,
    onAddToHomeScreen: () -> Unit,
    desktopEnabled: Boolean = isHttpPage,
    desktopSubtitle: String? = null,
) {
    val desktopStateText =
        stringResource(
            if (desktopUa) R.string.page_actions_desktop_state_on else R.string.page_actions_desktop_state_off,
        )
    val canAddToHome = isHttpPage && !isIncognito

    Column(modifier = Modifier.fillMaxWidth()) {
        PageActionsSplitRow(
            icon = Icons.Outlined.Translate,
            label = translateLabel,
            subtitle = translateSubtitle,
            enabled = isHttpPage,
            onMainClick = onTranslateClick,
            onGearClick = onTranslateGear,
            gearContentDescription = stringResource(R.string.page_actions_translate_settings),
            gearTestTag = "page_actions_translate_gear",
            modifier = Modifier.testTag("page_actions_translate"),
        )

        PageActionsSplitRow(
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            label = stringResource(R.string.page_actions_reader),
            subtitle = if (!isHttpPage) stringResource(R.string.page_actions_reader_unavailable) else null,
            enabled = isHttpPage,
            onMainClick = onReaderClick,
            onGearClick = onReaderGear,
            gearContentDescription = stringResource(R.string.page_actions_reader_settings),
            gearTestTag = "page_actions_reader_gear",
            modifier = Modifier.testTag("page_actions_reader"),
        )

        PageActionsZoomRow(
            pageZoom = pageZoom,
            textZoom = textZoom,
            isIncognito = isIncognito,
            expanded = zoomExpanded,
            enabled = isHttpPage,
            onToggleExpanded = onToggleZoomExpanded,
            onPageZoomChange = onPageZoomChange,
            onTextZoomChange = onTextZoomChange,
        )

        PageActionsRowItem(
            icon = Icons.Outlined.FindInPage,
            label = stringResource(R.string.tab_context_find_in_page),
            enabled = isHttpPage,
            onClick = onFindOnPage,
            modifier = Modifier.testTag("page_actions_find_in_page"),
        )

        PageActionsRowItem(
            icon = if (desktopUa) Icons.Outlined.Smartphone else Icons.Outlined.Computer,
            label =
                stringResource(
                    if (desktopUa) R.string.page_actions_request_mobile else R.string.page_actions_request_desktop,
                ),
            subtitle = desktopSubtitle,
            enabled = desktopEnabled,
            onClick = onToggleDesktopUa,
            modifier =
                Modifier
                    .semantics { stateDescription = desktopStateText }
                    .testTag("page_actions_desktop_toggle"),
        )

        PageActionsRowItem(
            icon = Icons.Outlined.AddToHomeScreen,
            label = stringResource(R.string.tab_context_add_to_home),
            subtitle = if (isIncognito) stringResource(R.string.page_actions_disabled_incognito) else null,
            enabled = canAddToHome,
            onClick = onAddToHomeScreen,
            modifier = Modifier.testTag("page_actions_add_to_home"),
        )
    }
}

@Composable
private fun PageActionsSplitRow(
    icon: ImageVector,
    label: String,
    subtitle: String?,
    enabled: Boolean,
    onMainClick: () -> Unit,
    onGearClick: () -> Unit,
    gearContentDescription: String,
    gearTestTag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PageActionsRowItem(
            icon = icon,
            label = label,
            subtitle = subtitle,
            enabled = enabled,
            onClick = onMainClick,
            modifier = Modifier.weight(1f),
        )
        VerticalDivider(
            modifier = Modifier.height(22.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
        IconButton(
            onClick = onGearClick,
            modifier = Modifier.size(48.dp).testTag(gearTestTag),
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = gearContentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun PageActionsRowItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .alpha(if (enabled) 1f else 0.45f)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = LocalProstoTypography.current.bodyMd.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = LocalProstoTypography.current.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) trailing()
    }
}
