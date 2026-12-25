package com.jestk.browser.engine.gecko

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.gecko.extensions.PendingExtensionInstallPrompt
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

        // Restore default so unrelated Robolectric tests observe WEBVIEW.
        BrowserEnginePreferenceStore.save(context, BrowserEngineType.WEBVIEW)
    }

    @Test
    fun `shouldLoadInitialGeckoUrl skips blanks about blank and matching urls`() {
        assertThat(shouldLoadInitialGeckoUrl(null, "")).isFalse()
        assertThat(shouldLoadInitialGeckoUrl(null, "   ")).isFalse()
        assertThat(shouldLoadInitialGeckoUrl(null, "about:blank")).isFalse()
        assertThat(shouldLoadInitialGeckoUrl("https://addons.mozilla.org/", "https://addons.mozilla.org/")).isFalse()
        assertThat(shouldLoadInitialGeckoUrl("https://example.com/", "https://addons.mozilla.org/")).isTrue()
        assertThat(shouldLoadInitialGeckoUrl(null, "https://addons.mozilla.org/en-US/android/")).isTrue()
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
    fun `pending extension install prompt denies safely by default`() {
        var resolvedGranted: Boolean? = null
        var resolvedPrivate: Boolean? = null
        val prompt = PendingExtensionInstallPrompt(
            extensionId = "darkreader@darkreader.org",
            name = "Dark Reader",
            version = "4.9.0",
            permissions = emptyList(),
            origins = emptyList(),
            onResolve = { granted, allowPrivate ->
                resolvedGranted = granted
                resolvedPrivate = allowPrivate
            },
        )
        prompt.respond(granted = false)
        assertThat(resolvedGranted).isFalse()
        assertThat(resolvedPrivate).isFalse()
    }

    @Test
    fun `shouldReleaseGeckoFirstPaint clears Home hold on frame progress finish and crash`() {
        assertThat(shouldReleaseGeckoFirstPaint(com.jestk.browser.engine.core.BrowserTabEvent.FirstFrameRendered)).isTrue()
        assertThat(shouldReleaseGeckoFirstPaint(com.jestk.browser.engine.core.BrowserTabEvent.PageFinished("https://google.com"))).isTrue()
        assertThat(shouldReleaseGeckoFirstPaint(com.jestk.browser.engine.core.BrowserTabEvent.ProcessCrashed(false))).isTrue()
        assertThat(shouldReleaseGeckoFirstPaint(com.jestk.browser.engine.core.BrowserTabEvent.ProgressChanged(40))).isTrue()
        assertThat(shouldReleaseGeckoFirstPaint(com.jestk.browser.engine.core.BrowserTabEvent.ProgressChanged(10))).isFalse()
        assertThat(shouldReleaseGeckoFirstPaint(com.jestk.browser.engine.core.BrowserTabEvent.PageStarted("https://google.com"))).isFalse()
    }
}
