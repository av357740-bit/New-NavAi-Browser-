package com.jestk.browser.engine.gecko.extensions

import com.jestk.browser.engine.core.ExtensionInstallError
import com.jestk.browser.engine.core.ExtensionInstallResult
import com.jestk.browser.engine.core.ExtensionSource
import org.mozilla.geckoview.WebExtension
import java.util.Locale

/**
 * Translates GeckoView 153 [WebExtension.InstallException.ErrorCodes] into the 11
 * engine-agnostic [ExtensionInstallError] reasons (Q9) and validates install URIs.
 */
object GeckoExtensionErrorMapper {

    /** Maps a GeckoView `InstallException.ErrorCodes` integer to [ExtensionInstallError]. */
    fun fromGeckoCode(code: Int): ExtensionInstallError = when (code) {
        WebExtension.InstallException.ErrorCodes.ERROR_NETWORK_FAILURE ->
            ExtensionInstallError.DOWNLOAD_ERROR
        WebExtension.InstallException.ErrorCodes.ERROR_INCORRECT_HASH,
        WebExtension.InstallException.ErrorCodes.ERROR_CORRUPT_FILE,
        -> ExtensionInstallError.PACKAGE_CORRUPT
        WebExtension.InstallException.ErrorCodes.ERROR_FILE_ACCESS ->
            ExtensionInstallError.STORAGE_ERROR
        WebExtension.InstallException.ErrorCodes.ERROR_SIGNEDSTATE_REQUIRED,
        WebExtension.InstallException.ErrorCodes.ERROR_INVALID_DOMAIN,
        -> ExtensionInstallError.SIGNATURE_INVALID
        WebExtension.InstallException.ErrorCodes.ERROR_INCORRECT_ID,
        WebExtension.InstallException.ErrorCodes.ERROR_UNEXPECTED_ADDON_TYPE,
        WebExtension.InstallException.ErrorCodes.ERROR_UNEXPECTED_ADDON_VERSION,
        -> ExtensionInstallError.IDENTITY_MISMATCH
        WebExtension.InstallException.ErrorCodes.ERROR_INCOMPATIBLE ->
            ExtensionInstallError.INCOMPATIBLE_VERSION
        WebExtension.InstallException.ErrorCodes.ERROR_UNSUPPORTED_ADDON_TYPE ->
            ExtensionInstallError.UNSUPPORTED_PLATFORM
        WebExtension.InstallException.ErrorCodes.ERROR_BLOCKLISTED,
        WebExtension.InstallException.ErrorCodes.ERROR_SOFT_BLOCKED,
        -> ExtensionInstallError.BLOCKLISTED
        WebExtension.InstallException.ErrorCodes.ERROR_ADMIN_INSTALL_ONLY ->
            ExtensionInstallError.ENTERPRISE_ONLY
        WebExtension.InstallException.ErrorCodes.ERROR_USER_CANCELED ->
            ExtensionInstallError.USER_CANCELLED
        WebExtension.InstallException.ErrorCodes.ERROR_POSTPONED ->
            ExtensionInstallError.RESTART_REQUIRED
        else -> ExtensionInstallError.DOWNLOAD_ERROR
    }

    /** Converts any install/update throwable into a structured [ExtensionInstallResult.Failure]. */
    fun fromThrowable(error: Throwable): ExtensionInstallResult.Failure {
        val reason = if (error is WebExtension.InstallException) {
            fromGeckoCode(error.code)
        } else {
            ExtensionInstallError.DOWNLOAD_ERROR
        }
        return ExtensionInstallResult.Failure(
            reason = reason,
            detail = error.message,
        )
    }

    /** Infers the [ExtensionSource] label for a given install URI. */
    fun classifySource(uri: String): ExtensionSource {
        val lower = uri.trim().lowercase(Locale.US)
        return when {
            lower.startsWith("resource://") -> ExtensionSource.BUILTIN
            lower.startsWith("file://") || lower.startsWith("content://") -> ExtensionSource.LOCAL_FILE
            lower.contains("addons.mozilla.org") -> ExtensionSource.AMO
            else -> ExtensionSource.URL
        }
    }

    /**
     * Remote installs must use HTTPS so `.xpi` packages cannot be tampered with in transit (Q10).
     * Local `file://` / `content://` picks are handled by `installFromFile`.
     */
    fun isAllowedRemoteInstallUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > "https://".length
    }

    /** Allows only explicit local Android file/content URIs for `.xpi` sideloading. */
    fun isAllowedLocalFileUri(uri: String): Boolean {
        val trimmed = uri.trim()
        return trimmed.startsWith("file://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true)
    }
}
