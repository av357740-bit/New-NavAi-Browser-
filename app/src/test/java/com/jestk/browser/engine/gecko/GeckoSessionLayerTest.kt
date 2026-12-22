package com.jestk.browser.engine.gecko

import android.content.ComponentCallbacks2
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserClearDataFlag
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GeckoSessionLayerTest {

    private lateinit var appContext: Context

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun isolationConfig_incognitoAlwaysUsesPrivateModeAndNullContextId() {
        val cfg = GeckoSessionIsolationConfig.forTab(
            workspaceId = "work",
            isIncognito = true,
        )

        assertThat(cfg.usePrivateMode).isTrue()
        assertThat(cfg.contextId).isNull()
        assertThat(cfg.useTrackingProtection).isTrue()
        assertThat(cfg.suspendMediaWhenInactive).isTrue()

        val settings = cfg.toSettings()
        assertThat(settings.usePrivateMode).isTrue()
        assertThat(settings.contextId).isNull()
    }

    @Test
    fun isolationConfig_workspaceGetsNormalizedDeterministicContextId() {
        val work = GeckoSessionIsolationConfig.forTab(workspaceId = " Work Space/1 ", isIncognito = false)
        val blank = GeckoSessionIsolationConfig.forTab(workspaceId = "   ", isIncognito = false)
        val alreadyPrefixed = GeckoSessionIsolationConfig.forTab(workspaceId = "navai-ws-home", isIncognito = false)

        assertThat(work.usePrivateMode).isFalse()
        assertThat(work.contextId).isEqualTo("navai-ws-Work_Space_1")
        assertThat(blank.contextId).isNull()
        assertThat(alreadyPrefixed.contextId).isEqualTo("navai-ws-home")
    }

    @Test
    fun clearFlagsMapper_mapsEveryBucketToGeckoBitmask() {
        assertThat(GeckoClearFlagsMapper.toStorageClearFlags(emptySet())).isEqualTo(0L)

        val cookiesMask = GeckoClearFlagsMapper.toStorageClearFlags(setOf(BrowserClearDataFlag.COOKIES))
        assertThat(cookiesMask and StorageController.ClearFlags.COOKIES).isNotEqualTo(0L)
        assertThat(cookiesMask and StorageController.ClearFlags.AUTH_SESSIONS).isNotEqualTo(0L)

        val allMask = GeckoClearFlagsMapper.toStorageClearFlags(
            setOf(
                BrowserClearDataFlag.COOKIES,
                BrowserClearDataFlag.CACHE,
                BrowserClearDataFlag.SITE_STORAGE,
                BrowserClearDataFlag.PERMISSIONS,
                BrowserClearDataFlag.HISTORY,
            ),
        )
        assertThat(allMask and StorageController.ClearFlags.ALL_CACHES).isNotEqualTo(0L)
        assertThat(allMask and StorageController.ClearFlags.DOM_STORAGES).isNotEqualTo(0L)
        assertThat(allMask and StorageController.ClearFlags.PERMISSIONS).isNotEqualTo(0L)
    }

    @Suppress("DEPRECATION")
    @Test
    fun lruTracker_ordersEvictionsAndMapsTrimLevels() {
        val tracker = GeckoSessionLruTracker(defaultMaxLiveSessions = 3)
        tracker.touch("t1")
        tracker.touch("t2")
        tracker.touch("t3")
        tracker.touch("t1") // t1 is now newest, t2 oldest
        tracker.touch("t4")

        assertThat(tracker.evictionCandidates(keepTabId = "t4", maxLiveSessions = 3))
            .containsExactly("t2")
        assertThat(tracker.evictionCandidates(keepTabId = "t2", maxLiveSessions = 3))
            .containsExactly("t3")

        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
            .isEqualTo(GeckoSessionLruTracker.TRIM_CRITICAL_KEEP)
        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
            .isEqualTo(GeckoSessionLruTracker.TRIM_LOW_KEEP)
        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
            .isEqualTo(GeckoSessionLruTracker.TRIM_BACKGROUND_KEEP)
        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(0))
            .isEqualTo(GeckoSessionLruTracker.DEFAULT_MAX_LIVE_SESSIONS)
    }

    @Test
    fun sessionPool_reusesControllersIsolatesWorkspacesAndEvictsOldest() {
        val createdConfigs = mutableListOf<GeckoSessionIsolationConfig>()
        val closedSessions = mutableListOf<GeckoSession>()
        val openedSessions = mutableListOf<GeckoSession>()

        val pool = GeckoSessionPool(
            context = appContext,
            maxLiveSessions = 2,
            sessionFactory = { config ->
                createdConfigs.add(config)
                GeckoSession(config.toSettings())
            },
            openSession = { session -> openedSessions.add(session) },
            closeSession = { session -> closedSessions.add(session) },
        )

        assertThat(pool.engineType).isEqualTo(BrowserEngineType.GECKOVIEW)

        val t1 = pool.getOrCreate("t1", workspaceId = "work", isIncognito = false)
        val t1Again = pool.getOrCreate("t1", workspaceId = "work", isIncognito = false)
        assertThat(t1Again).isSameInstanceAs(t1)
        assertThat(createdConfigs).hasSize(1)
        assertThat(createdConfigs.first().contextId).isEqualTo("navai-ws-work")

        val t2 = pool.getOrCreate("t2", workspaceId = "work", isIncognito = true)
        assertThat(t2.isIncognito).isTrue()
        assertThat(createdConfigs.last().contextId).isNull()
        assertThat(pool.loadedTabIds.value).containsExactly("t1", "t2")

        // Adding t3 evicts oldest (t1) while keeping t2 and t3 live.
        pool.getOrCreate("t3", workspaceId = null, isIncognito = false)
        assertThat(pool.get("t1")).isNull()
        assertThat(pool.loadedTabIds.value).containsExactly("t2", "t3")
        assertThat(closedSessions).hasSize(1)
        assertThat(openedSessions).hasSize(3)

        // Switching workspace for an existing tab recreates the session with the new contextId.
        pool.getOrCreate("t3", workspaceId = "personal", isIncognito = false)
        assertThat(createdConfigs.last().contextId).isEqualTo("navai-ws-personal")
        assertThat(closedSessions).hasSize(2)
    }

    @Suppress("DEPRECATION")
    @Test
    fun sessionPool_trimMemoryAndAtomicClearBrowsingData() = runTest {
        var clearedMask = -1L
        var closedCount = 0

        val pool = GeckoSessionPool(
            context = appContext,
            maxLiveSessions = 5,
            sessionFactory = { cfg -> GeckoSession(cfg.toSettings()) },
            openSession = { },
            closeSession = { closedCount++ },
            clearStorage = { mask -> clearedMask = mask },
        )

        pool.getOrCreate("a", null, false)
        pool.getOrCreate("b", null, false)
        pool.getOrCreate("c", null, false)
        pool.getOrCreate("d", null, false)

        // Critical trim keeps only active tab ("d").
        pool.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertThat(pool.loadedTabIds.value).containsExactly("d")
        assertThat(closedCount).isEqualTo(3)

        // Atomic clear closes remaining live tab and passes combined Gecko ClearFlags.
        pool.clearBrowsingData(setOf(BrowserClearDataFlag.COOKIES, BrowserClearDataFlag.CACHE))
        assertThat(pool.loadedTabIds.value).isEmpty()
        assertThat(closedCount).isEqualTo(4)
        assertThat(clearedMask and StorageController.ClearFlags.COOKIES).isNotEqualTo(0L)
        assertThat(clearedMask and StorageController.ClearFlags.ALL_CACHES).isNotEqualTo(0L)
    }

    @Test
    fun geckoTabController_emitsEventsAndHandlesRebindHost() = runTest {
        val session = GeckoSession(GeckoSessionSettings.Builder().build())
        val controller = GeckoTabController(
            tabId = "tab-g",
            session = session,
            isIncognito = false,
            contextId = "navai-ws-main",
        )

        val owner = Any()
        controller.rebindHost(owner)
        assertThat(controller.currentHost()).isSameInstanceAs(owner)
        controller.rebindHost(null)
        assertThat(controller.currentHost()).isNull()

        var received: BrowserTabEvent? = null
        val job = backgroundScope.launch {
            received = controller.events.first()
        }
        runCurrent()

        controller.emitEvent(BrowserTabEvent.PageStarted("https://example.org"))
        runCurrent()

        assertThat(received).isEqualTo(BrowserTabEvent.PageStarted("https://example.org"))
        assertThat(controller.currentUrl.value).isEqualTo("https://example.org")
        job.cancel()
        assertThat(controller.restoreState(ByteArray(0))).isFalse()
    }

    @Test
    fun geckoViewHost_usesSurfaceViewBackendAndRebindsDelegate() {
        val host = GeckoViewHost(context = appContext)

        assertThat(host.backend).isEqualTo(GeckoView.BACKEND_SURFACE_VIEW)
        assertThat(host.childCount).isEqualTo(1)
        assertThat(host.getChildAt(0)).isSameInstanceAs(host.geckoView)

        host.rebind { appContext }
        assertThat(host.geckoView.activityContextDelegate?.activityContext).isSameInstanceAs(appContext)
        assertThat(host.detachSession()).isNull()
    }
}
