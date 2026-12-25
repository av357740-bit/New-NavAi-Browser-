package com.jestk.browser.domain.model

/** Active side in a dual-pane split-screen browsing session (Phase 16 / Q30). */
enum class SplitPane {
    PRIMARY,
    SECONDARY,
}

/** Split axis: stacked vertically on portrait phones, side-by-side on landscape/tablet/Windows. */
enum class SplitOrientation {
    VERTICAL,
    HORIZONTAL,
}

/**
 * Pure Kotlin state and transition rules for Split-Screen / Dual Pane browsing (Phase 16).
 * Zero `android.*` or Compose imports so Android and future Windows `.exe` share it verbatim.
 */
data class SplitScreenState(
    val isEnabled: Boolean = false,
    val primaryTabId: String? = null,
    val secondaryTabId: String? = null,
    val splitRatio: Float = DEFAULT_RATIO,
    val activePane: SplitPane = SplitPane.PRIMARY,
    val orientation: SplitOrientation = SplitOrientation.VERTICAL,
) {
    /** Returns the tab ID that receives address-bar, Back, extensions, and AI commands. */
    fun activeTabId(): String? = when (activePane) {
        SplitPane.PRIMARY -> primaryTabId ?: secondaryTabId
        SplitPane.SECONDARY -> secondaryTabId ?: primaryTabId
    }

    /** True when both distinct tab IDs are populated and split mode is enabled. */
    fun isShowingDualPanes(availableWidthDp: Int): Boolean =
        isEnabled &&
            canEnableSplit(availableWidthDp) &&
            !primaryTabId.isNullOrBlank() &&
            !secondaryTabId.isNullOrBlank() &&
            primaryTabId != secondaryTabId

    /** Throttles only the inactive pane on low-RAM devices (3-4 GB phones, Q30). */
    fun shouldThrottlePane(pane: SplitPane, isLowRamDevice: Boolean): Boolean =
        isEnabled && isLowRamDevice && pane != activePane

    fun focusPane(pane: SplitPane): SplitScreenState =
        if (activePane == pane) this else copy(activePane = pane)

    fun withRatio(rawRatio: Float): SplitScreenState =
        copy(splitRatio = clampRatio(rawRatio))

    fun resetRatio(): SplitScreenState =
        copy(splitRatio = DEFAULT_RATIO)

    fun swapPanes(): SplitScreenState =
        if (!isEnabled) this else copy(
            primaryTabId = secondaryTabId,
            secondaryTabId = primaryTabId,
            activePane = if (activePane == SplitPane.PRIMARY) SplitPane.SECONDARY else SplitPane.PRIMARY,
        )

    fun closeSplit(): SplitScreenState = SplitScreenState(
        isEnabled = false,
        primaryTabId = activeTabId(),
        secondaryTabId = null,
        splitRatio = DEFAULT_RATIO,
        activePane = SplitPane.PRIMARY,
        orientation = orientation,
    )

    companion object {
        const val MIN_RATIO = 0.30f
        const val MAX_RATIO = 0.70f
        const val DEFAULT_RATIO = 0.50f
        const val MIN_SPLIT_WIDTH_DP = 320
        const val LOW_RAM_THRESHOLD_MB = 4_096

        fun clampRatio(raw: Float): Float =
            if (raw.isFinite()) raw.coerceIn(MIN_RATIO, MAX_RATIO) else DEFAULT_RATIO

        fun canEnableSplit(availableWidthDp: Int): Boolean =
            availableWidthDp >= MIN_SPLIT_WIDTH_DP

        fun resolveOrientation(isLandscape: Boolean): SplitOrientation =
            if (isLandscape) SplitOrientation.HORIZONTAL else SplitOrientation.VERTICAL

        fun isLowRamDeviceMb(totalMemoryMb: Int): Boolean =
            totalMemoryMb in 1..LOW_RAM_THRESHOLD_MB

        /**
         * Opens dual-pane mode with two distinct tabs. Falls back safely to single-pane when
         * screen width is below [MIN_SPLIT_WIDTH_DP] or both tab IDs match.
         */
        fun openSplit(
            primaryTabId: String,
            secondaryTabId: String,
            availableWidthDp: Int,
            isLandscape: Boolean,
        ): SplitScreenState {
            val orient = resolveOrientation(isLandscape)
            if (!canEnableSplit(availableWidthDp) || primaryTabId == secondaryTabId) {
                return SplitScreenState(
                    isEnabled = false,
                    primaryTabId = primaryTabId,
                    secondaryTabId = null,
                    splitRatio = DEFAULT_RATIO,
                    activePane = SplitPane.PRIMARY,
                    orientation = orient,
                )
            }
            return SplitScreenState(
                isEnabled = true,
                primaryTabId = primaryTabId,
                secondaryTabId = secondaryTabId,
                splitRatio = DEFAULT_RATIO,
                activePane = SplitPane.SECONDARY,
                orientation = orient,
            )
        }
    }
}
