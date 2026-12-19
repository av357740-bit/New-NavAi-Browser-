package com.jestk.browser.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.domain.model.WebPrefs
import com.jestk.browser.ui.components.MenuGroups
import com.jestk.browser.ui.theme.LocalProstoTypography

private val RowShape = RoundedCornerShape(20.dp)

/**
 * The tab menu's way into the site settings page. It hides three switches, so it names under its title,
 * in the accent colour, whatever differs from a plain page. A null [prefs] means they cannot be changed here.
 */
@Composable
internal fun TabMenuSiteSettingsRow(
    isSiteAllowlisted: Boolean,
    prefs: WebPrefs?,
    onClick: () -> Unit,
) {
    val changes =
        listOfNotNull(
            if (isSiteAllowlisted) stringResource(R.string.tab_context_blocking_off) else null,
            if (prefs?.javaScript == false) stringResource(R.string.tab_context_javascript_off) else null,
            if (prefs?.desktopUa == true) stringResource(R.string.tab_context_desktop_site) else null,
            if (prefs?.textZoom != null && prefs.textZoom != 100) stringResource(R.string.tab_context_zoom_percent, prefs.textZoom) else null,
        ).joinToString("\n")
    SiteSettingsRowLayout(
        icon = Icons.Default.Tune,
        label = stringResource(R.string.tab_context_site_settings),
        modifier =
            Modifier
                .clip(RowShape)
                .clickable(role = Role.Button, onClick = onClick)
                .testTag("tab_context_site_settings"),
        summary = changes.ifEmpty { null },
        trailing = Icons.AutoMirrored.Filled.KeyboardArrowRight,
    )
}

/** The second page of the tab menu: the blocking, JavaScript and desktop site switches of that tab. */
internal fun MenuGroups.tabMenuSiteSettingsPage(
    onBack: () -> Unit,
    isSiteAllowlisted: Boolean,
    onToggleBlocking: (() -> Unit)?,
    prefs: WebPrefs,
    onWebPrefsChange: ((WebPrefs) -> Unit)?,
) {
    group {
        PopupMenuItem(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            label = stringResource(R.string.tab_context_site_settings),
            isActive = false,
            onClick = onBack,
            modifier = Modifier.testTag("tab_context_site_back"),
        )
    }
    group {
        if (onToggleBlocking != null) {
            SiteSwitchRow(
                icon = Icons.Default.Shield,
                label = stringResource(R.string.tab_context_site_blocking),
                checked = !isSiteAllowlisted,
                testTag = "tab_context_blocking",
                onToggle = onToggleBlocking,
            )
        }
        if (onWebPrefsChange != null) {
            SiteSwitchRow(
                icon = Icons.Default.Code,
                label = stringResource(R.string.workspace_javascript),
                checked = prefs.javaScript,
                testTag = "tab_context_javascript",
                onToggle = { onWebPrefsChange(prefs.copy(javaScript = !prefs.javaScript)) },
            )
            SiteSwitchRow(
                icon = Icons.Default.Computer,
                label = stringResource(R.string.tab_context_desktop_site),
                checked = prefs.desktopUa,
                testTag = "tab_context_user_agent",
                onToggle = { onWebPrefsChange(prefs.copy(desktopUa = !prefs.desktopUa)) },
            )
            SiteZoomRow(
                zoom = prefs.textZoom,
                onZoomChange = { newZoom -> onWebPrefsChange(prefs.copy(textZoom = newZoom)) },
            )
        }
    }
}

/** A setting that is on when ticked. */
@Composable
private fun SiteSwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    testTag: String,
    onToggle: () -> Unit,
) {
    SiteSettingsRowLayout(
        icon = icon,
        label = label,
        modifier =
            Modifier
                .clip(RowShape)
                .toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })
                .testTag(testTag),
        trailing = Icons.Default.Check.takeIf { checked },
        trailingAccent = true,
    )
}

/** The look of [PopupMenuItem], with a second line and a trailing icon whose slot stays when it is empty. */
@Composable
private fun SiteSettingsRowLayout(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    trailing: ImageVector?,
    summary: String? = null,
    trailingAccent: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val typography = LocalProstoTypography.current
    val changed = summary != null
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (changed) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                // Full width like the other rows: the width test reads a wrapped-to-text label as cut.
                modifier = Modifier.fillMaxWidth(),
                style = typography.bodyMd.copy(fontWeight = if (changed) FontWeight.SemiBold else FontWeight.Medium),
                color = if (changed) colors.primary else colors.onSurface,
            )
            if (summary != null) {
                Text(text = summary, modifier = Modifier.fillMaxWidth(), style = typography.labelMd, color = colors.primary)
            }
        }
        val trailingModifier = Modifier.size(20.dp)
        if (trailing != null) {
            val tint = if (trailingAccent) colors.primary else colors.onSurfaceVariant
            Icon(trailing, contentDescription = null, tint = tint, modifier = trailingModifier)
        } else {
            Spacer(trailingModifier)
        }
    }
}

@Composable
private fun SiteZoomRow(
    zoom: Int,
    onZoomChange: (Int) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .clip(RowShape)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("tab_context_zoom"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.ZoomIn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = stringResource(R.string.tab_context_zoom),
            style = LocalProstoTypography.current.bodyMd,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { onZoomChange((zoom - 10).coerceAtLeast(50)) },
            modifier = Modifier.size(32.dp),
            enabled = zoom > 50,
        ) {
            Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = stringResource(R.string.tab_context_zoom_decrease),
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = stringResource(R.string.tab_context_zoom_percent, zoom),
            style = LocalProstoTypography.current.labelMd.copy(fontWeight = FontWeight.SemiBold),
            color = if (zoom != 100) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = { onZoomChange(100) })
                    .padding(horizontal = 6.dp, vertical = 4.dp),
        )
        IconButton(
            onClick = { onZoomChange((zoom + 10).coerceAtMost(250)) },
            modifier = Modifier.size(32.dp),
            enabled = zoom < 250,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.tab_context_zoom_increase),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
