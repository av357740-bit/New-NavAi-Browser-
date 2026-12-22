package com.jestk.browser.ui.screens.extensions

import androidx.annotation.StringRes
import com.jestk.browser.R
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.core.ExtensionInstallError
import com.jestk.browser.engine.gecko.extensions.StarterExtensionEntry
import java.util.Locale

/** Maps all 11 GeckoView install failure reasons to localized user-facing messages (Q9). */
@StringRes
fun ExtensionInstallError.messageRes(): Int = when (this) {
    ExtensionInstallError.DOWNLOAD_ERROR -> R.string.extensions_error_download
    ExtensionInstallError.PACKAGE_CORRUPT -> R.string.extensions_error_corrupt
    ExtensionInstallError.STORAGE_ERROR -> R.string.extensions_error_storage
    ExtensionInstallError.SIGNATURE_INVALID -> R.string.extensions_error_signature
    ExtensionInstallError.IDENTITY_MISMATCH -> R.string.extensions_error_identity
    ExtensionInstallError.INCOMPATIBLE_VERSION -> R.string.extensions_error_incompatible
    ExtensionInstallError.UNSUPPORTED_PLATFORM -> R.string.extensions_error_unsupported
    ExtensionInstallError.BLOCKLISTED -> R.string.extensions_error_blocklisted
    ExtensionInstallError.ENTERPRISE_ONLY -> R.string.extensions_error_enterprise
    ExtensionInstallError.USER_CANCELLED -> R.string.extensions_error_cancelled
    ExtensionInstallError.RESTART_REQUIRED -> R.string.extensions_error_restart
}

/** Filtered snapshot rendered by [ExtensionsScreen]. */
data class FilteredExtensionsState(
    val installed: List<BrowserExtensionSummary>,
    val catalog: List<StarterExtensionEntry>,
)

/** Filters installed extensions and starter catalog entries case-insensitively. */
fun filterExtensions(
    query: String,
    installed: List<BrowserExtensionSummary>,
    catalog: List<StarterExtensionEntry>,
): FilteredExtensionsState {
    val needle = query.trim().lowercase(Locale.US)
    val installedIds = installed.map { it.id }.toSet()
    val filteredInstalled = if (needle.isEmpty()) {
        installed
    } else {
        installed.filter {
            it.name.lowercase(Locale.US).contains(needle) ||
                it.id.lowercase(Locale.US).contains(needle)
        }
    }
    val filteredCatalog = catalog.filter { entry ->
        if (needle.isEmpty()) {
            true
        } else {
            entry.name.lowercase(Locale.US).contains(needle) ||
                entry.description.lowercase(Locale.US).contains(needle) ||
                entry.id.lowercase(Locale.US).contains(needle)
        }
    }.sortedBy { it.id in installedIds }
    return FilteredExtensionsState(
        installed = filteredInstalled,
        catalog = filteredCatalog,
    )
}

/** Detects Chrome Web Store URLs so the helper banner can offer a 1-tap AMO search. */
fun isChromeWebStoreUrl(url: String?): Boolean {
    val lower = url?.trim()?.lowercase(Locale.US).orEmpty()
    if (lower.isEmpty()) return false
    return lower.startsWith("https://chromewebstore.google.com") ||
        lower.startsWith("http://chromewebstore.google.com") ||
        lower.startsWith("https://chrome.google.com/webstore") ||
        lower.startsWith("http://chrome.google.com/webstore")
}
