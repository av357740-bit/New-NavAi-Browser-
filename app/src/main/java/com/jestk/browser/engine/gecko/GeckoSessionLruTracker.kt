package com.jestk.browser.engine.gecko

import android.content.ComponentCallbacks2
import java.util.LinkedHashMap

/**
 * Pure LRU tracker and saved-state store for [GeckoSessionPool].
 *
 * Keeps at most 3-5 live Gecko sessions on ordinary phones and trims down under Android memory
 * pressure (Q3: preventing OOM kills on 3-4 GB RAM devices) while preserving serialized state so
 * evicted tabs restore seamlessly on reactivation.
 */
class GeckoSessionLruTracker(
    val defaultMaxLiveSessions: Int = DEFAULT_MAX_LIVE_SESSIONS,
) {
    private val lru = LinkedHashMap<String, Unit>(16, 0.75f, true)
    private val savedStates = HashMap<String, ByteArray>()

    @Synchronized
    fun touch(tabId: String) {
        lru[tabId] = Unit
    }

    @Synchronized
    fun remove(tabId: String, clearSavedState: Boolean = true) {
        lru.remove(tabId)
        if (clearSavedState) {
            savedStates.remove(tabId)
        }
    }

    @Synchronized
    fun orderedIdsOldestFirst(): List<String> = lru.keys.toList()

    /**
     * Returns oldest tab IDs to evict so the pool stays within [maxLiveSessions].
     * Never evicts [keepTabId].
     */
    @Synchronized
    fun evictionCandidates(keepTabId: String?, maxLiveSessions: Int = defaultMaxLiveSessions): List<String> {
        val target = maxLiveSessions.coerceAtLeast(1)
        val excess = lru.size - target
        if (excess <= 0) return emptyList()
        val victims = mutableListOf<String>()
        for (id in lru.keys) {
            if (victims.size >= excess) break
            if (id == keepTabId) continue
            victims.add(id)
        }
        return victims
    }

    @Synchronized
    fun putSavedState(tabId: String, state: ByteArray) {
        if (state.isNotEmpty()) {
            savedStates[tabId] = state.copyOf()
        }
    }

    @Synchronized
    fun getSavedState(tabId: String): ByteArray? = savedStates[tabId]?.copyOf()

    @Synchronized
    fun clear() {
        lru.clear()
        savedStates.clear()
    }

    @Synchronized
    fun size(): Int = lru.size

    companion object {
        const val DEFAULT_MAX_LIVE_SESSIONS = 5
        const val TRIM_BACKGROUND_KEEP = 3
        const val TRIM_LOW_KEEP = 2
        const val TRIM_CRITICAL_KEEP = 1

        /**
         * Translates Android [ComponentCallbacks2] trim levels into a safe live session cap.
         * Uses literal thresholds safely across API 26-36 (TRIM_MEMORY_RUNNING_* are deprecated
         * on newer SDKs but still emitted by older Android builds).
         */
        @Suppress("DEPRECATION")
        fun maxSessionsForTrimLevel(
            level: Int,
            defaultMax: Int = DEFAULT_MAX_LIVE_SESSIONS,
        ): Int = when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> TRIM_CRITICAL_KEEP
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> TRIM_LOW_KEEP
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> TRIM_BACKGROUND_KEEP
            else -> defaultMax
        }
    }
}
