package com.jestk.browser.engine.core

import kotlinx.coroutines.flow.StateFlow

/** Where an installed WebExtension originated from. */
enum class ExtensionSource {
    AMO,
    URL,
    LOCAL_FILE,
    BUILTIN,
}

/**
 * All 11 distinct WebExtension installation failure reasons exposed by GeckoView,
 * so the UI always shows a clear explanation instead of a generic error.
 */
enum class ExtensionInstallError {
    DOWNLOAD_ERROR,
    PACKAGE_CORRUPT,
    STORAGE_ERROR,
    SIGNATURE_INVALID,
    IDENTITY_MISMATCH,
    INCOMPATIBLE_VERSION,
    UNSUPPORTED_PLATFORM,
    BLOCKLISTED,
    ENTERPRISE_ONLY,
    USER_CANCELLED,
    RESTART_REQUIRED,
}

/** Current toolbar/page action badge state reported by a WebExtension. */
data class ExtensionActionState(
    val title: String? = null,
    val badgeText: String? = null,
    val badgeBackgroundColorArgb: Int? = null,
    val enabled: Boolean = true,
)

/** Engine-agnostic snapshot of an installed extension (safe to share with future desktop UI). */
data class BrowserExtensionSummary(
    val id: String,
    val name: String,
    val version: String,
    val source: ExtensionSource,
    val enabled: Boolean,
    val allowPrivateBrowsing: Boolean = false,
    val pinnedToMenu: Boolean = false,
    val isBuiltIn: Boolean = false,
    val action: ExtensionActionState? = null,
)

/** Engine-agnostic result for WebExtension install/update operations. */
sealed interface ExtensionInstallResult {
    data class Success(val extension: BrowserExtensionSummary) : ExtensionInstallResult
    data class Failure(
        val reason: ExtensionInstallError,
        val detail: String? = null,
    ) : ExtensionInstallResult
}

/** Engine-agnostic contract for managing real WebExtensions (implemented in Phase 4). */
interface ExtensionManager {
    val extensions: StateFlow<List<BrowserExtensionSummary>>

    suspend fun installFromUrl(url: String): ExtensionInstallResult
    suspend fun installFromFile(pathOrUri: String): ExtensionInstallResult
    suspend fun setEnabled(extensionId: String, enabled: Boolean): Boolean
    suspend fun setAllowedInPrivateBrowsing(extensionId: String, allowed: Boolean): Boolean
    suspend fun uninstall(extensionId: String): Boolean
    suspend fun checkForUpdate(extensionId: String): ExtensionInstallResult
    fun openPopup(extensionId: String, tabId: String)
    fun openOptions(extensionId: String)
}
