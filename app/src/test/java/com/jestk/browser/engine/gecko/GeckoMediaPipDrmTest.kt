package com.jestk.browser.engine.gecko

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.MediaSession
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeckoMediaPipDrmTest {

    @Test
    fun mediaBridge_tracksKeepAliveFullscreenAndPipEligibility() {
        val keepAliveEvents = mutableListOf<Boolean>()
        val bridge = GeckoMediaBridge(onBackgroundKeepAliveChanged = { keepAliveEvents.add(it) })

        bridge.updateStateForTest {
            it.copy(
                isActive = true,
                isPlaying = true,
                isFullscreen = true,
                hasVideoTrack = true,
                videoWidth = 1920L,
                videoHeight = 1080L,
            )
        }
        assertThat(bridge.state.value.shouldKeepAliveInBackground).isTrue()
        assertThat(bridge.state.value.canEnterPip).isTrue()
        assertThat(keepAliveEvents).containsExactly(true)

        bridge.updateStateForTest { it.copy(isPlaying = false, isFullscreen = false) }
        assertThat(bridge.state.value.shouldKeepAliveInBackground).isFalse()
        assertThat(bridge.state.value.canEnterPip).isFalse()
        assertThat(keepAliveEvents).containsExactly(true, false).inOrder()
    }

    @Test
    fun pipAspectRatio_clampsExtremesAndFallsBackTo16By9() {
        assertThat(GeckoMediaBridge.computePipAspectRatio(0L, 0L)).isEqualTo(16 to 9)
        val wide = GeckoMediaBridge.computePipAspectRatio(5000L, 1000L)
        assertThat(wide.first.toFloat() / wide.second).isWithin(0.01f).of(2.39f)
        val tall = GeckoMediaBridge.computePipAspectRatio(1000L, 5000L)
        assertThat(tall.first.toFloat() / tall.second).isWithin(0.01f).of(0.4184f)
        val normal = GeckoMediaBridge.computePipAspectRatio(1920L, 1080L)
        assertThat(normal.first.toFloat() / normal.second).isWithin(0.01f).of(16f / 9f)
    }

    @Test
    fun drmPolicy_parsesWidevineAndRestrictsToHttps() {
        assertThat(GeckoDrmPolicy.parseWidevineLevel("L1")).isEqualTo(WidevineLevel.L1_HD)
        assertThat(GeckoDrmPolicy.parseWidevineLevel("l3")).isEqualTo(WidevineLevel.L3_SD)
        assertThat(GeckoDrmPolicy.parseWidevineLevel(null)).isEqualTo(WidevineLevel.UNAVAILABLE)

        assertThat(GeckoDrmPolicy.canPromptDrm("https://netflix.com", isPrivateMode = false)).isTrue()
        assertThat(GeckoDrmPolicy.canPromptDrm("http://netflix.com", isPrivateMode = false)).isFalse()
        assertThat(GeckoDrmPolicy.canPromptDrm("https://netflix.com", isPrivateMode = true)).isFalse()
        assertThat(GeckoDrmPolicy.canPromptDrm("https://netflix.com", isPrivateMode = true, allowDrmInPrivate = true)).isTrue()
    }

    @Test
    fun geckoTabController_attachesMediaSessionDelegate() {
        val session = GeckoSession(GeckoSessionSettings.Builder().build())
        val controller = GeckoTabController(tabId = "tab-m", session = session, isIncognito = false, contextId = null)
        assertThat(session.mediaSessionDelegate).isSameInstanceAs(controller.mediaBridge)
        assertThat(controller.mediaBridge.state.value.features).isEqualTo(MediaSession.Feature.NONE)
    }
}
