package com.jestk.browser.ai.tools

import com.jestk.browser.ai.AiBrowserBridge
import com.jestk.browser.ai.SensitiveDomainGuard
import com.jestk.browser.ai.ToolExecutionException
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Tools 33..37: Safe browser UI automation controls (V6 F9). */
internal object AiUiTools {

    suspend fun uiNewTab(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val url = args.optString("url").trim()
        if (url.isNotBlank()) {
            val lower = url.lowercase()
            val allowed = lower.startsWith("https://") || lower.startsWith("http://")
            if (!allowed || SensitiveDomainGuard.isSensitive(url, isIncognito = false)) {
                throw ToolExecutionException("blocked_sensitive_domain", "Refused to open sensitive or non-http URL")
            }
        }
        val beforeCount = AiBrowserBridge.allTabs().size
        val dispatched = AiBrowserBridge.dispatchEvent(BrowserUiEvent.OpenNewTab(url = url))
        if (!dispatched) throw ToolExecutionException("device_offline", "Browser UI is not attached")
        delay(120L)
        val active = AiBrowserBridge.activeTab()
        return JSONObject()
            .put("ok", true)
            .put("action", "ui-new-tab")
            .put("tabId", active?.id.orEmpty())
            .put("tabCountBefore", beforeCount)
            .put("tabCountAfter", AiBrowserBridge.allTabs().size)
    }

    suspend fun uiOpenSearch(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val query = args.optString("query").trim().ifBlank { args.optString("text").trim() }
        val prefill = query.ifBlank { null }
        val openInNewTab = args.optBoolean("openInNewTab", prefill == null)
        val dispatched = AiBrowserBridge.dispatchEvent(
            BrowserUiEvent.OpenSearch(prefilledUrl = prefill, openInNewTab = openInNewTab),
        )
        if (!dispatched) throw ToolExecutionException("device_offline", "Browser UI is not attached")
        return JSONObject()
            .put("ok", true)
            .put("action", "ui-open-search")
            .put("prefilled", prefill ?: JSONObject.NULL)
            .put("openInNewTab", openInNewTab)
    }

    suspend fun uiPressBack(@Suppress("UNUSED_PARAMETER") rawId: Any?, @Suppress("UNUSED_PARAMETER") args: JSONObject): JSONObject {
        val dispatched = AiBrowserBridge.dispatchEvent(BrowserUiEvent.HandleBackPress)
        if (!dispatched) throw ToolExecutionException("device_offline", "Browser UI is not attached")
        return JSONObject()
            .put("ok", true)
            .put("action", "ui-press-back")
    }

    suspend fun uiFocusAddress(@Suppress("UNUSED_PARAMETER") rawId: Any?, @Suppress("UNUSED_PARAMETER") args: JSONObject): JSONObject {
        val currentUrl = AiBrowserBridge.activeTab()?.url.orEmpty().ifBlank { null }
        val dispatched = AiBrowserBridge.dispatchEvent(
            BrowserUiEvent.OpenSearch(prefilledUrl = currentUrl, openInNewTab = false),
        )
        if (!dispatched) throw ToolExecutionException("device_offline", "Browser UI is not attached")
        return JSONObject()
            .put("ok", true)
            .put("action", "ui-focus-address")
            .put("prefilledUrl", currentUrl ?: JSONObject.NULL)
    }

    suspend fun uiOpenMenu(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val open = args.optBoolean("open", true)
        val dispatched = AiBrowserBridge.dispatchEvent(BrowserUiEvent.SetMenuExpanded(open))
        if (!dispatched) throw ToolExecutionException("device_offline", "Browser UI is not attached")
        return JSONObject()
            .put("ok", true)
            .put("action", "ui-open-menu")
            .put("expanded", open)
    }
}
