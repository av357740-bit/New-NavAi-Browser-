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
        /** Default engine: GeckoView is ON permanently so WebExtensions work out of the box. */
        val DEFAULT: BrowserEngineType = GECKOVIEW

        /** Parses a persisted key safely, falling back to [DEFAULT] on unknown or null input. */
        fun fromStorageKey(raw: String?): BrowserEngineType =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}
