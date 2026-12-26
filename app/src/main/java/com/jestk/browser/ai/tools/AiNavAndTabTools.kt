package com.jestk.browser.ai.tools

import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiBrowserBridge
import com.jestk.browser.ai.SensitiveDomainGuard
import com.jestk.browser.ai.ToolExecutionException
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Tools 1..8: Navigation and Tab management. */
internal object AiNavAndTabTools {

    suspend fun openUrl(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val url = args.optString("url").trim()
        if (url.isBlank()) throw ToolExecutionException("invalid_arguments", "Empty url")
        if (!isAllowedHttpUrl(url)) {
            throw ToolExecutionException("blocked_sensitive_domain", "Only http/https URLs are permitted")
        }
        val tabId = args.optString("tabId").ifBlank { null }
        val active = AiBrowserBridge.activeTab()
        val targetTab = if (tabId != null) AiBrowserBridge.allTabs().find { it.id == tabId } else active
        if (SensitiveDomainGuard.isSensitive(url, targetTab?.isIncognito ?: false)) {
            throw ToolExecutionException("blocked_sensitive_domain", "Refused to automate sensitive/incognito navigation")
        }
        val isActiveTarget = tabId == null || tabId == active?.id
        var wv = AiBrowserBridge.webViewFor(targetTab?.id)
        var gecko = AiBrowserBridge.geckoControllerFor(targetTab?.id)
            ?: targetTab?.let { if (wv == null) AiBrowserBridge.ensureGeckoController(it) else null }
        val prevUrl = when {
            wv != null -> withContext(Dispatchers.Main) { wv.url.orEmpty() }
            gecko != null -> gecko.currentUrl.value.orEmpty()
            else -> targetTab?.url
        }
        val dispatched = withContext(Dispatchers.Main) {
            when {
                isActiveTarget && AiBrowserBridge.dispatchEvent(BrowserUiEvent.LoadUrl(url)) -> true
                wv != null -> { wv.loadUrl(url); true }
                gecko != null -> { gecko.loadUrl(url); true }
                else -> false
            }
        }
        if (!dispatched) throw ToolExecutionException("device_offline", "Could not dispatch loadUrl")
        AiActionBannerController.show("Opening page")
        if (wv == null && gecko == null) {
            repeat(25) {
                delay(120L)
                val resolvedId = AiBrowserBridge.activeTab()?.id
                wv = AiBrowserBridge.webViewFor(resolvedId)
                gecko = AiBrowserBridge.geckoControllerFor(resolvedId)
                if (wv != null || gecko != null) return@repeat
            }
        }
        val resolvedWv = wv
        val resolvedGecko = gecko
        if (resolvedWv != null) {
            AiToolHelpers.waitForPageCommit(resolvedWv, prevUrl, timeoutMs = 12_000L)
            val (finalUrl, title) = withContext(Dispatchers.Main) { resolvedWv.url.orEmpty() to resolvedWv.title.orEmpty() }
            return JSONObject().put("url", finalUrl).put("title", title).put("engine", "webview")
        }
        if (resolvedGecko != null) {
            AiToolHelpers.waitForGeckoPageCommit(resolvedGecko, prevUrl, timeoutMs = 12_000L)
            val updated = AiBrowserBridge.allTabs().find { it.id == resolvedGecko.tabId }
            val finalUrl = resolvedGecko.currentUrl.value.orEmpty().ifBlank { updated?.url.orEmpty() }.ifBlank { url }
            return JSONObject().put("url", finalUrl).put("title", updated?.title.orEmpty()).put("engine", "geckoview")
        }
        throw ToolExecutionException("tab_missing", "Browser engine unavailable after loadUrl")
    }

