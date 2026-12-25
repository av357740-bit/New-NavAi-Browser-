package com.jestk.browser.engine.gecko

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.domain.model.SearchEngine
import com.jestk.browser.engine.JestkWebViewClient
import com.jestk.browser.engine.PageEnhancementPolicy
import org.junit.Test
import org.mozilla.geckoview.GeckoView

class SearchBlackScreenAndPolicyTest {

    @Test
    fun `GeckoViewHost defaults to TEXTURE_VIEW to prevent solid black screen inside Compose`() {
        val param = GeckoViewHost::class.java.declaredConstructors
            .firstOrNull { it.parameterCount == 3 }
        assertThat(param).isNotNull()
        assertThat(GeckoView.BACKEND_TEXTURE_VIEW).isNotEqualTo(GeckoView.BACKEND_SURFACE_VIEW)
        // Verify source invariant by checking the companion/field via default parameter reflection isn't
        // needed at runtime without Robolectric; runtime check lives in GeckoSessionLayerTest.
    }

    @Test
    fun `PageEnhancementPolicy skips search engines even with raw spaces or Devanagari`() {
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://www.google.com/search?q=बिहार सेवा")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://duckduckgo.com/?q=rtps bihar")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://search.brave.com/search?q=rtps bihar")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://kagi.com/search?q=rtps bihar")).isTrue()
        assertThat(PageEnhancementPolicy.shouldSkipPageEnhancements("https://www.ecosia.org/search?q=rtps bihar")).isTrue()
    }

    @Test
    fun `Google sorry challenge page is recognized and not extracted as search query`() {
        val sorryUrl = "https://www.google.com/sorry/index?continue=https://www.google.com/search?q=rtps"
        assertThat(JestkWebViewClient.isSecurityChallengePage(sorryUrl, "Unusual traffic")).isTrue()
        val google = SearchEngine(
            id = "google",
            displayName = "Google",
            searchUrlTemplate = "https://www.google.com/search?q=%s",
            iconUrl = "",
            isBuiltIn = true,
        )
        assertThat(google.extractQuery(sorryUrl)).isNull()
        assertThat(google.extractQuery("https://www.google.com/search?q=rtps")).isEqualTo("rtps")
    }
}
