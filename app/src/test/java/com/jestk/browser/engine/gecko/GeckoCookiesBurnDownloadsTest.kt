package com.jestk.browser.engine.gecko

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserEngineType
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.mozilla.geckoview.StorageController

class GeckoCookiesBurnDownloadsTest {

    @Test
    fun atomicBurn_executesStrictlyInOrderAndReportsSuccess() = runTest {
        val steps = mutableListOf<String>()
        var capturedFlags = 0L

        val burner = GeckoAtomicBurn(
            closeAllSessions = { steps.add("close_sessions") },
            clearStorage = { flags ->
                capturedFlags = flags
                steps.add("clear_storage")
            },
            clearContext = { ctx -> steps.add("clear_context:$ctx") },
            wipeDiskDir = {
                steps.add("wipe_disk")
                true
            },
        )

        val report = burner.burn(workspaceContextIds = listOf("navai-ws-personal", "   ", "navai-ws-work"))

        assertThat(report.allSucceeded).isTrue()
        assertThat(report.contextsCleared).isEqualTo(2)
        assertThat(report.dirsWiped).isEqualTo(1)
        assertThat(capturedFlags).isEqualTo(StorageController.ClearFlags.ALL)
        assertThat(steps).containsExactly(
            "close_sessions",
            "clear_storage",
            "clear_context:navai-ws-personal",
            "clear_context:navai-ws-work",
            "wipe_disk",
        ).inOrder()
    }

    @Test
    fun atomicBurn_reportsFailureWithoutSkippingCleanupSteps() = runTest {
        var wiped = false
        val burner = GeckoAtomicBurn(
            closeAllSessions = {},
            clearStorage = { error("simulated failure") },
            clearContext = {},
            wipeDiskDir = {
                wiped = true
                true
            },
        )

        val report = burner.burn()
        assertThat(report.allSucceeded).isFalse()
        assertThat(report.storageCleared).isFalse()
        assertThat(report.errors).hasSize(1)
        assertThat(wiped).isTrue()
    }

    @Test
    fun cookieBridge_delegatesIncognitoCloseAndOptionalBridgeReadWrite() = runTest {
        var closedPrivate = false
        val store = mutableMapOf<String, String>()
        val bridge = GeckoCookieBridge(
            storageControllerProvider = { null },
            closePrivateSessions = { closedPrivate = true },
            bridgeReader = { url, _ -> store[url] },
            bridgeWriter = { url, header, _ -> store[url] = header },
        )

        bridge.setCookie("https://example.com", "sid=123", isIncognito = false)
        assertThat(bridge.getCookies("https://example.com", isIncognito = false)).isEqualTo("sid=123")

        bridge.clearCookies(isIncognito = true)
        assertThat(closedPrivate).isTrue()

        assertThat(CookieMigrationNotice.shouldShowOneTimeSwitchNotice(BrowserEngineType.WEBVIEW, BrowserEngineType.GECKOVIEW)).isTrue()
        assertThat(CookieMigrationNotice.shouldShowOneTimeSwitchNotice(BrowserEngineType.GECKOVIEW, BrowserEngineType.GECKOVIEW)).isFalse()
        assertThat(CookieMigrationNotice.shouldShowOneTimeSwitchNotice(null, BrowserEngineType.GECKOVIEW)).isFalse()
    }

    @Test
    fun downloadBridge_classifiesDecodesDataUrisAndSanitizesFilenames() {
        assertThat(GeckoDownloadBridge.classifyUri("https://example.com/a.zip")).isEqualTo(DownloadUriKind.HTTP_HTTPS)
        assertThat(GeckoDownloadBridge.classifyUri("blob:https://example.com/123")).isEqualTo(DownloadUriKind.BLOB)
        assertThat(GeckoDownloadBridge.classifyUri("data:text/plain;base64,SGVsbG8=")).isEqualTo(DownloadUriKind.DATA)
        assertThat(GeckoDownloadBridge.classifyUri("javascript:void(0)")).isEqualTo(DownloadUriKind.UNSUPPORTED)

        val decodedB64 = GeckoDownloadBridge.decodeDataUri("data:text/plain;base64,SGVsbG8=")
        assertThat(decodedB64).isNotNull()
        assertThat(decodedB64!!.mimeType).isEqualTo("text/plain")
        assertThat(decodedB64.bytes.toString(Charsets.UTF_8)).isEqualTo("Hello")

        val decodedPlain = GeckoDownloadBridge.decodeDataUri("data:text/csv,a%2Cb%0A1%2C2")
        assertThat(decodedPlain!!.bytes.toString(Charsets.UTF_8)).isEqualTo("a,b\n1,2")

        // Enforces max byte budget to prevent OOM on low-RAM devices.
        assertThat(GeckoDownloadBridge.decodeDataUri("data:text/plain;base64,SGVsbG8=", maxBytes = 2)).isNull()

        // Path-traversal and RFC 5987 header handling.
        assertThat(GeckoDownloadBridge.sanitizeFileName("../../evil/app.apk")).isEqualTo("app.apk")
        assertThat(
            GeckoDownloadBridge.resolveSafeFileName("attachment; filename*=UTF-8''my%20report.pdf", null),
        ).isEqualTo("my report.pdf")
        assertThat(
            GeckoDownloadBridge.resolveSafeFileName("attachment; filename=\"invoice.pdf\"", "https://x.com/a"),
        ).isEqualTo("invoice.pdf")
        assertThat(
            GeckoDownloadBridge.resolveSafeFileName(null, "https://example.com/files/doc.zip?token=1"),
        ).isEqualTo("doc.zip")
    }
}
