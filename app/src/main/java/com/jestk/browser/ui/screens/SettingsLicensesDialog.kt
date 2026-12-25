package com.jestk.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jestk.browser.R
import com.jestk.browser.ui.theme.LocalProstoTypography

/** Structured metadata for an open-source dependency disclosed in Settings -> About. */
data class OpenSourceNotice(
    val name: String,
    val version: String,
    val license: String,
    val sourceUrl: String,
)

/** Authoritative list of open-source notices (including MPL-2.0 disclosure for GeckoView 153). */
object OpenSourceNoticeCatalog {
    const val GECKOVIEW_VERSION = "153.0.20260810162159"
    const val MOZILLA_SOURCE_URL = "https://hg.mozilla.org/mozilla-central/"
    const val ANDROIDX_SOURCE_URL = "https://source.android.com/"
    const val READABILITY_SOURCE_URL = "https://github.com/mozilla/readability"

    val entries: List<OpenSourceNotice> = listOf(
        OpenSourceNotice(
            name = "Mozilla GeckoView",
            version = GECKOVIEW_VERSION,
            license = "MPL-2.0",
            sourceUrl = MOZILLA_SOURCE_URL,
        ),
        OpenSourceNotice(
            name = "Mozilla Readability",
            version = "0.6.0",
            license = "Apache-2.0",
            sourceUrl = READABILITY_SOURCE_URL,
        ),
        OpenSourceNotice(
            name = "AndroidX, Jetpack Compose & Room",
            version = "BOM / Room 2.8.5",
            license = "Apache-2.0",
            sourceUrl = ANDROIDX_SOURCE_URL,
        ),
        OpenSourceNotice(
            name = "Kotlin & Coroutines",
            version = "2.3.21",
            license = "Apache-2.0",
            sourceUrl = "https://github.com/JetBrains/kotlin",
        ),
        OpenSourceNotice(
            name = "Google ML Kit On-Device Translation",
            version = "Bundled On-Device",
            license = "Apache-2.0 / ML Kit Terms",
            sourceUrl = "https://developers.google.com/ml-kit",
        ),
    )
}

/**
 * Accessible open-source licenses dialog satisfying MPL-2.0 notice requirements for GeckoView.
 * Uses flexible wrapping heights so font scales 1.3-2.0 never clip text.
 */
@Composable
internal fun SettingsLicensesDialog(
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.licenses_dialog_title),
                style = LocalProstoTypography.current.headlineSm,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.licenses_mpl_notice,
                        OpenSourceNoticeCatalog.GECKOVIEW_VERSION,
                    ),
                    style = LocalProstoTypography.current.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()
                OpenSourceNoticeCatalog.entries.forEachIndexed { index, entry ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.licenses_entry_header, entry.name, entry.version),
                            style = LocalProstoTypography.current.bodyMd,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.licenses_entry_license, entry.license),
                            style = LocalProstoTypography.current.bodySm,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(
                            onClick = { onOpenUrl(entry.sourceUrl) },
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.licenses_view_source),
                                style = LocalProstoTypography.current.labelMd,
                            )
                        }
                    }
                    if (index < OpenSourceNoticeCatalog.entries.lastIndex) {
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.licenses_close),
                    style = LocalProstoTypography.current.labelMd,
                )
            }
        },
    )
}
