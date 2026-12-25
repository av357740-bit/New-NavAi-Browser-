package com.navai.browser.desktop

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserClearDataFlag
import com.jestk.browser.engine.core.BrowserEngineType
import kotlinx.coroutines.runBlocking
import org.junit.Test

class DesktopEnginePoolTest {

    @Test
    fun `engine profiles expose WebView2 lightweight and Gecko desktop extension support`() {
        assertThat(DesktopEngineProfile.WEBVIEW2_LIGHTWEIGHT.approxSizeMb).isEqualTo(25)
        assertThat(DesktopEngineProfile.WEBVIEW2_LIGHTWEIGHT.supportsXpiExtensions).isFalse()
        assertThat(DesktopEngineProfile.WEBVIEW2_LIGHTWEIGHT.coreEngineType).isEqualTo(BrowserEngineType.WEBVIEW)

        assertThat(DesktopEngineProfile.GECKO_DESKTOP_EXTENSIONS.supportsXpiExtensions).isTrue()
        assertThat(DesktopEngineProfile.GECKO_DESKTOP_EXTENSIONS.coreEngineType).isEqualTo(BrowserEngineType.GECKOVIEW)
    }

    @Test
    fun `tab controller handles history back forward javascript block zoom and state round trip`() {
        val controller = DesktopTabController(
            tabId = "tab-1",
            isIncognito = false,
            workspaceId = "work",
            profile = DesktopEngineProfile.GECKO_DESKTOP_EXTENSIONS,
        )
        controller.loadUrl("javascript:alert(1)")
        assertThat(controller.currentUrl.value).isNull()

        controller.loadUrl("example.com")
        controller.loadUrl("https://addons.mozilla.org")
        assertThat(controller.currentUrl.value).isEqualTo("https://addons.mozilla.org")
        assertThat(controller.canGoBack.value).isTrue()
        assertThat(controller.canGoForward.value).isFalse()

        assertThat(controller.goBack()).isTrue()
        assertThat(controller.currentUrl.value).isEqualTo("https://example.com")
        assertThat(controller.canGoForward.value).isTrue()

        assertThat(controller.goForward()).isTrue()
        assertThat(controller.currentUrl.value).isEqualTo("https://addons.mozilla.org")

        controller.setZoomPercent(999)
        assertThat(controller.zoomPercent).isEqualTo(300)
        controller.setTextZoomPercent(10)
        assertThat(controller.textZoomPercent).isEqualTo(50)

        val saved = controller.saveState()
        assertThat(saved).isNotNull()

        val restored = DesktopTabController(
            tabId = "tab-1",
            isIncognito = false,
            workspaceId = "work",
            profile = DesktopEngineProfile.GECKO_DESKTOP_EXTENSIONS,
        )
        assertThat(restored.restoreState(saved!!)).isTrue()
        assertThat(restored.currentUrl.value).isEqualTo("https://addons.mozilla.org")
        assertThat(restored.canGoBack.value).isTrue()
    }

    @Test
    fun `engine pool enforces workspace isolation LRU eviction and atomic clear`() = runBlocking {
        val pool = DesktopEnginePool(
            profile = DesktopEngineProfile.GECKO_DESKTOP_EXTENSIONS,
            maxLiveTabs = 2,
        )
        val tab1 = pool.getOrCreate("t1", workspaceId = "personal", isIncognito = false)
        tab1.loadUrl("https://example.com")
        val tab2 = pool.getOrCreate("t2", workspaceId = "work", isIncognito = false)
        tab2.loadUrl("https://mozilla.org")
        pool.getOrCreate("t3", workspaceId = "work", isIncognito = true)

        assertThat(pool.loadedTabIds.value).containsExactly("t2", "t3")

        val recreatedIncognito = pool.getOrCreate("t2", workspaceId = "work", isIncognito = true)
        assertThat(recreatedIncognito.isIncognito).isTrue()
        assertThat(recreatedIncognito.saveState()).isNull()

        pool.clearBrowsingData(setOf(BrowserClearDataFlag.COOKIES, BrowserClearDataFlag.HISTORY))
        assertThat(pool.loadedTabIds.value).isEmpty()
        assertThat(pool.clearedHistoryFlags).hasSize(1)
    }
}
