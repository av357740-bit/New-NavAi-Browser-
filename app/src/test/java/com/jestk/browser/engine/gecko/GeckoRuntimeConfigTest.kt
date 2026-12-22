package com.jestk.browser.engine.gecko

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeckoRuntimeConfigTest {

    @Test
    fun forApp_releaseDisablesDebugFlagsAndKeepsExtensionsIsolatedAndTelemetryOff() {
        val config = GeckoRuntimeConfig.forApp(isDebug = false)

        assertThat(config.isDebug).isFalse()
        assertThat(config.extensionsProcessEnabled).isTrue()
        assertThat(config.extensionsWebApiEnabled).isTrue()
        assertThat(config.aboutConfigEnabled).isFalse()
        assertThat(config.telemetryEnabled).isFalse()
        assertThat(config.automaticFontSizeAdjustment).isFalse()
        assertThat(config.globalPrivacyControlEnabled).isTrue()
        assertThat(config.lowMemoryDetectionEnabled).isTrue()
        assertThat(config.translationsOfferPopup).isFalse()
        assertThat(config.preferredColorScheme).isEqualTo(GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM)
    }

    @Test
    fun forApp_debugEnablesDebugFlagsWithoutEnablingTelemetryOrAboutConfig() {
        val config = GeckoRuntimeConfig.forApp(isDebug = true)

        assertThat(config.isDebug).isTrue()
        assertThat(config.telemetryEnabled).isFalse()
        assertThat(config.aboutConfigEnabled).isFalse()
        assertThat(config.extensionsProcessEnabled).isTrue()
        assertThat(config.extensionsWebApiEnabled).isTrue()
    }

    @Test
    fun holder_startsUninitializedBeforeFirstCreate() {
        assertThat(GeckoRuntimeHolder.isInitialized()).isFalse()
        assertThat(GeckoRuntimeHolder.peek()).isNull()
    }
}
