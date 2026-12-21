package com.jestk.browser.engine

import android.annotation.SuppressLint
import android.util.Log
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.jestk.browser.R
import com.jestk.browser.domain.model.SiteZoom
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.domain.repository.SiteZoomRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "SiteZoomEngine"

/**
 * In-memory snapshot of persisted per-host CSS zoom values, incognito ephemeral overrides,
 * global default zoom, and pending zoom updates for loading background tabs.
 */
class SiteZoomStore {
    private val persisted = AtomicReference<Map<String, Int>>(emptyMap())
    private val incognito = AtomicReference<Map<String, Int>>(emptyMap())
    private val defaultZoom = AtomicInteger(SiteZoomPolicy.DEFAULT_PERCENT)
    private val pendingByTab = ConcurrentHashMap<String, Int>()
    private val fallbackHiddenTabs = ConcurrentHashMap.newKeySet<String>()

    private val _persistedFlow = MutableStateFlow<Map<String, Int>>(emptyMap())
    val persistedFlow: StateFlow<Map<String, Int>> = _persistedFlow.asStateFlow()

    private val _incognitoFlow = MutableStateFlow<Map<String, Int>>(emptyMap())
    val incognitoFlow: StateFlow<Map<String, Int>> = _incognitoFlow.asStateFlow()

    fun updatePersisted(entries: List<SiteZoom>) {
        val next = entries.associate { it.host to SiteZoomPolicy.clamp(it.zoomPercent) }
        persisted.set(next)
        _persistedFlow.value = next
    }

    fun setGlobalDefault(percent: Int) {
        defaultZoom.set(SiteZoomPolicy.clamp(percent))
    }

    fun getGlobalDefault(): Int = defaultZoom.get()

    fun getPersistedMap(): Map<String, Int> = persisted.get()

    fun getIncognitoMap(): Map<String, Int> = incognito.get()

    fun setIncognitoZoom(urlOrHost: String?, percent: Int) {
        val host = SiteZoomPolicy.normalizeHost(urlOrHost) ?: return
        val clamped = SiteZoomPolicy.clamp(percent)
        val next = incognito.get().toMutableMap().apply { put(host, clamped) }
        incognito.set(next)
        _incognitoFlow.value = next
    }

    fun clearIncognitoZoom(urlOrHost: String? = null) {
        if (urlOrHost == null) {
            incognito.set(emptyMap())
            _incognitoFlow.value = emptyMap()
            return
        }
        val host = SiteZoomPolicy.normalizeHost(urlOrHost) ?: return
        val next = incognito.get().toMutableMap().apply { remove(host) }
        incognito.set(next)
        _incognitoFlow.value = next
    }

    fun resolveForUrl(
        urlOrHost: String?,
        isIncognito: Boolean,
        globalDefaultOverride: Int? = null,
    ): Int =
        SiteZoomPolicy.resolvePercent(
            urlOrHost = urlOrHost,
            persistedMap = persisted.get(),
            incognitoMap = incognito.get(),
            globalDefault = globalDefaultOverride ?: defaultZoom.get(),
            isIncognito = isIncognito,
        )

    fun mapForDocumentStart(isIncognito: Boolean): Map<String, Int> {
        val base = persisted.get()
        if (!isIncognito) return base
        val over = incognito.get()
        if (over.isEmpty()) return base
        return LinkedHashMap<String, Int>(base.size + over.size).apply {
            putAll(base)
            putAll(over)
        }
    }

    fun setPendingZoom(tabId: String, zoomPercent: Int) {
        pendingByTab[tabId] = SiteZoomPolicy.clamp(zoomPercent)
    }

    fun takePendingZoom(tabId: String): Int? = pendingByTab.remove(tabId)

    fun markFallbackHidden(tabId: String) {
        fallbackHiddenTabs.add(tabId)
    }

    fun clearFallbackHidden(tabId: String): Boolean = fallbackHiddenTabs.remove(tabId)

