package com.jestk.browser.engine.gecko

import org.mozilla.geckoview.StorageController

/** Summary of an atomic browsing-data wipe (Q15). */
data class AtomicBurnReport(
    val sessionsClosed: Boolean,
    val storageCleared: Boolean,
    val contextsCleared: Int,
    val dirsWiped: Int,
    val errors: List<String> = emptyList(),
) {
    val allSucceeded: Boolean get() = sessionsClosed && storageCleared && errors.isEmpty()
}

/**
 * Atomic Burn controller guaranteeing that wiped cookies, cache, and storage cannot resurrect
 * from live Gecko sessions or disk caches (Q15).
 *
 * Strictly executes in order:
 * 1. Close all live sessions (flushes/drops in-memory renderers).
 * 2. Clear Gecko `StorageController` with [flags].
 * 3. Clear every workspace `contextId`.
 * 4. Wipe disk cache / temporary directories.
 */
class GeckoAtomicBurn(
    private val closeAllSessions: () -> Unit,
    private val clearStorage: suspend (Long) -> Unit,
    private val clearContext: (String) -> Unit,
    private val wipeDiskDir: () -> Boolean,
) {
    suspend fun burn(
        workspaceContextIds: List<String> = emptyList(),
        flags: Long = StorageController.ClearFlags.ALL,
    ): AtomicBurnReport {
        val errors = mutableListOf<String>()

        val sessionsClosed = runCatching { closeAllSessions() }
            .onFailure { errors.add("close_sessions:${it.javaClass.simpleName}") }
            .isSuccess

        val storageCleared = runCatching { clearStorage(flags) }
            .onFailure { errors.add("clear_storage:${it.javaClass.simpleName}") }
            .isSuccess

        var contextsCleared = 0
        for (rawId in workspaceContextIds) {
            val id = rawId.trim()
            if (id.isEmpty()) continue
            runCatching { clearContext(id) }
                .onSuccess { contextsCleared++ }
                .onFailure { errors.add("clear_context:${it.javaClass.simpleName}") }
        }

        val dirsWiped = runCatching { if (wipeDiskDir()) 1 else 0 }
            .onFailure { errors.add("wipe_disk:${it.javaClass.simpleName}") }
            .getOrDefault(0)

        return AtomicBurnReport(
            sessionsClosed = sessionsClosed,
            storageCleared = storageCleared,
            contextsCleared = contextsCleared,
            dirsWiped = dirsWiped,
            errors = errors,
        )
    }
}
