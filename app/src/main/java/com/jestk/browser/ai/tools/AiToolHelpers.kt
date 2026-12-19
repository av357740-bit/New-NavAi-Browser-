package com.jestk.browser.ai.tools

import android.webkit.WebView
import com.jestk.browser.ai.AiBrowserBridge
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiRunPauseController
import com.jestk.browser.ai.SensitiveDomainGuard
import com.jestk.browser.ai.ToolExecutionException
import com.jestk.browser.engine.JestkWebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** Shared WebView, safety, JS-evaluation, and snapshot helpers for all 32 AI tools. */
internal object AiToolHelpers {

    private val previousSnapshots = ConcurrentHashMap<String, String>()

    fun requireWebView(tabId: String? = null): WebView {
        if (AiBrowserBridge.uiState() == null) {
            throw ToolExecutionException("device_offline", "Browser UI is not attached")
        }
        val targetTab = if (!tabId.isNullOrBlank()) {
            AiBrowserBridge.allTabs().find { it.id == tabId }
                ?: throw ToolExecutionException("tab_missing", "Tab not found: $tabId")
        } else {
            AiBrowserBridge.activeTab()
                ?: throw ToolExecutionException("tab_missing", "No active tab")
        }
        return AiBrowserBridge.webViewFor(targetTab.id)
            ?: throw ToolExecutionException("tab_missing", "WebView unavailable for tab: ${targetTab.id}")
    }

    suspend fun guardSensitiveAndChallenge(webView: WebView, tabId: String? = null) {
        val tab = if (!tabId.isNullOrBlank()) {
            AiBrowserBridge.allTabs().find { it.id == tabId }
        } else {
            AiBrowserBridge.activeTab()
        }
        val (url, title) = withContext(Dispatchers.Main) {
            webView.url.orEmpty() to webView.title.orEmpty()
        }
        val isIncognito = tab?.isIncognito ?: false
        if (SensitiveDomainGuard.isSensitive(url, isIncognito)) {
            throw ToolExecutionException(
                "blocked_sensitive_domain",
                if (isIncognito) "Automation refused in incognito tab" else "Automation blocked on sensitive domain",
            )
        }
        if (JestkWebViewClient.isSecurityChallengePage(url, title)) {
            throw ToolExecutionException("needs_human", "Security challenge active")
        }
    }

    suspend fun evalJs(webView: WebView, script: String): String = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            webView.evaluateJavascript(script) { raw ->
                if (cont.isActive) cont.resume(cleanJs(raw))
            }
        }
    }

    suspend fun waitForPageCommit(webView: WebView, previousUrl: String?, timeoutMs: Long = 10_000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val (progress, currentUrl) = withContext(Dispatchers.Main) {
                webView.progress to webView.url.orEmpty()
            }
            if (progress >= 80 && (previousUrl == null || currentUrl != previousUrl || progress == 100)) {
                return
            }
            delay(150L)
        }
    }

    suspend fun pausePoint(rawId: Any?) {
        val ok = AiRunPauseController.awaitIfPaused(rawId?.toString())
        if (!ok) throw ToolExecutionException("timeout_paused", "Paused hold ceiling exceeded")
    }

    fun saveSnapshot(tabId: String, text: String): String? = previousSnapshots.put(tabId, text)

    fun escapeJs(raw: String): String =
        raw.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("\r", "")

    fun cleanJs(raw: String?): String {
        if (raw == null || raw == "null") return ""
        val trimmed = raw.trim()
        return if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            runCatching { JSONObject("{\"v\":$trimmed}").getString("v") }
                .getOrElse { trimmed.substring(1, trimmed.length - 1) }
        } else {
            trimmed
        }
    }

    fun speedTagJson(): JSONObject = JSONObject().apply {
        put("automationSpeed", AiConnectorStore.automationSpeed.value.tag)
        val instruction = AiConnectorStore.speedInstruction.value.trim()
        if (instruction.isNotEmpty()) put("speedInstruction", instruction)
    }
}