    private fun isAllowedHttpUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    suspend fun backForward(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val dir = args.optString("direction").lowercase()
        if (dir != "back" && dir != "forward") {
            throw ToolExecutionException("invalid_arguments", "direction must be back or forward")
        }
        val tab = AiToolHelpers.resolveTab(args.optString("tabId").ifBlank { null })
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv != null) {
            val prevUrl = withContext(Dispatchers.Main) { wv.url.orEmpty() }
            val moved = withContext(Dispatchers.Main) {
                if (dir == "back") { if (wv.canGoBack()) { wv.goBack(); true } else false }
                else { if (wv.canGoForward()) { wv.goForward(); true } else false }
            }
            if (moved) AiToolHelpers.waitForPageCommit(wv, prevUrl, timeoutMs = 8_000L)
            val (finalUrl, title) = withContext(Dispatchers.Main) { wv.url.orEmpty() to wv.title.orEmpty() }
            return JSONObject().put("moved", moved).put("url", finalUrl).put("title", title).put("engine", "webview")
        }
        val gecko = AiBrowserBridge.geckoControllerFor(tab.id)
            ?: throw ToolExecutionException("tab_missing", "No live WebView or GeckoView session for tab: ${tab.id}")
        val prevUrl = gecko.currentUrl.value.orEmpty()
        val moved = withContext(Dispatchers.Main) {
            if (dir == "back") gecko.goBack() else gecko.goForward()
        }
        if (moved) AiToolHelpers.waitForGeckoPageCommit(gecko, prevUrl, timeoutMs = 8_000L)
        val updated = AiBrowserBridge.allTabs().find { it.id == tab.id }
        val finalUrl = gecko.currentUrl.value.orEmpty().ifBlank { updated?.url.orEmpty() }
        return JSONObject().put("moved", moved).put("url", finalUrl).put("title", updated?.title.orEmpty()).put("engine", "geckoview")
    }

    suspend fun reloadPage(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tab = AiToolHelpers.resolveTab(args.optString("tabId").ifBlank { null })
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv != null) {
            withContext(Dispatchers.Main) { wv.reload() }
            AiActionBannerController.show("Reloading page")
            delay(250L)
            AiToolHelpers.waitForPageCommit(wv, previousUrl = null, timeoutMs = 10_000L)
            val (finalUrl, title) = withContext(Dispatchers.Main) { wv.url.orEmpty() to wv.title.orEmpty() }
            return JSONObject().put("reloaded", true).put("url", finalUrl).put("title", title).put("engine", "webview")
        }
        val gecko = AiBrowserBridge.geckoControllerFor(tab.id)
            ?: throw ToolExecutionException("tab_missing", "No live WebView or GeckoView session for tab: ${tab.id}")
        withContext(Dispatchers.Main) { gecko.reload() }
        AiActionBannerController.show("Reloading page")
        delay(250L)
        AiToolHelpers.waitForGeckoPageCommit(gecko, previousUrl = null, timeoutMs = 10_000L)
        val updated = AiBrowserBridge.allTabs().find { it.id == tab.id }
        val finalUrl = gecko.currentUrl.value.orEmpty().ifBlank { updated?.url.orEmpty() }
        return JSONObject().put("reloaded", true).put("url", finalUrl).put("title", updated?.title.orEmpty()).put("engine", "geckoview")
    }

    suspend fun listTabs(@Suppress("UNUSED_PARAMETER") rawId: Any?, @Suppress("UNUSED_PARAMETER") args: JSONObject): JSONObject {
        val state = AiBrowserBridge.uiState() ?: throw ToolExecutionException("device_offline", "Browser not attached")
        val tabs = AiBrowserBridge.allTabs()
        val arr = JSONArray()
        tabs.forEach { tab ->
            arr.put(
                JSONObject()
                    .put("id", tab.id)
                    .put("url", tab.url)
                    .put("title", tab.title)
                    .put("active", tab.id == state.activeTabId)
                    .put("incognito", tab.isIncognito)
                    .put("engine", AiBrowserBridge.engineNameFor(tab.id)),
            )
        }
        return JSONObject()
            .put("tabs", arr)
            .put("count", tabs.size)
            .put("browserAttached", true)
            .put("activeEngine", AiBrowserBridge.activeEngineName())
    }

    suspend fun openTab(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val url = args.optString("url").trim()
        if (url.isNotBlank()) {
            if (!isAllowedHttpUrl(url) || SensitiveDomainGuard.isSensitive(url, isIncognito = false)) {
                throw ToolExecutionException("blocked_sensitive_domain", "Refused to open sensitive or non-http URL")
            }
        }
        val beforeIds = AiBrowserBridge.allTabs().map { it.id }.toSet()
        val ok = withContext(Dispatchers.Main) {
            AiBrowserBridge.dispatchEvent(BrowserUiEvent.OpenNewTab(url = url))
        }
        if (!ok) throw ToolExecutionException("device_offline", "Browser not attached")
        AiActionBannerController.show("Opening tab")
        var newId = ""
        repeat(20) {
            delay(100L)
            val added = AiBrowserBridge.allTabs().firstOrNull { it.id !in beforeIds }
            if (added != null) {
                newId = added.id
                return@repeat
            }
        }
        val activeId = newId.ifBlank { AiBrowserBridge.activeTab()?.id.orEmpty() }
        return JSONObject().put("tabId", activeId).put("url", url)
    }

    suspend fun switchTab(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId")
        val target = AiBrowserBridge.allTabs().find { it.id == tabId }
            ?: throw ToolExecutionException("tab_missing", "Tab not found: $tabId")
        withContext(Dispatchers.Main) {
            AiBrowserBridge.dispatchEvent(BrowserUiEvent.SelectTab(tabId))
        }
        AiActionBannerController.show("Switching tab")
        repeat(20) {
            delay(80L)
            if (AiBrowserBridge.uiState()?.activeTabId == tabId) return@repeat
        }
        return JSONObject().put("tabId", target.id).put("url", target.url).put("title", target.title)
    }

    suspend fun closeTab(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        if (AiBrowserBridge.uiState() == null) throw ToolExecutionException("device_offline", "Browser not attached")
        val tabId = args.optString("tabId").ifBlank { AiBrowserBridge.activeTab()?.id.orEmpty() }
        if (tabId.isBlank() || AiBrowserBridge.allTabs().none { it.id == tabId }) {
            throw ToolExecutionException("tab_missing", "Tab not found: $tabId")
        }
        withContext(Dispatchers.Main) {
            AiBrowserBridge.dispatchEvent(BrowserUiEvent.CloseTab(tabId))
        }
        AiActionBannerController.show("Closing tab")
        delay(200L)
        return JSONObject().put("closedTabId", tabId).put("remainingCount", AiBrowserBridge.allTabs().size)
    }

    suspend fun closeDuplicateTabs(@Suppress("UNUSED_PARAMETER") rawId: Any?, @Suppress("UNUSED_PARAMETER") args: JSONObject): JSONObject {
        if (AiBrowserBridge.uiState() == null) throw ToolExecutionException("device_offline", "Browser not attached")
        val tabs = AiBrowserBridge.allTabs()
        val seen = mutableSetOf<String>()
        val closedIds = JSONArray()
        tabs.forEach { tab ->
            val key = tab.url.trim().lowercase()
            if (key.isNotBlank() && !key.startsWith("about:") && !seen.add(key)) {
                withContext(Dispatchers.Main) { AiBrowserBridge.dispatchEvent(BrowserUiEvent.CloseTab(tab.id)) }
                closedIds.put(tab.id)
            }
        }
        delay(200L)
        return JSONObject()
            .put("closedIds", closedIds)
            .put("closedCount", closedIds.length())
            .put("remainingCount", AiBrowserBridge.allTabs().size)
    }
}
