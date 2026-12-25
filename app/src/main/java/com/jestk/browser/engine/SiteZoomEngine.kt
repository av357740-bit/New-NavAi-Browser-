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

    /** Optimistically updates the in-memory persisted snapshot so live broadcasts apply immediately. */
    fun setPersistedZoomImmediate(urlOrHost: String?, percent: Int) {
        val host = SiteZoomPolicy.normalizeHost(urlOrHost) ?: return
        val clamped = SiteZoomPolicy.clamp(percent)
        val next = persisted.get().toMutableMap().apply { put(host, clamped) }
        persisted.set(next)
        _persistedFlow.value = next
    }

    /** Optimistically removes a host entry from the in-memory persisted snapshot. */
    fun removePersistedZoomImmediate(urlOrHost: String?) {
        val host = SiteZoomPolicy.normalizeHost(urlOrHost) ?: return
        val current = persisted.get()
        if (!current.containsKey(host)) return
        val next = current.toMutableMap().apply { remove(host) }
        persisted.set(next)
        _persistedFlow.value = next
    }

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

/** Whether Android System WebView supports document-start JS injection for flicker-free viewport control. */
fun isDocumentStartZoomSupported(): Boolean =
    WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

private class InstalledZoomScript(val scriptKey: String, val handler: ScriptHandler?)

/** True only when a document-start 1024px viewport script is needed (desktop UA or zoom < 67%). */
internal fun needsDocumentStartViewportScript(
    hostZoomMap: Map<String, Int>,
    defaultZoomPercent: Int,
    forceDesktopUa: Boolean,
): Boolean = forceDesktopUa ||
    defaultZoomPercent < SiteZoomPolicy.AUTO_DESKTOP_VIEWPORT_BELOW_PERCENT ||
    hostZoomMap.values.any { it < SiteZoomPolicy.AUTO_DESKTOP_VIEWPORT_BELOW_PERCENT }

/**
 * Registers (or removes) the document-start 1024px desktop viewport script on [webView].
 * Uses NO CSS `html { zoom }` (text reflow runs natively via `settings.textZoom`).
 * Removes the script completely when no `< 67%` zoom rule and no desktop UA override is active,
 * keeping normal browsing and search engines at zero script overhead. Main thread only.
 */
@SuppressLint("RequiresFeature")
internal fun syncSiteZoomScript(
    webView: WebView,
    isIncognito: Boolean,
    store: SiteZoomStore = SiteZoomStore.shared,
    forceDesktopUa: Boolean = isWebViewDesktopMode(webView),
) {
    val map = store.mapForDocumentStart(isIncognito)
    val defaultPct = store.getGlobalDefault()
    val needsScript = needsDocumentStartViewportScript(map, defaultPct, forceDesktopUa)
    val scriptKey = "$isIncognito|$forceDesktopUa|$needsScript|$defaultPct|${map.hashCode()}|${map.size}"
    val installed = webView.getTag(R.id.site_zoom_script) as? InstalledZoomScript
    if (installed?.scriptKey == scriptKey) return
    installed?.handler?.let { handler ->
        runCatching { handler.remove() }.onFailure { Log.w(TAG, "Failed to remove viewport script", it) }
    }
    if (!needsScript || !isDocumentStartZoomSupported()) {
        webView.setTag(R.id.site_zoom_script, InstalledZoomScript(scriptKey, null))
        return
    }
    val source = PageEnhancementPolicy.buildDocumentStartViewportScript(
        hostZoomMap = map,
        defaultZoomPercent = defaultPct,
        forceDesktopUa = forceDesktopUa,
    )
    val handler = runCatching {
        WebViewCompat.addDocumentStartJavaScript(webView, source, setOf("*"))
    }.onFailure {
        Log.w(TAG, "Failed to register document-start viewport script", it)
    }.getOrNull()
    webView.setTag(R.id.site_zoom_script, InstalledZoomScript(scriptKey, handler))
}

/**
 * Switches the live page between the forced 1024px desktop viewport and its original mobile
 * `<meta name="viewport">` without reloading. Automatically skips search/challenge pages.
 */
internal fun applyLiveViewportMode(webView: WebView, forceDesktop: Boolean, pageUrl: String? = null) {
    val effectiveUrl = pageUrl ?: (webView as? NestedWebView)?.loadedUrl ?: webView.url
    if (PageEnhancementPolicy.shouldSkipViewportOverride(effectiveUrl, webView.title)) return
    val js = PageEnhancementPolicy.buildViewportControlScript(forceDesktop = forceDesktop)
    runCatching { webView.evaluateJavascript(js, null) }
        .onFailure { Log.w(TAG, "Failed to apply live viewport mode", it) }
}

