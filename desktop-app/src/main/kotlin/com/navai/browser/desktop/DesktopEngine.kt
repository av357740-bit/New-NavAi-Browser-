package com.navai.browser.desktop

import com.jestk.browser.engine.core.BrowserClearDataFlag
import com.jestk.browser.engine.core.BrowserEnginePool
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabController
import com.jestk.browser.engine.core.BrowserTabEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/** Desktop rendering engine options for Windows `.exe` (W-PR #4, ₹0 runtime choice). */
enum class DesktopEngineProfile(
    val displayName: String,
    val supportsXpiExtensions: Boolean,
    val approxSizeMb: Int,
    val coreEngineType: BrowserEngineType,
) {
    WEBVIEW2_LIGHTWEIGHT(
        displayName = "Microsoft Edge WebView2 (Lightweight)",
        supportsXpiExtensions = false,
        approxSizeMb = 25,
        coreEngineType = BrowserEngineType.WEBVIEW,
    ),
    GECKO_DESKTOP_EXTENSIONS(
        displayName = "Mozilla Gecko Desktop (.xpi Extensions)",
        supportsXpiExtensions = true,
        approxSizeMb = 140,
        coreEngineType = BrowserEngineType.GECKOVIEW,
    ),
}

/**
 * Pure-JVM implementation of [BrowserTabController] backing desktop tabs (WebView2 or Gecko
 * Desktop adapter hooks attach to [events] and navigation methods on Windows in W-PR #8).
 */
class DesktopTabController(
    override val tabId: String,
    override val isIncognito: Boolean,
    val workspaceId: String?,
    val profile: DesktopEngineProfile,
    private val onDestroyRequested: (String) -> Unit = {},
) : BrowserTabController {
    override val engineType: BrowserEngineType = profile.coreEngineType

    private val history = ArrayList<String>()
    private var historyIndex: Int = -1

    private val _currentUrl = MutableStateFlow<String?>(null)
    override val currentUrl: StateFlow<String?> = _currentUrl.asStateFlow()

    private val _canGoBack = MutableStateFlow(false)
    override val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    override val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private val _events = MutableSharedFlow<BrowserTabEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<BrowserTabEvent> = _events.asSharedFlow()

    var isDarkTheme: Boolean = false
        private set
    var isDesktopUa: Boolean = true
        private set
    var zoomPercent: Int = 100
        private set
    var textZoomPercent: Int = 100
        private set
    var isActiveTab: Boolean = false
        private set
    var keepVisibleForAudio: Boolean = false
        private set
    var activeFindQuery: String? = null
        private set

    override fun loadUrl(url: String) {
        val clean = url.trim()
        if (clean.isEmpty() || clean.startsWith("javascript:", ignoreCase = true)) return
        val normalized = if (clean.contains("://") || clean.startsWith("about:")) clean else "https://$clean"

        if (historyIndex < history.lastIndex) {
            history.subList(historyIndex + 1, history.size).clear()
        }
        history.add(normalized)
        historyIndex = history.lastIndex
        syncHistoryState()

        _events.tryEmit(BrowserTabEvent.PageStarted(normalized))
        _events.tryEmit(
            BrowserTabEvent.SecurityChanged(
                isSecure = normalized.startsWith("https://", ignoreCase = true),
            ),
        )
        _events.tryEmit(BrowserTabEvent.ProgressChanged(100))
        _events.tryEmit(BrowserTabEvent.PageFinished(normalized))
    }

    override fun reload() {
        val current = _currentUrl.value ?: return
        _events.tryEmit(BrowserTabEvent.PageStarted(current))
        _events.tryEmit(BrowserTabEvent.ProgressChanged(100))
        _events.tryEmit(BrowserTabEvent.PageFinished(current))
    }

    override fun stop() {
        _events.tryEmit(BrowserTabEvent.ProgressChanged(100))
    }

    override fun goBack(): Boolean {
        if (historyIndex <= 0) return false
        historyIndex--
        syncHistoryState()
        _currentUrl.value?.let { _events.tryEmit(BrowserTabEvent.PageFinished(it)) }
        return true
    }

    override fun goForward(): Boolean {
        if (historyIndex >= history.lastIndex) return false
        historyIndex++
        syncHistoryState()
        _currentUrl.value?.let { _events.tryEmit(BrowserTabEvent.PageFinished(it)) }
        return true
    }

    override fun applyTheme(isDark: Boolean) {
        isDarkTheme = isDark
    }

    override fun setDesktopMode(enabled: Boolean) {
        isDesktopUa = enabled
    }

    override fun setZoomPercent(percent: Int) {
        zoomPercent = percent.coerceIn(50, 300)
    }

    override fun setTextZoomPercent(percent: Int) {
        textZoomPercent = percent.coerceIn(50, 200)
    }

    override fun setActive(active: Boolean) {
        isActiveTab = active || keepVisibleForAudio
    }

    override fun saveState(): ByteArray? {
        if (history.isEmpty() || isIncognito) return null
        val payload = buildString {
            append(historyIndex)
            append('\n')
            history.forEach { entry ->
                append(entry)
                append('\n')
            }
        }
        return payload.toByteArray(Charsets.UTF_8)
    }

    override fun restoreState(state: ByteArray): Boolean {
        val lines = state.toString(Charsets.UTF_8).lines().filter { it.isNotEmpty() }
        if (lines.size < 2) return false
        val parsedIndex = lines.first().toIntOrNull() ?: return false
        val urls = lines.drop(1)
        if (parsedIndex !in urls.indices) return false
        history.clear()
        history.addAll(urls)
        historyIndex = parsedIndex
        syncHistoryState()
        return true
    }

    override fun destroy() {
        history.clear()
        historyIndex = -1
        syncHistoryState()
        onDestroyRequested(tabId)
    }

    override fun findAll(query: String) {
        activeFindQuery = query.takeIf { it.isNotBlank() }
    }

    override fun findNext() = Unit
    override fun findPrevious() = Unit

    override fun clearFind() {
        activeFindQuery = null
    }

    override fun exitFullscreen() {
        _events.tryEmit(BrowserTabEvent.FullscreenChanged(false))
    }

    override fun setKeepVisibleForAudio(enabled: Boolean) {
        keepVisibleForAudio = enabled
        if (enabled) isActiveTab = true
    }

    private fun syncHistoryState() {
        _currentUrl.value = history.getOrNull(historyIndex)
        _canGoBack.value = historyIndex > 0
        _canGoForward.value = historyIndex in 0 until history.lastIndex
    }
}

