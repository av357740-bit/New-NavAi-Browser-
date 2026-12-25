package com.jestk.browser.ui.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.engine.gecko.extensions.PendingExtensionInstallPrompt

/**
 * Explicit Material 3 confirmation dialog shown whenever an `.xpi` extension is installed from
 * Mozilla Add-ons (`addons.mozilla.org`) inside a live GeckoView tab.
 */
@Composable
internal fun ExtensionInstallPromptDialog(
    prompt: PendingExtensionInstallPrompt,
) {
    var allowPrivate by remember(prompt.extensionId) { mutableStateOf(false) }
    val allAccess = remember(prompt) { prompt.permissions + prompt.origins }

    AlertDialog(
        onDismissRequest = { prompt.respond(granted = false, allowPrivate = false) },
        title = {
            Text(
                text = stringResource(R.string.extension_install_prompt_title, prompt.name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.extension_install_prompt_version, prompt.version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (allAccess.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.extension_install_prompt_permissions_label),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    allAccess.forEach { item ->
                        Text(
                            text = stringResource(R.string.extension_install_prompt_permission_item, item),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = allowPrivate,
                        onCheckedChange = { allowPrivate = it },
                    )
                    Text(
                        text = stringResource(R.string.extensions_allow_private),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { prompt.respond(granted = true, allowPrivate = allowPrivate) }) {
                Text(stringResource(R.string.extension_install_prompt_add))
            }
        },
        dismissButton = {
            TextButton(onClick = { prompt.respond(granted = false, allowPrivate = false) }) {
                Text(stringResource(R.string.extension_install_prompt_cancel))
            }
        },
    )
}
