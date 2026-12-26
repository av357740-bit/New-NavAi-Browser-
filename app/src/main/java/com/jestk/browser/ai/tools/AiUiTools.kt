package com.jestk.browser.ai.tools

import com.jestk.browser.ai.AiBrowserBridge
import com.jestk.browser.ai.SensitiveDomainGuard
import com.jestk.browser.ai.ToolExecutionException
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Tools 33..38: Safe browser UI automation controls (V6 F9 + page-zoom). */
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

    suspend fun pageZoom(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val active = if (tabId != null) {
            AiBrowserBridge.allTabs().find { it.id == tabId }
                ?: throw ToolExecutionException("tab_missing", "Tab not found: $tabId")
        } else {
            AiBrowserBridge.activeTab() ?: throw ToolExecutionException("tab_missing", "No active tab")
        }
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(active.id)
        val gecko = if (wv == null) com.jestk.browser.ai.AiBrowserBridge.geckoControllerFor(active.id) else null
        if (wv == null && gecko == null) {
            throw ToolExecutionException("tab_missing", "No live WebView or GeckoView session for tab: ${active.id}")
        }
        val (url, title) = if (wv != null) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                wv.url.orEmpty() to wv.title.orEmpty()
            }
        } else {
            gecko?.currentUrl?.value.orEmpty().ifBlank { active.url } to active.title
        }
        val host = com.jestk.browser.domain.model.SiteZoomPolicy.normalizeHost(url)
        val store = com.jestk.browser.engine.SiteZoomStore.shared
        val globalDefault = com.jestk.browser.domain.model.SiteZoomPolicy.clamp(store.getGlobalDefault())
        val current = store.resolveForUrl(url, active.isIncognito)
        val steps = com.jestk.browser.domain.model.SiteZoomPolicy.STEPS
        val action = args.optString("action").lowercase().trim()
        val parsedPercent = if (args.has("percent") && !args.isNull("percent")) {
            args.optString("percent").replace("%", "").trim().toDoubleOrNull()?.toInt()
                ?: args.optInt("percent", current)
        } else {
            null
        }
        val target = when {
            parsedPercent != null -> com.jestk.browser.domain.model.SiteZoomPolicy.snapToStep(parsedPercent)
            action == "in" || action == "zoom_in" || action == "increase" -> {
                val idx = (steps.indexOf(com.jestk.browser.domain.model.SiteZoomPolicy.snapToStep(current)).coerceAtLeast(0) + 1).coerceAtMost(steps.lastIndex)
                steps[idx]
            }
            action == "out" || action == "zoom_out" || action == "decrease" -> {
                val idx = (steps.indexOf(com.jestk.browser.domain.model.SiteZoomPolicy.snapToStep(current)).coerceAtLeast(0) - 1).coerceAtLeast(0)
                steps[idx]
            }
            action == "reset" -> com.jestk.browser.domain.model.SiteZoomPolicy.DEFAULT_PERCENT
            else -> throw ToolExecutionException("invalid_arguments", "Provide action (in/out/reset) or percent (50..200)")
        }
        if (active.isIncognito) {
            store.setIncognitoZoom(host ?: url, target)
        } else if (host != null) {
            val removeRule = target == com.jestk.browser.domain.model.SiteZoomPolicy.DEFAULT_PERCENT &&
                globalDefault == com.jestk.browser.domain.model.SiteZoomPolicy.DEFAULT_PERCENT
            if (removeRule) store.removePersistedZoomImmediate(host)
            else store.setPersistedZoomImmediate(host, target)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (removeRule) com.jestk.browser.engine.SiteZoomSync.removeHostZoom(host)
                else com.jestk.browser.engine.SiteZoomSync.setHostZoom(host, target)
            }
        } else {
            store.setGlobalDefault(target)
        }
        if (wv != null) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                val isDesktop = com.jestk.browser.engine.isWebViewDesktopMode(wv)
                com.jestk.browser.engine.syncSiteZoomScript(wv, active.isIncognito, store, forceDesktopUa = isDesktop)
                if (com.jestk.browser.engine.PageEnhancementPolicy.shouldSkipPageEnhancements(url, title)) {
                    com.jestk.browser.engine.refreshEffectiveTextZoom(wv, com.jestk.browser.domain.model.SiteZoomPolicy.DEFAULT_PERCENT, url)
                } else {
                    com.jestk.browser.engine.refreshEffectiveTextZoom(wv, target, url)
                    if (!com.jestk.browser.engine.PageEnhancementPolicy.shouldSkipViewportOverride(url, title)) {
                        val forceDesktopVp = com.jestk.browser.domain.model.SiteZoomPolicy.shouldForceDesktopViewport(target, isDesktop)
                        com.jestk.browser.engine.applyLiveViewportMode(wv, forceDesktopVp, url)
                    }
                }
            }
        } else if (gecko != null) {
            gecko.setZoomPercent(target)
        }
        val banner = when {
            target == com.jestk.browser.domain.model.SiteZoomPolicy.DEFAULT_PERCENT && action == "reset" -> "Zoom reset"
            target > current -> "Zooming in"
            target < current -> "Zooming out"
            else -> "Zoom $target%"
        }
        com.jestk.browser.ai.AiActionBannerController.show(banner)
        return JSONObject()
            .put("ok", true)
            .put("action", "page-zoom")
            .put("engine", if (wv != null) "webview" else "geckoview")
            .put("percent", target)
            .put("previous", current)
    }
}
