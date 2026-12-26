package com.jestk.browser.engine.gecko

import android.content.Context
import com.jestk.browser.engine.core.BrowserClearDataFlag
import com.jestk.browser.engine.core.BrowserEnginePool
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * [BrowserEnginePool] managing live Mozilla [GeckoSession] instances across workspaces and
 * private sessions with LRU eviction (Q3) and strict singleton runtime access (Q23).
 */
class GeckoSessionPool(
    context: Context,
    maxLiveSessions: Int = GeckoSessionLruTracker.DEFAULT_MAX_LIVE_SESSIONS,
    private val runtimeProvider: () -> GeckoRuntime = {
        GeckoRuntimeHolder.getOrCreate(context.applicationContext)
    },
    private val sessionFactory: (GeckoSessionIsolationConfig) -> GeckoSession = { config ->
        GeckoSession(config.toSettings())
    },
    private val openSession: (GeckoSession) -> Unit = { session ->
        if (!session.isOpen) {
            session.open(runtimeProvider())
        }
    },
    private val closeSession: (GeckoSession) -> Unit = { session ->
        if (session.isOpen) {
            session.close()
        }
    },
    private val clearStorage: suspend (Long) -> Unit = { flags ->
        val runtime = GeckoRuntimeHolder.peek()
        if (runtime != null) {
            suspendCancellableCoroutine { cont ->
                runtime.storageController.clearData(flags).accept(
                    { if (cont.isActive) cont.resume(Unit) },
                    { if (cont.isActive) cont.resume(Unit) },
                )
            }
        }
    },
    private val themeApplier: (Boolean) -> Unit = { isDark ->
        GeckoRuntimeHolder.peek()?.settings?.setPreferredColorScheme(
            if (isDark) GeckoRuntimeSettings.COLOR_SCHEME_DARK
            else GeckoRuntimeSettings.COLOR_SCHEME_LIGHT,
        )
    },
) : BrowserEnginePool {
    override val engineType: BrowserEngineType = BrowserEngineType.GECKOVIEW

    private val controllers = ConcurrentHashMap<String, GeckoTabController>()
    private val lru = GeckoSessionLruTracker(defaultMaxLiveSessions = maxLiveSessions)
    private val _loadedTabIds = MutableStateFlow<Set<String>>(emptySet())
    override val loadedTabIds: StateFlow<Set<String>> = _loadedTabIds.asStateFlow()

    @Volatile
    private var activeTabId: String? = null

    override fun getOrCreate(
        tabId: String,
        workspaceId: String?,
        isIncognito: Boolean,
    ): BrowserTabController {
        val isolation = GeckoSessionIsolationConfig.forTab(
            workspaceId = workspaceId,
            isIncognito = isIncognito,
        )
        val existing = controllers[tabId]
        if (existing != null &&
            existing.isIncognito == isIncognito &&
            existing.contextId == isolation.contextId
        ) {
            activeTabId = tabId
            lru.touch(tabId)
            return existing
        }
        if (existing != null) {
            remove(tabId, keepState = false)
        }

        val session = sessionFactory(isolation)
        openSession(session)

        val controller = GeckoTabController(
            tabId = tabId,
            session = session,
            isIncognito = isIncognito,
            contextId = isolation.contextId,
            onThemeChanged = themeApplier,
            onDestroyRequested = { id -> remove(id, keepState = false) },
            onZoomChanged = { id, percent -> onZoomChanged?.invoke(id, percent) },
        )

        lru.getSavedState(tabId)?.let { saved ->
            controller.restoreState(saved)
        }

        controllers[tabId] = controller
        activeTabId = tabId
        lru.touch(tabId)
        evictToLimit(keepTabId = tabId, maxSessions = lru.defaultMaxLiveSessions)
        updateLoadedTabIds()
        return controller
    }

    /** Optional hook applying per-site CSS zoom via the bundled `navai-bridge` extension. */
    @Volatile
    var onZoomChanged: ((tabId: String, percent: Int) -> Unit)? = null

    override fun get(tabId: String): BrowserTabController? = controllers[tabId]

    /** Returns the typed [GeckoTabController] for host attachment, if currently live. */
    fun getGeckoController(tabId: String): GeckoTabController? = controllers[tabId]

    /**
     * Rebinds the current host owner (e.g. Activity) onto every live session controller so
     * configuration changes never leak old Activities or drop dialogs (Q7).
     */
    fun rebindAllHosts(host: Any?) {
        controllers.values.forEach { it.rebindHost(host) }
    }

    /** Returns serialized state saved when a tab was evicted or [saveAllStates] ran. */
    fun getSavedState(tabId: String): ByteArray? = lru.getSavedState(tabId)

    override fun remove(tabId: String, keepState: Boolean) {
        val removed = controllers.remove(tabId)
        if (removed != null) {
            if (keepState) {
                removed.saveState()?.let { lru.putSavedState(tabId, it) }
            }
            closeSession(removed.session)
        }
        lru.remove(tabId, clearSavedState = !keepState)
        if (activeTabId == tabId) {
            activeTabId = null
        }
        updateLoadedTabIds()
    }

    override fun trimMemory(level: Int) {
        val cap = GeckoSessionLruTracker.maxSessionsForTrimLevel(level, lru.defaultMaxLiveSessions)
        evictToLimit(keepTabId = activeTabId, maxSessions = cap)
        updateLoadedTabIds()
    }

    override fun saveAllStates() {
        controllers.forEach { (tabId, controller) ->
            controller.saveState()?.let { lru.putSavedState(tabId, it) }
        }
    }

    override fun clearAll() {
        controllers.values.forEach { closeSession(it.session) }
        controllers.clear()
        lru.clear()
        activeTabId = null
        updateLoadedTabIds()
    }

    override suspend fun clearBrowsingData(flags: Set<BrowserClearDataFlag>) {
        if (flags.isEmpty()) return
        val mask = GeckoClearFlagsMapper.toStorageClearFlags(flags)
        val burnSessions = BrowserClearDataFlag.COOKIES in flags ||
            BrowserClearDataFlag.SITE_STORAGE in flags ||
            BrowserClearDataFlag.HISTORY in flags
        // Atomic burn (Q15): close live sessions before wiping GeckoView storage.
        if (burnSessions) {
            clearAll()
        }
        if (mask != 0L) {
            clearStorage(mask)
        }
    }

    private fun evictToLimit(keepTabId: String?, maxSessions: Int) {
        val victims = lru.evictionCandidates(keepTabId = keepTabId, maxLiveSessions = maxSessions)
        for (victimId in victims) {
            val playingAudio = controllers[victimId]?.mediaBridge?.state?.value?.shouldKeepAliveInBackground == true
            if (playingAudio) continue
            remove(victimId, keepState = true)
        }
    }

    private fun updateLoadedTabIds() {
        _loadedTabIds.value = controllers.keys.toSet()
    }
}
