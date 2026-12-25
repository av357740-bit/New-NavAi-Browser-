package com.jestk.browser.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.data.local.entity.SettingKeys
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.ui.components.GroupedRow
import com.jestk.browser.ui.theme.LocalProstoTypography

private const val ENGINE_PREFS_NAME = "navai_engine_prefs"

/** Lightweight preference wrapper storing [SettingKeys.BROWSER_ENGINE] cleanly across restarts. */
object BrowserEnginePreferenceStore {
    fun load(context: Context): BrowserEngineType {
        val raw = context.getSharedPreferences(ENGINE_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(SettingKeys.BROWSER_ENGINE, null)
        return BrowserEngineType.fromStorageKey(raw)
    }

    fun save(context: Context, engine: BrowserEngineType) {
        context.getSharedPreferences(ENGINE_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(SettingKeys.BROWSER_ENGINE, engine.storageKey)
            .apply()
    }
}

/**
 * Settings -> Advanced section allowing users to choose between lightweight WebView and
 * extension-capable GeckoView, plus a direct note/entry for extensions and Violentmonkey scripts.
 */
@Composable
internal fun SettingsEngineSection(
    onOpenExtensions: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var selectedEngine by remember(context) { mutableStateOf(BrowserEnginePreferenceStore.load(context)) }
    val restartNote = stringResource(R.string.engine_restart_notice)

    SettingsSectionHeader(title = stringResource(R.string.settings_group_engine))
    SettingsGroup {
        row {
            EngineChoiceRow(
                title = stringResource(R.string.engine_webview_title),
                summary = stringResource(R.string.engine_webview_summary),
                selected = selectedEngine == BrowserEngineType.WEBVIEW,
                onClick = {
                    selectedEngine = BrowserEngineType.WEBVIEW
                    BrowserEnginePreferenceStore.save(context, BrowserEngineType.WEBVIEW)
                },
            )
        }
        row {
            EngineChoiceRow(
                title = stringResource(R.string.engine_geckoview_title),
                summary = stringResource(R.string.engine_geckoview_summary),
                selected = selectedEngine == BrowserEngineType.GECKOVIEW,
                onClick = {
                    selectedEngine = BrowserEngineType.GECKOVIEW
                    BrowserEnginePreferenceStore.save(context, BrowserEngineType.GECKOVIEW)
                },
            )
        }
        if (onOpenExtensions != null) {
            row {
                SettingClickableRow(
                    icon = Icons.Default.Extension,
                    title = stringResource(R.string.extensions_title),
                    summary = stringResource(R.string.engine_extensions_row_summary),
                    onClick = onOpenExtensions,
                )
            }
        }
    }
    Text(
        text = restartNote,
        style = LocalProstoTypography.current.bodySm,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .semantics { contentDescription = restartNote },
    )
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun EngineChoiceRow(
    title: String,
    summary: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val position = LocalRowPosition.current
    GroupedRow(index = position.index, count = position.count, onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = LocalProstoTypography.current.bodyMd,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = LocalProstoTypography.current.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
