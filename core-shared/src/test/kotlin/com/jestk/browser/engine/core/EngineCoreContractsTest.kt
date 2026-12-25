package com.jestk.browser.engine.core

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Pure JVM contract tests for `engine/core` (zero Android dependencies). */
class EngineCoreContractsTest {

    @Test
    fun browserEngineType_parsesKeysAndFallsBackSafelyToGeckoView() {
        assertThat(BrowserEngineType.DEFAULT).isEqualTo(BrowserEngineType.GECKOVIEW)
        assertThat(BrowserEngineType.fromStorageKey("webview")).isEqualTo(BrowserEngineType.WEBVIEW)
        assertThat(BrowserEngineType.fromStorageKey("GECKOVIEW")).isEqualTo(BrowserEngineType.GECKOVIEW)
        assertThat(BrowserEngineType.fromStorageKey("  geckoview  ")).isEqualTo(BrowserEngineType.GECKOVIEW)
        assertThat(BrowserEngineType.fromStorageKey(null)).isEqualTo(BrowserEngineType.GECKOVIEW)
        assertThat(BrowserEngineType.fromStorageKey("")).isEqualTo(BrowserEngineType.GECKOVIEW)
        assertThat(BrowserEngineType.fromStorageKey("unknown_future_engine")).isEqualTo(BrowserEngineType.GECKOVIEW)
    }

    @Test
    fun extensionInstallError_exposesAll11GeckoViewReasons() {
        assertThat(ExtensionInstallError.entries).hasSize(11)
        assertThat(ExtensionInstallError.entries).containsExactly(
            ExtensionInstallError.DOWNLOAD_ERROR,
            ExtensionInstallError.PACKAGE_CORRUPT,
            ExtensionInstallError.STORAGE_ERROR,
            ExtensionInstallError.SIGNATURE_INVALID,
            ExtensionInstallError.IDENTITY_MISMATCH,
            ExtensionInstallError.INCOMPATIBLE_VERSION,
            ExtensionInstallError.UNSUPPORTED_PLATFORM,
            ExtensionInstallError.BLOCKLISTED,
            ExtensionInstallError.ENTERPRISE_ONLY,
            ExtensionInstallError.USER_CANCELLED,
            ExtensionInstallError.RESTART_REQUIRED,
        )
    }

    @Test
    fun proxyConfig_validatesHostAndPortRange() {
        assertThat(BrowserProxyConfig.ORBOT_LOCAL.isValid()).isTrue()
        assertThat(BrowserProxyConfig.ORBOT_LOCAL.scheme).isEqualTo(BrowserProxyScheme.SOCKS5)
        assertThat(BrowserProxyConfig(BrowserProxyScheme.HTTP, "", 8080).isValid()).isFalse()
        assertThat(BrowserProxyConfig(BrowserProxyScheme.HTTPS, "127.0.0.1", 0).isValid()).isFalse()
        assertThat(BrowserProxyConfig(BrowserProxyScheme.SOCKS5, "127.0.0.1", 70000).isValid()).isFalse()
        assertThat(BrowserProxyConfig(BrowserProxyScheme.SOCKS5, "127.0.0.1", 1080).isValid()).isTrue()
    }
}
