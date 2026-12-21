// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PageEnhancementPolicyTest {

    @Test
    fun shouldSkipPageEnhancements_skipsAllSixSearchEngines() {
        val searchUrls = listOf(
            "https://www.google.com/search?q=navai",
            "https://www.google.co.in/search?q=news",
            "https://duckduckgo.com/?q=privacy",
            "https://search.brave.com/search?q=browser",
            "https://kagi.com/search?q=docs",
            "https://www.ecosia.org/search?q=trees",
            "https://www.startpage.com/sp/search",
        )
        searchUrls.forEach { url ->
            assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements(url)).isTrue()
        }
    }

    @Test
    fun shouldSkipPageEnhancements_skipsChallengeHostsPathsAndTitles() {
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://challenges.cloudflare.com/turnstile")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://hcaptcha.com/captcha")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://client-api.arkoselabs.com/fc/gc/")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://www.recaptcha.net/recaptcha/api2/anchor")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://shop.example/cdn-cgi/challenge-platform/h/b/")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://shop.example/login/recaptcha/v3")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://shop.example/", "Just a moment...")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("about:blank")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("")).isTrue()
    }

    @Test
    fun shouldSkipPageEnhancements_allowsNormalWebPages() {
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://example.com/article", "Article")).isFalse()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://shop.example/", "Shop")).isFalse()
    }

    @Test
    fun buildViewportControlScript_forces1024pxDesktopViewportWithoutForbiddenPatterns() {
        val forceJs = PageEnhancementPolicy.buildViewportControlScript(forceDesktop = true)
        assertThat(forceJs).contains("var targetW = 1024;")
        assertThat(forceJs).contains("var force = true;")
        assertThat(forceJs).contains("window.top !== window")
        assertThat(forceJs).contains("window.screen")
        assertThat(forceJs).contains("screen.orientation.angle")
        assertThat(forceJs).contains("querySelectorAll")
        assertThat(forceJs).contains("minimum-scale=0.1")
        assertThat(forceJs).contains("orientationchange")
        assertThat(forceJs).contains("accounts.google.com")
        assertThat(forceJs).contains("arkose.com")
        assertThat(forceJs).doesNotContain("window.innerWidth")
        assertThat(forceJs).doesNotContain("window.__")
        assertThat(forceJs).doesNotContain("matchMedia")
        assertThat(forceJs).doesNotContain("setProperty(\"zoom\"")
        assertThat(forceJs).doesNotContain("setProperty('zoom'")
        assertThat(forceJs).contains("duckduckgo.com")
        assertThat(forceJs).contains("challenges.cloudflare.com")

        val restoreJs = PageEnhancementPolicy.buildViewportControlScript(forceDesktop = false)
        assertThat(restoreJs).contains("var force = false;")
        assertThat(restoreJs).contains("state.contents")
        assertThat(restoreJs).contains("removeChild(")
    }

    @Test
    fun shouldSkipViewportOverride_skipsExemptLoginAndBankingDomains() {
        assertThat(PageEnhancementPolicy.shouldSkipViewportOverride("https://accounts.google.com/signin")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipViewportOverride("https://myaccount.google.com/security")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipViewportOverride("https://www.hdfcbank.com/")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipViewportOverride("https://myaadhaar.uidai.gov.in/")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipViewportOverride("https://paytm.com/")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipViewportOverride("https://example.com/article")).isFalse()
    }

    @Test
    fun buildDocumentStartViewportScript_usesThreshold67AndSkipsCssZoom() {
        val js = PageEnhancementPolicy.buildDocumentStartViewportScript(
            hostZoomMap = mapOf("Example.COM" to 50),
            defaultZoomPercent = 100,
            forceDesktopUa = false,
        )
        assertThat(js).contains("\"example.com\":50")
        assertThat(js).contains("var threshold = 67;")
        assertThat(js).contains("var targetW = 1024;")
        assertThat(js).contains("var forceUa = false;")
        assertThat(js).contains("pct < threshold")
        assertThat(js).doesNotContain("setProperty(\"zoom\"")
        assertThat(js).doesNotContain("setProperty('zoom'")
        assertThat(js).doesNotContain("window.__")
        assertThat(js).doesNotContain("matchMedia")
    }
}
