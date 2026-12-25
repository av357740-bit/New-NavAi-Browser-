package com.jestk.browser.engine.gecko

import android.content.ComponentCallbacks2
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.domain.model.SplitPane
import com.jestk.browser.domain.model.SplitScreenState
import org.junit.Test

class PerformanceBudgetPolicyTest {

    @Suppress("DEPRECATION")
    @Test
    fun lruTracker_trimsLiveSessionsProgressivelyUnderMemoryPressure() {
        assertThat(GeckoSessionLruTracker.DEFAULT_MAX_LIVE_SESSIONS).isEqualTo(5)
        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
            .isEqualTo(3)
        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
            .isEqualTo(2)
        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(ComponentCallbacks2.TRIM_MEMORY_MODERATE))
            .isEqualTo(2)
        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
            .isEqualTo(1)
        assertThat(GeckoSessionLruTracker.maxSessionsForTrimLevel(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
            .isEqualTo(1)
    }

    @Test
    fun lruTracker_neverEvictsActiveTabAndPreservesTenPlusTabOrder() {
        val tracker = GeckoSessionLruTracker(defaultMaxLiveSessions = 5)
        for (i in 1..12) {
            tracker.touch("tab-$i")
        }
        // Keep tab-1 alive even though it is oldest.
        val victims = tracker.evictionCandidates(keepTabId = "tab-1", maxLiveSessions = 5)
        assertThat(victims).hasSize(7)
        assertThat(victims).doesNotContain("tab-1")
        assertThat(victims).containsAtLeast("tab-2", "tab-3", "tab-4")
    }

    @Test
    fun geckoRuntimeConfig_keepsTelemetryAndAboutConfigDisabledByDefault() {
        val releaseCfg = GeckoRuntimeConfig.forApp(isDebug = false)
        assertThat(releaseCfg.telemetryEnabled).isFalse()
        assertThat(releaseCfg.aboutConfigEnabled).isFalse()
        assertThat(releaseCfg.extensionsProcessEnabled).isTrue()
        assertThat(releaseCfg.extensionsWebApiEnabled).isTrue()
        assertThat(releaseCfg.lowMemoryDetectionEnabled).isTrue()
        assertThat(releaseCfg.isDebug).isFalse()
    }

    @Test
    fun splitScreen_throttlesInactivePaneOnlyOnLowRamDevices() {
        val state = SplitScreenState.openSplit("a", "b", availableWidthDp = 412, isLandscape = false)
        assertThat(state.activePane).isEqualTo(SplitPane.SECONDARY)
        assertThat(state.shouldThrottlePane(SplitPane.PRIMARY, isLowRamDevice = true)).isTrue()
        assertThat(state.shouldThrottlePane(SplitPane.SECONDARY, isLowRamDevice = true)).isFalse()
    }
}
