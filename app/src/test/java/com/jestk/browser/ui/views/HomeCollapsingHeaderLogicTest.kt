// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.views

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeCollapsingHeaderLogicTest {

    private val expandedPx = 564f
    private val collapsedPx = 156f

    @Test
    fun computeHomeHeaderHeightPx_clampsAcrossScrollOffsets() {
        assertThat(computeHomeHeaderHeightPx(expandedPx, collapsedPx, 0, 0)).isEqualTo(expandedPx)
        assertThat(computeHomeHeaderHeightPx(expandedPx, collapsedPx, 0, -20)).isEqualTo(expandedPx)
        assertThat(computeHomeHeaderHeightPx(expandedPx, collapsedPx, 0, 200)).isEqualTo(expandedPx - 200f)
        assertThat(computeHomeHeaderHeightPx(expandedPx, collapsedPx, 0, 9999)).isEqualTo(collapsedPx)
        assertThat(computeHomeHeaderHeightPx(expandedPx, collapsedPx, 1, 0)).isEqualTo(collapsedPx)
    }

    @Test
    fun computeHomeHeaderCollapseFraction_andSnapThreshold() {
        val midPx = (expandedPx + collapsedPx) / 2f
        assertThat(computeHomeHeaderCollapseFraction(expandedPx, expandedPx, collapsedPx)).isEqualTo(0f)
        assertThat(computeHomeHeaderCollapseFraction(collapsedPx, expandedPx, collapsedPx)).isEqualTo(1f)
        assertThat(computeHomeHeaderCollapseFraction(midPx, expandedPx, collapsedPx)).isWithin(0.001f).of(0.5f)

        assertThat(shouldSnapHomeHeaderCollapsed(0.49f)).isFalse()
        assertThat(shouldSnapHomeHeaderCollapsed(0.5f)).isFalse()
        assertThat(shouldSnapHomeHeaderCollapsed(0.51f)).isTrue()

        assertThat(computeHomeHeaderSnapOffsetPx(0.4f, expandedPx, collapsedPx)).isEqualTo(0)
        assertThat(computeHomeHeaderSnapOffsetPx(0.75f, expandedPx, collapsedPx)).isEqualTo((expandedPx - collapsedPx).toInt())
    }

    @Test
    fun computeHomeHeaderScale_interpolatesCleanlyBetweenOneAndMinScale() {
        assertThat(computeHomeHeaderScale(0f)).isEqualTo(1f)
        assertThat(computeHomeHeaderScale(1f)).isEqualTo(HOME_HEADER_MIN_SCALE)
        assertThat(computeHomeHeaderScale(-1f)).isEqualTo(1f)
        assertThat(computeHomeHeaderScale(2f)).isEqualTo(HOME_HEADER_MIN_SCALE)
        assertThat(computeHomeHeaderCollapsedDpLimitCheck()).isTrue()
    }

    private fun computeHomeHeaderCollapsedDpLimitCheck(): Boolean =
        HOME_HEADER_COLLAPSED_HEIGHT_DP <= 52
}
