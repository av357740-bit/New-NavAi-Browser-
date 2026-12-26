package com.jestk.browser.engine.gecko

import com.jestk.browser.data.local.entity.SiteDesktopModeEntity
import com.jestk.browser.engine.SiteDesktopMode
import com.jestk.browser.engine.gecko.ai.NavAiBridgeSecurity
import com.jestk.browser.ui.views.GeckoPullGestureMath
import com.jestk.browser.ui.views.PullPillAction
import com.jestk.browser.ui.views.PullPillState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeckoRedListParityTest {

    @Test
    fun setZoom_isAllowlistedInNavAiBridgeSecurity() {
        assertTrue(NavAiBridgeSecurity.ALLOWED_DOM_ACTIONS.contains("set_zoom"))
    }

    @Test
    fun siteDesktopMode_versionIncrementsOnUpdateAndImmediateSet() {
        val store = SiteDesktopMode(hostOf = { url -> url.substringAfter("://").substringBefore('/') })
        val v0 = store.version.value
        store.setDomainImmediate("https://youtube.com/watch?v=1", true)
        assertTrue(store.version.value > v0)
        assertEquals(true, store.isDesktop("https://m.youtube.com/watch?v=2"))

        val v1 = store.version.value
        store.update(listOf(SiteDesktopModeEntity(domain = "example.com", desktopMode = true)))
        assertTrue(store.version.value > v1)
        assertEquals(true, store.isDesktop("https://example.com"))
    }

    @Test
    fun geckoTabController_zoomClampsAndFiresCallback() {
        val received = mutableListOf<Pair<String, Int>>()
        val controller = GeckoTabController(
            tabId = "tab-zoom",
            session = org.mozilla.geckoview.GeckoSession(),
            isIncognito = false,
            contextId = "navai-ws-1",
            onZoomChanged = { id, pct -> received += id to pct },
        )
        controller.setZoomPercent(70)
        controller.setZoomPercent(10)
        controller.setTextZoomPercent(999)

        assertEquals(
            listOf("tab-zoom" to 70, "tab-zoom" to 50, "tab-zoom" to 200),
            received,
        )
        assertEquals(200, controller.zoomPercent.value)
    }

    @Test
    fun geckoTabController_desktopModeTracksReloadFlagSafelyOnBlankSession() {
        val controller = GeckoTabController(
            tabId = "tab-desktop",
            session = org.mozilla.geckoview.GeckoSession(),
            isIncognito = false,
            contextId = "navai-ws-1",
        )
        // Must not throw on blank session even with reloadIfChanged = true.
        controller.setDesktopMode(true, reloadIfChanged = true)
        controller.setDesktopMode(false, reloadIfChanged = true)
        assertEquals(
            org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_MOBILE,
            controller.session.settings.userAgentMode,
        )
        assertEquals(
            org.mozilla.geckoview.GeckoSessionSettings.VIEWPORT_MODE_MOBILE,
            controller.session.settings.viewportMode,
        )
        controller.setDesktopMode(true, reloadIfChanged = true)
        assertEquals(
            org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_DESKTOP,
            controller.session.settings.userAgentMode,
        )
        assertEquals(
            org.mozilla.geckoview.GeckoSessionSettings.VIEWPORT_MODE_DESKTOP,
            controller.session.settings.viewportMode,
        )
    }

    @Test
    fun geckoMediaBridge_togglesBackgroundKeepAliveOnlyWhenPlaying() {
        val keepAliveEvents = mutableListOf<Boolean>()
        val bridge = GeckoMediaBridge { keepAliveEvents += it }
        bridge.updateStateForTest { it.copy(isActive = true, isPlaying = false) }
        assertTrue(keepAliveEvents.isEmpty())

        bridge.updateStateForTest { it.copy(isActive = true, isPlaying = true) }
        assertEquals(listOf(true), keepAliveEvents)

        bridge.updateStateForTest { it.copy(isPlaying = false) }
        assertEquals(listOf(true, false), keepAliveEvents)
    }

    @Test
    fun geckoPullGestureMath_transitionsAndSelectsAllThreeActions() {
        assertTrue(GeckoPullGestureMath.isVerticalPullDown(dxPx = 4f, dyPx = 28f, touchSlopPx = 12f))
        assertFalse(GeckoPullGestureMath.isVerticalPullDown(dxPx = 40f, dyPx = 28f, touchSlopPx = 12f))

        assertEquals(
            PullPillState.IDLE,
            GeckoPullGestureMath.stateForPullDistance(PullPillState.IDLE, 20f, 44f, 84f),
        )
        assertEquals(
            PullPillState.ARMED,
            GeckoPullGestureMath.stateForPullDistance(PullPillState.IDLE, 50f, 44f, 84f),
        )
        assertEquals(
            PullPillState.SELECTING,
            GeckoPullGestureMath.stateForPullDistance(PullPillState.ARMED, 90f, 44f, 84f),
        )
        // Latched SELECTING stays latched until release or cancel-up.
        assertEquals(
            PullPillState.SELECTING,
            GeckoPullGestureMath.stateForPullDistance(PullPillState.SELECTING, 10f, 44f, 84f),
        )

        assertEquals(PullPillAction.BOOKMARK, GeckoPullGestureMath.selectAction(-70f, 56f))
        assertEquals(PullPillAction.REFRESH, GeckoPullGestureMath.selectAction(0f, 56f))
        assertEquals(PullPillAction.FULLSCREEN, GeckoPullGestureMath.selectAction(70f, 56f))
    }
}
