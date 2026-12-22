package com.jestk.browser.engine.core

/**
 * Supported browser rendering engines.
 *
 * Pure Kotlin (zero Android imports) so future desktop targets (e.g., Windows `.exe`)
 * can share the same contracts and state models.
 */
enum class BrowserEngineType(val storageKey: String) {
    WEBVIEW("webview"),
    GECKOVIEW("geckoview"),
    ;

    companion object {
        /** Default engine until GeckoView passes full parity and rollout QA (Phase 12). */
        val DEFAULT: BrowserEngineType = WEBVIEW

        /** Parses a persisted key safely, falling back to [DEFAULT] on unknown or null input. */
        fun fromStorageKey(raw: String?): BrowserEngineType =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}
