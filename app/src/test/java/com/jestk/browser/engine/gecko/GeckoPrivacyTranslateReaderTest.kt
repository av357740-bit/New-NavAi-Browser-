package com.jestk.browser.engine.gecko

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.core.ExtensionSource
import org.junit.Test
import org.mozilla.geckoview.ContentBlocking

class GeckoPrivacyTranslateReaderTest {

    private fun ext(id: String, enabled: Boolean) = BrowserExtensionSummary(
        id = id,
        name = id,
        version = "1.0",
        source = ExtensionSource.AMO,
        enabled = enabled,
    )

    @Test
    fun computePlan_autoPausesBuiltInBlockerWhenUBlockIsActive() {
        val ublockOn = listOf(ext(GeckoPrivacyAndCoexistence.UBLOCK_ORIGIN_ID, enabled = true))
        val planWithUBlock = GeckoPrivacyAndCoexistence.computePlan(
            mode = GeckoEtpMode.STRICT,
            builtInBlockerRequested = true,
            extensions = ublockOn,
        )
        assertThat(planWithUBlock.shouldRunBuiltInAdBlocker).isFalse()
        assertThat(planWithUBlock.shouldAutoPauseForExternalBlocker).isTrue()
        assertThat(planWithUBlock.etpLevel).isEqualTo(ContentBlocking.EtpLevel.STRICT)
        assertThat(planWithUBlock.safeBrowsingFlags).isEqualTo(ContentBlocking.SafeBrowsing.DEFAULT)
        assertThat(planWithUBlock.cookieBehavior)
            .isEqualTo(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)

        // When uBlock is disabled, built-in blocker resumes automatically.
        val ublockOff = listOf(ext(GeckoPrivacyAndCoexistence.UBLOCK_ORIGIN_ID, enabled = false))
        val planWithoutUBlock = GeckoPrivacyAndCoexistence.computePlan(
            mode = GeckoEtpMode.STANDARD,
            builtInBlockerRequested = true,
            extensions = ublockOff,
        )
        assertThat(planWithoutUBlock.shouldRunBuiltInAdBlocker).isTrue()
        assertThat(planWithoutUBlock.shouldAutoPauseForExternalBlocker).isFalse()
        assertThat(planWithoutUBlock.etpLevel).isEqualTo(ContentBlocking.EtpLevel.DEFAULT)

        // Even with ETP OFF, SafeBrowsing remains enabled.
        val offPlan = GeckoPrivacyAndCoexistence.computePlan(
            mode = GeckoEtpMode.OFF,
            builtInBlockerRequested = false,
            extensions = emptyList(),
        )
        assertThat(offPlan.etpLevel).isEqualTo(ContentBlocking.EtpLevel.NONE)
        assertThat(offPlan.cookieBehavior).isEqualTo(ContentBlocking.CookieBehavior.ACCEPT_ALL)
        assertThat(offPlan.safeBrowsingFlags).isEqualTo(ContentBlocking.SafeBrowsing.DEFAULT)
    }

    @Test
    fun challengeGuard_andReaderEligibility_protectAntiBotAndInternalPages() {
        assertThat(GeckoPrivacyAndCoexistence.isSecurityChallengeUrl("https://challenges.cloudflare.com/turnstile")).isTrue()
        assertThat(GeckoPrivacyAndCoexistence.isSecurityChallengeUrl("https://sub.hcaptcha.com/verify")).isTrue()
        assertThat(GeckoPrivacyAndCoexistence.isSecurityChallengeUrl("https://example.com/cdn-cgi/challenge-platform/foo")).isTrue()
        assertThat(GeckoPrivacyAndCoexistence.isSecurityChallengeUrl("https://en.wikipedia.org/wiki/Kotlin")).isFalse()

        assertThat(GeckoTranslateAndReader.shouldAllowReaderMode("https://en.wikipedia.org/wiki/Kotlin")).isTrue()
        assertThat(GeckoTranslateAndReader.shouldAllowReaderMode("https://challenges.cloudflare.com/turnstile")).isFalse()
        assertThat(GeckoTranslateAndReader.shouldAllowReaderMode("moz-extension://abc/popup.html")).isFalse()
        assertThat(GeckoTranslateAndReader.shouldAllowReaderMode("about:blank")).isFalse()
    }
}
