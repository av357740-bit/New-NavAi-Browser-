package com.jestk.browser.domain.model

import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.core.ExtensionSource

/**
 * Pure Kotlin metadata record for an installed WebExtension.
 *
 * Kept free of `android.*` imports so the model stays reusable on future desktop targets
 * (Windows `.exe`) alongside Android GeckoView.
 */
data class BrowserExtension(
    val id: String,
    val name: String,
    val version: String,
    val source: ExtensionSource,
    val installUri: String,
    val enabled: Boolean = true,
    val allowPrivateBrowsing: Boolean = false,
    val pinnedToMenu: Boolean = false,
    val isBuiltIn: Boolean = false,
    val description: String = "",
    val homepageUrl: String? = null,
    val installedAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    /** Projects this persisted record to the engine-agnostic summary contract. */
    fun toSummary(): BrowserExtensionSummary = BrowserExtensionSummary(
        id = id,
        name = name,
        version = version,
        source = source,
        enabled = enabled,
        allowPrivateBrowsing = allowPrivateBrowsing,
        pinnedToMenu = pinnedToMenu,
        isBuiltIn = isBuiltIn,
    )
}