    companion object {
        val shared = SiteZoomStore()
    }
}

object SiteZoomSync {
    @Volatile
    private var activeRepository: SiteZoomRepository? = null

    fun start(
        scope: CoroutineScope,
        repository: SiteZoomRepository,
        store: SiteZoomStore = SiteZoomStore.shared,
    ): Job {
        activeRepository = repository
        return scope.launch {
            repository.observeAll().collect { store.updatePersisted(it) }
        }
    }

    suspend fun setHostZoom(hostOrUrl: String?, zoomPercent: Int) {
        val host = SiteZoomPolicy.normalizeHost(hostOrUrl) ?: return
        val repo = activeRepository ?: return
        repo.setZoom(host, SiteZoomPolicy.clamp(zoomPercent))
    }

    suspend fun removeHostZoom(hostOrUrl: String?) {
        val host = SiteZoomPolicy.normalizeHost(hostOrUrl) ?: return
        val repo = activeRepository ?: return
        repo.removeZoom(host)
    }
}

/** Whether Android System WebView supports document-start JS injection for flicker-free CSS zoom. */
fun isDocumentStartZoomSupported(): Boolean =
    WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

/**
 * Builds an ES5-safe document-start script that applies CSS `zoom` on `document.documentElement`
 * before first paint. Skips iframes (`window.top !== window`) so zoom never doubles inside frames.
 */
internal fun buildDocumentStartZoomScript(
    hostZoomMap: Map<String, Int>,
    defaultZoomPercent: Int,
): String {
    val json = JSONObject()
    hostZoomMap.forEach { (host, pct) ->
        json.put(host.lowercase(), SiteZoomPolicy.toCssZoomFactor(pct))
    }
    val defFactor = SiteZoomPolicy.toCssZoomFactor(defaultZoomPercent)
    return """
        (function() {
          if (window.top !== window) return;
          var map = $json;
          var defZoom = "$defFactor";
          var host = (location && location.hostname ? String(location.hostname) : "").toLowerCase().replace(/\.$/, "");
          var z = (host && Object.prototype.hasOwnProperty.call(map, host)) ? map[host] : defZoom;
          if (!z) return;
          function applyZoom() {
            var root = document.documentElement;
            if (!root || !root.style) return false;
            if (z === "1") {
              root.style.removeProperty("zoom");
            } else {
              root.style.setProperty("zoom", z, "important");
            }
            return true;
          }
          if (!applyZoom()) {
            document.addEventListener("DOMContentLoaded", applyZoom, { once: true });
          }
        })();
    """.trimIndent()
}

private class InstalledZoomScript(val scriptKey: String, val handler: ScriptHandler?)

/**
 * Registers (or replaces) the document-start CSS zoom script on [webView]. Main thread only.
 */
@SuppressLint("RequiresFeature")
internal fun syncSiteZoomScript(
    webView: WebView,
    isIncognito: Boolean,
    store: SiteZoomStore = SiteZoomStore.shared,
) {
    val map = store.mapForDocumentStart(isIncognito)
    val defaultPct = store.getGlobalDefault()
    val scriptKey = "$isIncognito|$defaultPct|${map.hashCode()}|${map.size}"
    val installed = webView.getTag(R.id.site_zoom_script) as? InstalledZoomScript
    if (installed?.scriptKey == scriptKey) return
    installed?.handler?.let { handler ->
        runCatching { handler.remove() }.onFailure { Log.w(TAG, "Failed to remove zoom script", it) }
    }
    if (!isDocumentStartZoomSupported()) {
        webView.setTag(R.id.site_zoom_script, InstalledZoomScript(scriptKey, null))
        return
    }
    val source = buildDocumentStartZoomScript(map, defaultPct)
    val handler = runCatching {
        WebViewCompat.addDocumentStartJavaScript(webView, source, setOf("*"))
    }.onFailure {
        Log.w(TAG, "Failed to register document-start zoom script", it)
    }.getOrNull()
    webView.setTag(R.id.site_zoom_script, InstalledZoomScript(scriptKey, handler))
}

