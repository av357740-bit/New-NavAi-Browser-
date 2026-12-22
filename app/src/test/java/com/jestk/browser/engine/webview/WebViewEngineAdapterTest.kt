package com.jestk.browser.engine.webview

import android.content.Context
import android.webkit.CookieManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.IncognitoProfile
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WebViewEngineAdapterTest {

    private lateinit var appContext: Context
    private lateinit var webViewPool: WebViewPool
    private lateinit var enginePool: WebViewEnginePool

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        webViewPool = WebViewPool(appContext)
        webViewPool.isMultiProfileSupported = { false }
        enginePool = WebViewEnginePool(webViewPool)
    }

    @After
    fun tearDown() {
        enginePool.clearAll()
    }

    @Test
    fun getOrCreate_reusesSameControllerForSameTabAndReportsWebViewEngine() {
        val first = enginePool.getOrCreate("tab-1", workspaceId = null, isIncognito = false)
        val second = enginePool.getOrCreate("tab-1", workspaceId = null, isIncognito = false)

        assertThat(enginePool.engineType).isEqualTo(BrowserEngineType.WEBVIEW)
        assertThat(first.engineType).isEqualTo(BrowserEngineType.WEBVIEW)
        assertThat(first.isIncognito).isFalse()
        assertThat(first).isSameInstanceAs(second)
        assertThat(enginePool.get("tab-1")).isSameInstanceAs(first)
        assertThat(enginePool.loadedTabIds.value).contains("tab-1")
    }

    @Test
    fun getOrCreate_incognitoUsesCurrentIncognitoProfileAndMarksController() {
        var appliedProfile: String? = null
        webViewPool.isMultiProfileSupported = { true }
        webViewPool.profileProvider = { null }
        webViewPool.profileApplier = { _, name -> appliedProfile = name }

        val controller = enginePool.getOrCreate("inc-1", workspaceId = "work", isIncognito = true)

        assertThat(controller.isIncognito).isTrue()
        assertThat(appliedProfile).isEqualTo(IncognitoProfile.name)
        assertThat(webViewPool.getProfileForTab("inc-1")).isEqualTo(IncognitoProfile.name)
    }

    @Test
    fun getOrCreate_regularWorkspaceUsesWorkspaceIdAsProfile() {
        var appliedProfile: String? = null
        webViewPool.isMultiProfileSupported = { true }
        webViewPool.profileProvider = { null }
        webViewPool.profileApplier = { _, name -> appliedProfile = name }

        val controller = enginePool.getOrCreate("work-1", workspaceId = "ws-work", isIncognito = false)

        assertThat(controller.isIncognito).isFalse()
        assertThat(appliedProfile).isEqualTo("ws-work")
        assertThat(webViewPool.getProfileForTab("work-1")).isEqualTo("ws-work")
    }

    @Test
    fun removeAndClearAll_dropCachedControllersAndPoolEntries() {
        enginePool.getOrCreate("tab-a", workspaceId = null, isIncognito = false)
        enginePool.getOrCreate("tab-b", workspaceId = null, isIncognito = false)

        enginePool.remove("tab-a", keepState = false)
        assertThat(enginePool.get("tab-a")).isNull()
        assertThat(enginePool.get("tab-b")).isNotNull()

        enginePool.clearAll()
        assertThat(enginePool.get("tab-b")).isNull()
        assertThat(enginePool.loadedTabIds.value).isEmpty()
    }

    @Test
    fun tabController_updatesUrlZoomKeepVisibleAndEmitsEvents() = runTest {
        val controller = enginePool.getOrCreate("tab-ctrl", workspaceId = null, isIncognito = false) as WebViewTabController

        var emitted: BrowserTabEvent? = null
        val job = backgroundScope.launch {
            emitted = controller.events.first()
        }
        runCurrent()

        controller.emitEvent(BrowserTabEvent.PageStarted("https://example.com"))
        runCurrent()

        assertThat(emitted).isEqualTo(BrowserTabEvent.PageStarted("https://example.com"))
        assertThat(controller.currentUrl.value).isEqualTo("https://example.com")
        job.cancel()

        controller.setTextZoomPercent(300)
        assertThat(controller.webView.settings.textZoom).isEqualTo(200)
        controller.setTextZoomPercent(10)
        assertThat(controller.webView.settings.textZoom).isEqualTo(50)

        controller.setKeepVisibleForAudio(true)
        assertThat(controller.webView.keepPageVisible).isTrue()
        controller.setKeepVisibleForAudio(false)
        assertThat(controller.webView.keepPageVisible).isFalse()

        assertThat(controller.goBack()).isFalse()
        assertThat(controller.goForward()).isFalse()
    }

    @Test
    fun tabController_loadUrlAndRestoreEmptyState() {
        val controller = enginePool.getOrCreate("tab-nav", workspaceId = null, isIncognito = false) as WebViewTabController

        controller.loadUrl("https://example.org/test")
        assertThat(controller.currentUrl.value).isEqualTo("https://example.org/test")
        assertThat(controller.restoreState(ByteArray(0))).isFalse()
    }

    @Test
    fun cookieBridge_setsReadsAndClearsCookies() = runTest {
        val bridge = WebViewCookieBridge { CookieManager.getInstance() }
        val url = "https://example.com"

        bridge.setCookie(url, "session=abc123", isIncognito = false)
        assertThat(bridge.getCookies(url, isIncognito = false)).contains("session=abc123")

        bridge.clearCookies(isIncognito = false)
        assertThat(bridge.getCookies(url, isIncognito = false)).isNull()
    }

    @Test
    fun pageScriptBridge_rejectsMissingTabAndUnsupportedAction() = runTest {
        val bridge = WebViewPageScriptBridge(webViewPool)

        val missingTabResult = bridge.sendCommand(
            tabId = "does-not-exist",
            action = WebViewPageScriptBridge.ACTION_EVAL,
            payloadJson = "1 + 1",
        )
        assertThat(missingTabResult.isFailure).isTrue()
        assertThat(missingTabResult.exceptionOrNull()).isInstanceOf(IllegalStateException::class.java)

        enginePool.getOrCreate("tab-js", workspaceId = null, isIncognito = false)
        val unsupportedResult = bridge.sendCommand(
            tabId = "tab-js",
            action = "dom_click",
            payloadJson = "{}",
        )
        assertThat(unsupportedResult.isFailure).isTrue()
        assertThat(unsupportedResult.exceptionOrNull()).isInstanceOf(UnsupportedOperationException::class.java)
    }
}
