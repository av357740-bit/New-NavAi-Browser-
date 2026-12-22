package com.jestk.browser.engine.gecko

import com.jestk.browser.engine.core.BrowserCookieBridge
import com.jestk.browser.engine.core.BrowserEngineType
import kotlinx.coroutines.suspendCancellableCoroutine
import org.mozilla.geckoview.StorageController
import kotlin.coroutines.resume

/**
 * [BrowserCookieBridge] for Mozilla GeckoView.
 *
 * GeckoView maintains its own NSS/SQLite cookie jar separate from Android System WebView's
 * `CookieManager` (Q12). Clearing routes directly through [StorageController]; reading/writing
 * arbitrary cookie headers delegates to the optional `navai-bridge` extension port (Phase 7).
 */
class GeckoCookieBridge(
    private val storageControllerProvider: () -> StorageController? = {
        GeckoRuntimeHolder.peek()?.storageController
    },
    private val closePrivateSessions: () -> Unit = {},
    private val bridgeReader: (suspend (url: String, isIncognito: Boolean) -> String?)? = null,
    private val bridgeWriter: (suspend (url: String, cookieHeader: String, isIncognito: Boolean) -> Unit)? = null,
) : BrowserCookieBridge {

    override suspend fun getCookies(url: String, isIncognito: Boolean): String? =
        bridgeReader?.invoke(url, isIncognito)

    override suspend fun setCookie(url: String, cookieHeader: String, isIncognito: Boolean) {
        bridgeWriter?.invoke(url, cookieHeader, isIncognito)
    }

    override suspend fun clearCookies(isIncognito: Boolean) {
        if (isIncognito) {
            closePrivateSessions()
            return
        }
        val controller = storageControllerProvider() ?: return
        val mask = StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.AUTH_SESSIONS
        suspendCancellableCoroutine { cont ->
            controller.clearData(mask).accept(
                { if (cont.isActive) cont.resume(Unit) },
                { if (cont.isActive) cont.resume(Unit) },
            )
        }
    }

    /** Clears cookies and auth sessions for a single base domain (e.g. `example.com`). */
    suspend fun clearCookiesForDomain(baseDomain: String) {
        val cleaned = baseDomain.trim()
        if (cleaned.isEmpty()) return
        val controller = storageControllerProvider() ?: return
        val mask = StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.AUTH_SESSIONS
        suspendCancellableCoroutine { cont ->
            controller.clearDataFromBaseDomain(cleaned, mask).accept(
                { if (cont.isActive) cont.resume(Unit) },
                { if (cont.isActive) cont.resume(Unit) },
            )
        }
    }

    /** Clears all browsing data isolated inside a specific workspace `contextId`. */
    fun clearWorkspaceContext(contextId: String) {
        val cleaned = contextId.trim()
        if (cleaned.isEmpty()) return
        storageControllerProvider()?.clearDataForSessionContext(cleaned)
    }
}

/**
 * Helper for notifying users honestly when switching between engines with separate cookie jars
 * (WebView ↔ GeckoView requires a one-time re-login, Q12).
 */
object CookieMigrationNotice {
    fun shouldShowOneTimeSwitchNotice(
        previousEngine: BrowserEngineType?,
        newEngine: BrowserEngineType,
    ): Boolean = previousEngine != null && previousEngine != newEngine
}
