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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val ENGINE_PREFS_NAME = "navai_engine_prefs"

/** Reactive preference wrapper storing [SettingKeys.BROWSER_ENGINE] cleanly across restarts. */
object BrowserEnginePreferenceStore {
    private val _engine = MutableStateFlow(BrowserEngineType.DEFAULT)
    val engine: StateFlow<BrowserEngineType> = _engine.asStateFlow()

    fun load(context: Context): BrowserEngineType {
        val raw = context.getSharedPreferences(ENGINE_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(SettingKeys.BROWSER_ENGINE, null)
        val parsed = BrowserEngineType.fromStorageKey(raw)
        if (_engine.value != parsed) {
            _engine.value = parsed
        }
        return parsed
    }

    fun save(context: Context, engine: BrowserEngineType) {
        context.getSharedPreferences(ENGINE_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(SettingKeys.BROWSER_ENGINE, engine.storageKey)
            .apply()
        _engine.value = engine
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
    BrowserEnginePreferenceStore.load(context)
    val selectedEngine by BrowserEnginePreferenceStore.engine.collectAsState()
    val restartNote = stringResource(R.string.engine_restart_notice)

    SettingsSectionHeader(title = stringResource(R.string.settings_group_engine))
    SettingsGroup {
        row {
            EngineChoiceRow(
                title = stringResource(R.string.engine_webview_title),
                summary = stringResource(R.string.engine_webview_summary),
                selected = selectedEngine == BrowserEngineType.WEBVIEW,
                onClick = {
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