/**
 * Pure-JVM [BrowserEnginePool] managing isolated workspace & incognito desktop tabs with LRU
 * eviction and atomic browsing-data wipe.
 */
class DesktopEnginePool(
    val profile: DesktopEngineProfile = DesktopEngineProfile.WEBVIEW2_LIGHTWEIGHT,
    private val maxLiveTabs: Int = DEFAULT_MAX_LIVE_TABS,
) : BrowserEnginePool {
    override val engineType: BrowserEngineType = profile.coreEngineType

    private val controllers = ConcurrentHashMap<String, DesktopTabController>()
    private val savedStates = ConcurrentHashMap<String, ByteArray>()
    private val lruOrder = ArrayList<String>()
    private val _loadedTabIds = MutableStateFlow<Set<String>>(emptySet())
    override val loadedTabIds: StateFlow<Set<String>> = _loadedTabIds.asStateFlow()

    val clearedHistoryFlags = ArrayList<Set<BrowserClearDataFlag>>()

    @Synchronized
    override fun getOrCreate(
        tabId: String,
        workspaceId: String?,
        isIncognito: Boolean,
    ): BrowserTabController {
        val existing = controllers[tabId]
        if (existing != null && existing.isIncognito == isIncognito && existing.workspaceId == workspaceId) {
            touch(tabId)
            return existing
        }
        if (existing != null) {
            remove(tabId, keepState = false)
        }
        val controller = DesktopTabController(
            tabId = tabId,
            isIncognito = isIncognito,
            workspaceId = workspaceId,
            profile = profile,
            onDestroyRequested = { id -> remove(id, keepState = false) },
        )
        savedStates[tabId]?.let { controller.restoreState(it) }
        controllers[tabId] = controller
        touch(tabId)
        evictToLimit(maxLiveTabs, keepTabId = tabId)
        publishLoadedIds()
        return controller
    }

    override fun get(tabId: String): BrowserTabController? = controllers[tabId]

    @Synchronized
    override fun remove(tabId: String, keepState: Boolean) {
        val removed = controllers.remove(tabId)
        if (removed != null && keepState) {
            removed.saveState()?.let { savedStates[tabId] = it }
        }
        if (!keepState) savedStates.remove(tabId)
        lruOrder.remove(tabId)
        publishLoadedIds()
    }

    @Synchronized
    override fun trimMemory(level: Int) {
        val cap = if (level >= 40) (maxLiveTabs / 2).coerceAtLeast(1) else maxLiveTabs
        evictToLimit(cap, keepTabId = lruOrder.lastOrNull())
        publishLoadedIds()
    }

    @Synchronized
    override fun saveAllStates() {
        controllers.forEach { (id, ctrl) ->
            ctrl.saveState()?.let { savedStates[id] = it }
        }
    }

    @Synchronized
    override fun clearAll() {
        controllers.clear()
        savedStates.clear()
        lruOrder.clear()
        publishLoadedIds()
    }

    override suspend fun clearBrowsingData(flags: Set<BrowserClearDataFlag>) {
        if (flags.isEmpty()) return
        clearedHistoryFlags.add(flags.toSet())
        val shouldBurn = BrowserClearDataFlag.COOKIES in flags ||
            BrowserClearDataFlag.SITE_STORAGE in flags ||
            BrowserClearDataFlag.HISTORY in flags
        if (shouldBurn) {
            clearAll()
        }
    }

    private fun touch(tabId: String) {
        lruOrder.remove(tabId)
        lruOrder.add(tabId)
    }

    private fun evictToLimit(limit: Int, keepTabId: String?) {
        while (controllers.size > limit) {
            val victim = lruOrder.firstOrNull { it != keepTabId } ?: break
            remove(victim, keepState = true)
        }
    }

    private fun publishLoadedIds() {
        _loadedTabIds.value = controllers.keys.toSet()
    }

    companion object {
        const val DEFAULT_MAX_LIVE_TABS: Int = 20
    }
}
