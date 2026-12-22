package com.jestk.browser.engine.gecko

/** Recovery action returned by [GeckoCrashRecovery] when a content process crashes or is killed. */
enum class CrashRecoveryAction {
    /** Automatically reload/restore the tab state once or twice within the safety window. */
    RECOVER,

    /** Stop auto-reloading to avoid an infinite crash loop and show the user a retry UI. */
    SHOW_CRASH_UI,
}

/**
 * Pure sliding-window crash/kill recovery policy for GeckoView tabs.
 *
 * Prevents infinite reload loops on misbehaving pages while seamlessly recovering transient OS
 * low-memory kills (`onKill`) and isolated content crashes (`onCrash`).
 */
class GeckoCrashRecovery(
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val maxAutoRecoveries: Int = DEFAULT_MAX_AUTO_RECOVERIES,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
) {
    private val historyByTab = HashMap<String, ArrayDeque<Long>>()

    /** Records a crash/kill for [tabId] and returns whether to auto-recover or show crash UI. */
    @Synchronized
    fun onCrash(tabId: String): CrashRecoveryAction {
        val now = clockMs()
        val timestamps = historyByTab.getOrPut(tabId) { ArrayDeque() }
        while (timestamps.isNotEmpty() && now - timestamps.first() > windowMs) {
            timestamps.removeFirst()
        }
        return if (timestamps.size < maxAutoRecoveries) {
            timestamps.addLast(now)
            CrashRecoveryAction.RECOVER
        } else {
            CrashRecoveryAction.SHOW_CRASH_UI
        }
    }

    /** Clears crash history once a tab loads cleanly again. */
    @Synchronized
    fun onPageLoaded(tabId: String) {
        historyByTab.remove(tabId)
    }

    /** Drops state for a closed tab. */
    @Synchronized
    fun removeTab(tabId: String) {
        historyByTab.remove(tabId)
    }

    companion object {
        const val DEFAULT_MAX_AUTO_RECOVERIES = 2
        const val DEFAULT_WINDOW_MS = 30_000L
    }
}
