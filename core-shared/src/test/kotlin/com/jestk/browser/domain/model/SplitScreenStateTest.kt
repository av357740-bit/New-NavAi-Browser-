package com.jestk.browser.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class SplitScreenStateTest {

    @Test
    fun openSplit_enforcesMinWidthFallbackAndDistinctTabs() {
        val narrow = SplitScreenState.openSplit("t1", "t2", availableWidthDp = 300, isLandscape = false)
        assertThat(narrow.isShowingDualPanes(300)).isFalse()
        assertThat(narrow.isEnabled).isFalse()

        val duplicate = SplitScreenState.openSplit("t1", "t1", availableWidthDp = 412, isLandscape = false)
        assertThat(duplicate.isEnabled).isFalse()

        val dual = SplitScreenState.openSplit("t1", "t2", availableWidthDp = 412, isLandscape = true)
        assertThat(dual.isShowingDualPanes(412)).isTrue()
        assertThat(dual.orientation).isEqualTo(SplitOrientation.HORIZONTAL)
        assertThat(dual.activeTabId()).isEqualTo("t2")
    }

    @Test
    fun ratioFocusSwapClose_behavePredictably() {
        val initial = SplitScreenState.openSplit("left", "right", availableWidthDp = 800, isLandscape = true)
        assertThat(initial.withRatio(0.1f).splitRatio).isEqualTo(SplitScreenState.MIN_RATIO)
        assertThat(initial.withRatio(0.95f).splitRatio).isEqualTo(SplitScreenState.MAX_RATIO)
        assertThat(initial.withRatio(Float.NaN).splitRatio).isEqualTo(SplitScreenState.DEFAULT_RATIO)
        assertThat(initial.withRatio(0.65f).resetRatio().splitRatio).isEqualTo(0.50f)

        val focusedLeft = initial.focusPane(SplitPane.PRIMARY)
        assertThat(focusedLeft.activeTabId()).isEqualTo("left")

        val swapped = focusedLeft.swapPanes()
        assertThat(swapped.primaryTabId).isEqualTo("right")
        assertThat(swapped.secondaryTabId).isEqualTo("left")
        assertThat(swapped.activeTabId()).isEqualTo("left")

        val closed = swapped.closeSplit()
        assertThat(closed.isEnabled).isFalse()
        assertThat(closed.primaryTabId).isEqualTo("left")
        assertThat(closed.secondaryTabId).isNull()
    }

    @Test
    fun lowRamThrottle_onlyThrottlesInactivePaneOnLowRamDevices() {
        val split = SplitScreenState.openSplit("t1", "t2", availableWidthDp = 600, isLandscape = false)
            .focusPane(SplitPane.PRIMARY)

        assertThat(SplitScreenState.isLowRamDeviceMb(3_072)).isTrue()
        assertThat(SplitScreenState.isLowRamDeviceMb(8_192)).isFalse()
        assertThat(split.shouldThrottlePane(SplitPane.PRIMARY, isLowRamDevice = true)).isFalse()
        assertThat(split.shouldThrottlePane(SplitPane.SECONDARY, isLowRamDevice = true)).isTrue()
        assertThat(split.shouldThrottlePane(SplitPane.SECONDARY, isLowRamDevice = false)).isFalse()
    }

    @Test
    fun splitScreenState_isPureKotlinForWindowsReuse() {
        val file = File("src/main/kotlin/com/jestk/browser/domain/model/SplitScreenState.kt")
        assertThat(file.exists()).isTrue()
        val text = file.readText()
        assertThat(text).doesNotContain("import android.")
        assertThat(text).doesNotContain("import androidx.")
    }
}
