package com.jestk.browser.engine

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.ui.overlays.ZOOM_BANNER_AUTO_DISMISS_MS
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PerSiteZoomDesktopBannerTest {

    @Test
    fun siteDesktopMode_persistsPerDomainWithoutLeakingToOtherSites() {
        val store = SiteDesktopMode()
        store.setDomainImmediate("https://www.youtube.com/watch?v=abc", true)

        assertThat(store.isDesktop("https://www.youtube.com/")).isTrue()
        assertThat(store.isDesktop("https://m.youtube.com/watch?v=xyz")).isTrue()
        assertThat(store.isDesktop("https://wikipedia.org/wiki/Kotlin")).isNull()
        assertThat(store.isDesktop("https://google.com")).isNull()

        store.setDomainImmediate("https://www.youtube.com", false)
        assertThat(store.isDesktop("https://www.youtube.com/")).isFalse()
        assertThat(store.isDesktop("https://wikipedia.org/wiki/Kotlin")).isNull()
    }

    @Test
    fun siteZoomStore_keepsZoomPerHostAndOtherSitesAt100Percent() {
        val store = SiteZoomStore()
        store.setPersistedZoomImmediate("https://www.youtube.com/watch?v=1", 67)

        assertThat(store.resolveForUrl("https://www.youtube.com/feed/subscriptions", isIncognito = false))
            .isEqualTo(67)
        assertThat(store.resolveForUrl("https://wikipedia.org", isIncognito = false))
            .isEqualTo(SiteZoomPolicy.DEFAULT_PERCENT)
        assertThat(store.resolveForUrl("https://example.com", isIncognito = false))
            .isEqualTo(SiteZoomPolicy.DEFAULT_PERCENT)
    }

    @Test
    fun zoomBanner_autoDismissesIn10SecondsWithNoCloseButtonAndNoAiTopBanner() {
        assertThat(ZOOM_BANNER_AUTO_DISMISS_MS).isEqualTo(10_000L)

        val source = File("src/main/java/com/jestk/browser/ui/overlays/PageZoomBanner.kt").readText()
        assertThat(source).doesNotContain("AiActionBannerController")
        assertThat(source).doesNotContain("zoom_banner_close")
        assertThat(source).doesNotContain("Icons.Default.Close")
        assertThat(source).doesNotContain("setGlobalDefault(")
    }
}
