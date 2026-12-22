package com.jestk.browser.engine.webview

import android.webkit.CookieManager
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.core.BrowserCookieBridge
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Adapter implementing [BrowserCookieBridge] over Android System WebView's [CookieManager].
 */
class WebViewCookieBridge(
    private val cookieManagerProvider: () -> CookieManager = { CookieManager.getInstance() },
) : BrowserCookieBridge {
    override suspend fun getCookies(url: String, isIncognito: Boolean): String? =
        runCatching { cookieManagerProvider().getCookie(url) }.getOrNull()

    override suspend fun setCookie(url: String, cookieHeader: String, isIncognito: Boolean) {
        runCatching {
            val cm = cookieManagerProvider()
            cm.setCookie(url, cookieHeader)
            cm.flush()
        }
    }

    override suspend fun clearCookies(isIncognito: Boolean) {
        val cm = runCatching { cookieManagerProvider() }.getOrNull() ?: return
        suspendCancellableCoroutine { cont ->
            cm.removeAllCookies {
                runCatching { cm.flush() }
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    companion object {
        /** Creates a cookie bridge backed by [CookieManager] for the active WebView profile. */
        fun forPool(pool: WebViewPool, incognitoProfileName: String? = null): WebViewCookieBridge =
            WebViewCookieBridge {
                if (incognitoProfileName != null && pool.isMultiProfileSupported()) {
                    runCatching { pool.profileProvider(incognitoProfileName)?.cookieManager }
                        .getOrNull()
                        ?: CookieManager.getInstance()
                } else {
                    CookieManager.getInstance()
                }
            }
    }
}
