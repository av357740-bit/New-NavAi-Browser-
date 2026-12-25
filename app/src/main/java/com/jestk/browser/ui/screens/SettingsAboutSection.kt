package com.jestk.browser.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.School
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.jestk.browser.R
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.HomeUiEvent

internal const val PRIVACY_POLICY_URL = "https://github.com/av357740-bit/navai-browser#privacy"

@Composable
internal fun SettingsAboutSection(
    onEvent: (BrowserUiEvent) -> Unit,
    context: Context,
) {
    var showLicenses by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Image(
            painter = painterResource(id = R.drawable.navai_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(28.dp)),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.credit_developed_by),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    SettingsSectionHeader(title = stringResource(R.string.settings_group_help))
    SettingsGroup {
        row {
            HyperlinkRow(
                icon = Icons.Default.School,
                title = stringResource(R.string.settings_tutorial_title),
                subtitle = stringResource(R.string.settings_tutorial_summary),
                onClick = { onEvent(HomeUiEvent.OpenTutorial) },
            )
        }

        row {
            HyperlinkRow(
                icon = Icons.AutoMirrored.Filled.Chat,
                title = stringResource(R.string.settings_about_feedback_title),
                subtitle = stringResource(R.string.settings_about_feedback_summary),
                onClick = {
                    onEvent(BrowserUiEvent.OpenFeedbackSheet)
                },
            )
        }

    }

    SettingsSectionHeader(title = stringResource(R.string.settings_group_project))
    SettingsGroup {
        row {
            HyperlinkRow(
                icon = Icons.Default.Public,
                title = stringResource(R.string.about_app_website_title),
                subtitle = stringResource(R.string.about_app_website_summary),
                onClick = { openLink(context, "https://github.com/av357740-bit/navai-browser") },
            )
        }

        row {
            HyperlinkRow(
                icon = Icons.Default.PrivacyTip,
                title = stringResource(R.string.about_app_privacy_title),
                subtitle = stringResource(R.string.about_app_privacy_summary),
                onClick = { openLink(context, PRIVACY_POLICY_URL) },
            )
        }

        row {
            HyperlinkRow(
                icon = Icons.Default.Code,
                title = stringResource(R.string.about_app_github_title),
                subtitle = stringResource(R.string.about_app_github_summary),
                onClick = { openLink(context, "https://github.com/av357740-bit/navai-browser") },
            )
        }

        row {
            HyperlinkRow(
                icon = Icons.Default.CloudQueue,
                title = stringResource(R.string.ai_settings_endpoint_title),
                subtitle = stringResource(R.string.ai_settings_endpoint_desc, com.jestk.browser.ai.AiConnectorStore.CONNECTOR_ENDPOINT),
                onClick = {},
            )
        }

        row {
            HyperlinkRow(
                icon = Icons.Default.Code,
                title = stringResource(R.string.about_based_on_title),
                subtitle = stringResource(R.string.about_based_on_summary),
                onClick = {},
            )
        }

        row {
            HyperlinkRow(
                icon = Icons.Default.Code,
                title = stringResource(R.string.settings_licenses_title),
                subtitle = stringResource(R.string.settings_licenses_summary),
                onClick = { showLicenses = true },
            )
        }
    }

    if (showLicenses) {
        SettingsLicensesDialog(
            onOpenUrl = { url -> openLink(context, url) },
            onDismiss = { showLicenses = false },
        )
    }
}

private fun openLink(
    context: Context,
    url: String,
) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(context, R.string.error_cannot_open_link, Toast.LENGTH_SHORT).show()
    }
}

/** Installed build's versionName, or "" when the package manager cannot tell. */
@Composable
internal fun rememberAppVersion(): String {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
}