/** Updates reflow textZoom (and removes any alpha fallback) on navigation start; skips search/challenge pages. */
internal fun applyZoomFallbackOnPageStarted(
    tabId: String,
    webView: WebView,
    url: String?,
    isIncognito: Boolean,
    store: SiteZoomStore = SiteZoomStore.shared,
) {
    if (PageEnhancementPolicy.shouldSkipPageEnhancements(url)) {
        refreshEffectiveTextZoom(webView, SiteZoomPolicy.DEFAULT_PERCENT, url)
        return
    }
    val zoomPct = store.resolveForUrl(url, isIncognito)
    refreshEffectiveTextZoom(webView, zoomPct, url)
    if (store.clearFallbackHidden(tabId)) {
        webView.alpha = 1f
    }
}

/** Applies pending background zoom, reflow textZoom, and 1024px viewport on commit visible. */
internal fun onZoomPageCommitVisible(
    tabId: String,
    webView: WebView,
    url: String?,
    isIncognito: Boolean,
    store: SiteZoomStore = SiteZoomStore.shared,
) {
    val pending = store.takePendingZoom(tabId)
    if (PageEnhancementPolicy.shouldSkipPageEnhancements(url)) {
        refreshEffectiveTextZoom(webView, SiteZoomPolicy.DEFAULT_PERCENT, url)
        if (store.clearFallbackHidden(tabId)) webView.alpha = 1f
        return
    }
    val effective = pending ?: store.resolveForUrl(url, isIncognito)
    refreshEffectiveTextZoom(webView, effective, url)
    val forceDesktop = !PageEnhancementPolicy.shouldSkipViewportOverride(url) &&
        SiteZoomPolicy.shouldForceDesktopViewport(effective, isWebViewDesktopMode(webView))
    if (forceDesktop || pending != null) {
        applyLiveViewportMode(webView, forceDesktop, url)
    }
    if (store.clearFallbackHidden(tabId)) {
        webView.alpha = 1f
    }
}

/**
 * Re-registers document-start viewport scripts and updates reflow `textZoom` + 1024px viewport mode
 * on all live WebViews immediately (including active Reader WebViews in [WebViewPool.readerWebViews]).
 */
fun WebViewPool.broadcastSiteZoom(
    activeTabId: String?,
    store: SiteZoomStore = SiteZoomStore.shared,
) = onMainThread {
    pool.forEach { (tabId, webView) ->
        val isIncognito = IncognitoProfile.isIncognito(tabProfiles[tabId])
        val isDesktop = isWebViewDesktopMode(webView)
        syncSiteZoomScript(webView, isIncognito, store, forceDesktopUa = isDesktop)
        val url = (webView as? NestedWebView)?.loadedUrl ?: webView.url
        if (url.isNullOrBlank()) return@forEach
        if (PageEnhancementPolicy.shouldSkipPageEnhancements(url, webView.title)) {
            refreshEffectiveTextZoom(webView, SiteZoomPolicy.DEFAULT_PERCENT, url)
            return@forEach
        }
        val zoomPct = store.resolveForUrl(url, isIncognito)
        refreshEffectiveTextZoom(webView, zoomPct, url)
        if (!PageEnhancementPolicy.shouldSkipViewportOverride(url, webView.title)) {
            val forceDesktopViewport = SiteZoomPolicy.shouldForceDesktopViewport(zoomPct, isDesktop)
            if (tabId == activeTabId || webView.progress >= 100) {
                if (hasPage(webView)) {
                    applyLiveViewportMode(webView, forceDesktopViewport, url)
                }
            } else {
                store.setPendingZoom(tabId, zoomPct)
            }
        }
    }
    readerWebViews.forEach { (tabId, readerView) ->
        val isIncognito = IncognitoProfile.isIncognito(tabProfiles[tabId])
        val readerUrl = readerView.url?.takeIf { it.isNotBlank() && it != "about:blank" }
            ?: pool[tabId]?.let { (it as? NestedWebView)?.loadedUrl ?: it.url }
        val zoomPct = store.resolveForUrl(readerUrl, isIncognito)
        refreshEffectiveTextZoom(readerView, zoomPct, readerUrl)
    }
}
