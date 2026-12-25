package com.jestk.browser.engine.gecko

import org.mozilla.geckoview.GeckoRuntimeSettings

/**
 * Immutable runtime configuration for NavAI's single [org.mozilla.geckoview.GeckoRuntime].
 * Kept separate from [GeckoRuntimeHolder] so settings contracts can be unit-tested cleanly
 * without loading Gecko native libraries.
 */
data class GeckoRuntimeConfig(
    val isDebug: Boolean,
    val extensionsProcessEnabled: Boolean = true,
    val extensionsWebApiEnabled: Boolean = true,
    val aboutConfigEnabled: Boolean = false,
    val telemetryEnabled: Boolean = false,
    val automaticFontSizeAdjustment: Boolean = false,
    val globalPrivacyControlEnabled: Boolean = true,
    val lowMemoryDetectionEnabled: Boolean = true,
    val translationsOfferPopup: Boolean = false,
    val enterpriseRootsEnabled: Boolean = true,
    val preferredColorScheme: Int = GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM,
) {
    /** Builds the GeckoView settings object with strict privacy and extension defaults. */
    fun toSettings(): GeckoRuntimeSettings =
        GeckoRuntimeSettings.Builder()
            .extensionsProcessEnabled(extensionsProcessEnabled)
            .extensionsWebAPIEnabled(extensionsWebApiEnabled)
            .aboutConfigEnabled(aboutConfigEnabled)
            .consoleOutput(isDebug)
            .remoteDebuggingEnabled(isDebug)
            .debugLogging(isDebug)
            .automaticFontSizeAdjustment(automaticFontSizeAdjustment)
            .globalPrivacyControlEnabled(globalPrivacyControlEnabled)
            .lowMemoryDetection(lowMemoryDetectionEnabled)
            .translationsOfferPopup(translationsOfferPopup)
            .enterpriseRootsEnabled(enterpriseRootsEnabled)
            .preferredColorScheme(preferredColorScheme)
            .build()

    companion object {
        /** Production/default config: extensions isolated in their own process, zero telemetry. */
        fun forApp(isDebug: Boolean): GeckoRuntimeConfig =
            GeckoRuntimeConfig(isDebug = isDebug)
    }
}
