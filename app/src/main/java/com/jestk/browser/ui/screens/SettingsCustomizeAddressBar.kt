package com.jestk.browser.ui.screens

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.R
import com.jestk.browser.ui.theme.LocalProstoTypography
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User-selectable shortcut shown in the left corner of the Address Bar. */
enum class AddressBarShortcut(
    val storageKey: String,
    val icon: ImageVector,
    @param:StringRes val labelRes: Int,
) {
    HOME("home", Icons.Default.Home, R.string.address_bar_shortcut_home),
    BACK("back", Icons.AutoMirrored.Filled.ArrowBack, R.string.address_bar_shortcut_back),
    FORWARD("forward", Icons.AutoMirrored.Filled.ArrowForward, R.string.address_bar_shortcut_forward),
    NEW_TAB("new_tab", Icons.Default.Add, R.string.address_bar_shortcut_new_tab),
    REFRESH("refresh", Icons.Default.Refresh, R.string.address_bar_shortcut_refresh),
    EXTENSION("extension", Icons.Default.Extension, R.string.address_bar_shortcut_extension),
    FAVORITES("favorites", Icons.Default.FavoriteBorder, R.string.address_bar_shortcut_favorites),
    ;

    companion object {
        val DEFAULT: AddressBarShortcut = EXTENSION

        fun fromStorageKey(raw: String?): AddressBarShortcut =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}

/** Reactive SharedPreferences store driving the live Address Bar corner shortcut. */
object AddressBarShortcutStore {
    private const val PREFS_NAME = "navai_address_bar_prefs"
    private const val KEY_SHORTCUT = "corner_shortcut"

    private val _shortcut = MutableStateFlow(AddressBarShortcut.DEFAULT)
    val shortcut: StateFlow<AddressBarShortcut> = _shortcut.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context): AddressBarShortcut {
        if (!loaded) {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SHORTCUT, null)
            _shortcut.value = AddressBarShortcut.fromStorageKey(raw)
            loaded = true
        }
        return _shortcut.value
    }

    fun save(context: Context, shortcut: AddressBarShortcut) {
        _shortcut.value = shortcut
        loaded = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SHORTCUT, shortcut.storageKey)
            .apply()
    }
}

/**
 * Preview bar + 7-option radio picker + explicit Save button for
 * Settings -> Appearance -> Customize Address Bar.
 * Shows the live icon preview on the right end matching the real top bar.
 */
@Composable
internal fun CustomizeAddressBarSection() {
    val context = LocalContext.current
    AddressBarShortcutStore.load(context)
    val savedShortcut by AddressBarShortcutStore.shortcut.collectAsState()
    var pendingSelection by remember(savedShortcut) { mutableStateOf(savedShortcut) }
    var justSaved by remember { mutableStateOf(false) }

    SettingsSectionHeader(title = stringResource(R.string.customize_address_bar_title))
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.customize_address_bar_preview_hint),
                    style = LocalProstoTypography.current.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Icon(
                    imageVector = pendingSelection.icon,
                    contentDescription = stringResource(pendingSelection.labelRes),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            AddressBarShortcut.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .selectable(
                            selected = pendingSelection == option,
                            role = Role.RadioButton,
                            onClick = {
                                pendingSelection = option
                                justSaved = false
                            },
                        )
                        .clickable {
                            pendingSelection = option
                            justSaved = false
                        }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = pendingSelection == option, onClick = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = if (pendingSelection == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(option.labelRes),
                        style = LocalProstoTypography.current.bodyMd.copy(
                            fontWeight = if (pendingSelection == option) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    AddressBarShortcutStore.save(context, pendingSelection)
                    justSaved = true
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(
                        if (justSaved && pendingSelection == savedShortcut) R.string.customize_address_bar_saved
                        else R.string.customize_address_bar_save,
                    ),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}
