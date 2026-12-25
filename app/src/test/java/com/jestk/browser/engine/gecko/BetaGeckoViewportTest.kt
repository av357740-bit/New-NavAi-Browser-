package com.jestk.browser.engine.gecko

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabEvent
import com.jestk.browser.engine.gecko.extensions.PendingExtensionInstallPrompt
import com.jestk.browser.ui.overlays.formatExtensionBadgeText
import com.jestk.browser.ui.screens.BrowserEnginePreferenceStore
import com.jestk.browser.ui.views.shouldLoadInitialGeckoUrl
import com.jestk.browser.ui.views.shouldReleaseGeckoFirstPaint
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BetaGeckoViewportTest {

    @Test
    fun `engine preference store updates reactive flow and persists choice`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserEnginePreferenceStore.save(context, BrowserEngineType.WEBVIEW)
        assertThat(BrowserEnginePreferenceStore.engine.value).isEqualTo(BrowserEngineType.WEBVIEW)

        BrowserEnginePreferenceStore.save(context, BrowserEngineType.GECKOVIEW)
        assertThat(BrowserEnginePreferenceStore.engine.value).isEqualTo(BrowserEngineType.GECKOVIEW)
        assertThat(BrowserEnginePreferenceStore.load(context)).isEqualTo(BrowserEngineType.GECKOVIEW)

        BrowserEnginePreferenceStore.save(context, BrowserEngineType.WEBVIEW)
    }

    @Test
    fun `shouldLoadInitialGeckoUrl prevents redirect reload loops on search engines`() {
        assertThat(shouldLoadInitialGeckoUrl(null, "")).isFalse()
        assertThat(shouldLoadInitialGeckoUrl(null, "   ")).isFalse()
        assertThat(shouldLoadInitialGeckoUrl(null, "about:blank")).isFalse()
        assertThat(shouldLoadInitialGeckoUrl(null, "https://www.google.com/search?q=navai")).isTrue()
        assertThat(shouldLoadInitialGeckoUrl("about:blank", "https://duckduckgo.com/?q=navai")).isTrue()
        // Any non-blank live session URL MUST return false so server redirects (&sei=..., &t=h_) never reload in a loop!
        assertThat(
            shouldLoadInitialGeckoUrl(
                "https://www.google.com/search?q=navai&sei=abc123",
                "https://www.google.com/search?q=navai",
            ),
        ).isFalse()
        assertThat(
            shouldLoadInitialGeckoUrl(
                "https://duckduckgo.com/?q=navai&t=h_&ia=web",
                "https://duckduckgo.com/?q=navai",
            ),
        ).isFalse()
        assertThat(
            shouldLoadInitialGeckoUrl(
                "https://example.com/",
                "https://addons.mozilla.org/",
            ),
        ).isFalse()
    }

    @Test
    fun `pending extension install prompt deduplicates access and forwards explicit consent`() {
        val combined = PendingExtensionInstallPrompt.combineRequestedAccess(
            permissions = arrayOf("tabs", "storage", "  tabs  ", ""),
            origins = arrayOf("https://*.example.com/*", "storage"),
        )
        assertThat(combined).containsExactly("tabs", "storage", "https://*.example.com/*").inOrder()

        var resolvedGranted: Boolean? = null
        var resolvedPrivate: Boolean? = null
        val prompt = PendingExtensionInstallPrompt(
            extensionId = "uBlock0@raymondhill.net",
            name = "uBlock Origin",
            version = "1.62.0",
            permissions = listOf("tabs", "storage"),
            origins = listOf("<all_urls>"),
            onResolve = { granted, allowPrivate ->
                resolvedGranted = granted
                resolvedPrivate = allowPrivate
            },
        )
        prompt.respond(granted = true, allowPrivate = true)
        assertThat(resolvedGranted).isTrue()
        assertThat(resolvedPrivate).isTrue()
    }

    @Test
    fun `shouldReleaseGeckoFirstPaint clears Home hold on frame progress finish and crash`() {
        assertThat(shouldReleaseGeckoFirstPaint(BrowserTabEvent.FirstFrameRendered)).isTrue()
        assertThat(shouldReleaseGeckoFirstPaint(BrowserTabEvent.PageFinished("https://google.com"))).isTrue()
        assertThat(shouldReleaseGeckoFirstPaint(BrowserTabEvent.ProcessCrashed(false))).isTrue()
        assertThat(shouldReleaseGeckoFirstPaint(BrowserTabEvent.ProgressChanged(20))).isTrue()
        assertThat(shouldReleaseGeckoFirstPaint(BrowserTabEvent.ProgressChanged(5))).isFalse()
        assertThat(shouldReleaseGeckoFirstPaint(BrowserTabEvent.PageStarted("https://google.com"))).isFalse()
    }

    @Test
    fun `formatExtensionBadgeText hides blanks and truncates beyond two characters`() {
        assertThat(formatExtensionBadgeText(null)).isNull()
        assertThat(formatExtensionBadgeText("   ")).isNull()
        assertThat(formatExtensionBadgeText("3")).isEqualTo("3")
        assertThat(formatExtensionBadgeText("28")).isEqualTo("28")
        assertThat(formatExtensionBadgeText("123")).isEqualTo("12…")
        assertThat(formatExtensionBadgeText("NEW")).isEqualTo("NE…")
    }
}