/**
 * Updates CSS `zoom` immediately on the live document without reloading. Main thread only.
 */
internal fun applyLiveCssZoom(webView: WebView, zoomPercent: Int) {
    val factor = SiteZoomPolicy.toCssZoomFactor(zoomPercent)
    val js = if (factor == "1") {
        "(function(){if(window.top!==window)return;var r=document.documentElement;if(r&&r.style)r.style.removeProperty('zoom');})();"
    } else {
        "(function(){if(window.top!==window)return;var r=document.documentElement;if(r&&r.style)r.style.setProperty('zoom','$factor','important');})();"
    }
    runCatching { webView.evaluateJavascript(js, null) }
        .onFailure { Log.w(TAG, "Failed to apply live CSS zoom", it) }
}

/**
 * Fallback for older System WebView without DOCUMENT_START_SCRIPT:
 * injects CSS zoom in onPageStarted and hides the view alpha until onPageCommitVisible.
 */
internal fun applyZoomFallbackOnPageStarted(
    tabId: String,
    webView: WebView,
    url: String?,
    isIncognito: Boolean,
    store: SiteZoomStore = SiteZoomStore.shared,
) {
    if (isDocumentStartZoomSupported()) return
    val zoomPct = store.resolveForUrl(url, isIncognito)
    if (zoomPct != SiteZoomPolicy.DEFAULT_PERCENT) {
        webView.alpha = 0f
        store.markFallbackHidden(tabId)
    }
    applyLiveCssZoom(webView, zoomPct)
}

/** Applies pending background zoom and reveals view after fallback hiding on commit visible. */
internal fun onZoomPageCommitVisible(
    tabId: String,
    webView: WebView,
    url: String?,
    isIncognito: Boolean,
    store: SiteZoomStore = SiteZoomStore.shared,
) {
    val pending = store.takePendingZoom(tabId)
    val effective = pending ?: store.resolveForUrl(url, isIncognito)
    if (!isDocumentStartZoomSupported() || pending != null) {
        applyLiveCssZoom(webView, effective)
    }
    refreshEffectiveTextZoom(webView, effective)
    if (store.clearFallbackHidden(tabId)) {
        webView.alpha = 1f
    }
}

/**
 * Re-registers document-start CSS zoom maps and updates all live WebViews immediately
 * (including active Reader WebViews registered in [WebViewPool.readerWebViews]).
 */
fun WebViewPool.broadcastSiteZoom(
    activeTabId: String?,
    store: SiteZoomStore = SiteZoomStore.shared,
) = onMainThread {
    pool.forEach { (tabId, webView) ->
        val isIncognito = IncognitoProfile.isIncognito(tabProfiles[tabId])
        syncSiteZoomScript(webView, isIncognito, store)
        val url = (webView as? NestedWebView)?.loadedUrl ?: webView.url
        val zoomPct = store.resolveForUrl(url, isIncognito)
        refreshEffectiveTextZoom(webView, zoomPct)
        if (tabId == activeTabId || webView.progress >= 100) {
            if (hasPage(webView)) {
                applyLiveCssZoom(webView, zoomPct)
            }
        } else {
            store.setPendingZoom(tabId, zoomPct)
        }
    }
    readerWebViews.forEach { (tabId, readerView) ->
        val isIncognito = IncognitoProfile.isIncognito(tabProfiles[tabId])
        val readerUrl = readerView.url?.takeIf { it.isNotBlank() && it != "about:blank" }
            ?: pool[tabId]?.let { (it as? NestedWebView)?.loadedUrl ?: it.url }
        val zoomPct = store.resolveForUrl(readerUrl, isIncognito)
        refreshEffectiveTextZoom(readerView, zoomPct)
    }
}
