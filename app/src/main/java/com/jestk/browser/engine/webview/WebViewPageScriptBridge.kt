package com.jestk.browser.engine.webview

import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.core.PageScriptBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Adapter implementing [PageScriptBridge] over `WebView.evaluateJavascript`.
 * Keeps the async contract identical to the future GeckoView `navai-bridge` native port.
 */
class WebViewPageScriptBridge(
    private val pool: WebViewPool,
) : PageScriptBridge {
    override suspend fun sendCommand(
        tabId: String,
        action: String,
        payloadJson: String,
    ): Result<String> = withContext(Dispatchers.Main.immediate) {
        val webView = pool.getWebView(tabId)
            ?: return@withContext Result.failure(IllegalStateException("No WebView for tab $tabId"))
        // Raw JS actions are dispatched directly when `action == "eval"`; structured commands follow in Phase 7.
        if (action != ACTION_EVAL) {
            return@withContext Result.failure(UnsupportedOperationException("Unsupported script action: $action"))
        }
        suspendCancellableCoroutine { cont ->
            runCatching {
                webView.evaluateJavascript(payloadJson) { raw ->
                    if (cont.isActive) cont.resume(Result.success(raw ?: "null"))
                }
            }.onFailure { err ->
                if (cont.isActive) cont.resume(Result.failure(err))
            }
        }
    }

    companion object {
        const val ACTION_EVAL = "eval"
    }
}
