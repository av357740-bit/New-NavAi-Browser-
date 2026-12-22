package com.jestk.browser.engine.gecko

import com.jestk.browser.engine.core.BrowserExtensionSummary
import org.mozilla.geckoview.ContentBlocking
import java.util.Locale

/** User-selectable Enhanced Tracking Protection levels mapped to GeckoView 153. */
enum class GeckoEtpMode {
    STANDARD,
    STRICT,
    OFF,
}

/** Resolved privacy & blocker settings balancing protection against double-blocking overhead (Q20). */
data class GeckoBlockingPlan(
    val etpLevel: Int,
    val cookieBehavior: Int,
    val safeBrowsingFlags: Int,
    val shouldRunBuiltInAdBlocker: Boolean,
    val shouldAutoPauseForExternalBlocker: Boolean,
)

/**
 * Enhanced Tracking Protection, Safe Browsing, Smart uBlock Origin coexistence (Q20),
 * and CAPTCHA / security-challenge protection rules for GeckoView (Phase 6).
 */
object GeckoPrivacyAndCoexistence {
    const val UBLOCK_ORIGIN_ID = "uBlock0@raymondhill.net"
    private const val ADGUARD_ID = "adguardadblocker@adguard.com"
    private val KNOWN_EXTERNAL_BLOCKERS = setOf(UBLOCK_ORIGIN_ID, ADGUARD_ID)

    private val CHALLENGE_HOSTS = setOf(
        "challenges.cloudflare.com",
        "cloudflarecaptcha.com",
        "arkoselabs.com",
        "arkose.com",
        "hcaptcha.com",
        "recaptcha.net",
    )

    private const val CHALLENGE_PATH_FRAGMENT = "/cdn-cgi/challenge-platform"

    /** True when a dedicated content-blocking extension (e.g. uBlock Origin) is installed & enabled. */
    fun hasActiveExternalBlocker(extensions: List<BrowserExtensionSummary>): Boolean =
        extensions.any { it.enabled && it.id in KNOWN_EXTERNAL_BLOCKERS }

    /** Computes the ETP / SafeBrowsing / built-in blocker plan without double-filtering (Q20). */
    fun computePlan(
        mode: GeckoEtpMode,
        builtInBlockerRequested: Boolean,
        extensions: List<BrowserExtensionSummary>,
    ): GeckoBlockingPlan {
        val externalActive = hasActiveExternalBlocker(extensions)
        val etpLevel = when (mode) {
            GeckoEtpMode.STRICT -> ContentBlocking.EtpLevel.STRICT
            GeckoEtpMode.STANDARD -> ContentBlocking.EtpLevel.DEFAULT
            GeckoEtpMode.OFF -> ContentBlocking.EtpLevel.NONE
        }
        val cookieBehavior = when (mode) {
            GeckoEtpMode.OFF -> ContentBlocking.CookieBehavior.ACCEPT_ALL
            GeckoEtpMode.STANDARD,
            GeckoEtpMode.STRICT,
            -> ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
        }
        return GeckoBlockingPlan(
            etpLevel = etpLevel,
            cookieBehavior = cookieBehavior,
            // SafeBrowsing always stays active to protect against malware/phishing/harmful add-ons.
            safeBrowsingFlags = ContentBlocking.SafeBrowsing.DEFAULT,
            shouldRunBuiltInAdBlocker = builtInBlockerRequested && !externalActive,
            shouldAutoPauseForExternalBlocker = builtInBlockerRequested && externalActive,
        )
    }

    /** Applies the resolved [GeckoBlockingPlan] onto GeckoView [ContentBlocking.Settings]. */
    fun applyPlan(settings: ContentBlocking.Settings, plan: GeckoBlockingPlan) {
        settings.setEnhancedTrackingProtectionLevel(plan.etpLevel)
        settings.setCookieBehavior(plan.cookieBehavior)
        settings.setCookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        settings.setSafeBrowsing(plan.safeBrowsingFlags)
        settings.setQueryParameterStrippingEnabled(plan.etpLevel == ContentBlocking.EtpLevel.STRICT)
        settings.setQueryParameterStrippingPrivateBrowsingEnabled(true)
    }

    /**
     * True when scripts, auto-consent, and ad-blocking must NOT touch [url] so Cloudflare
     * Turnstile / hCaptcha / reCAPTCHA / Arkose challenges never break.
     */
    fun isSecurityChallengeUrl(url: String?): Boolean {
        val lower = url?.trim()?.lowercase(Locale.US).orEmpty()
        if (lower.isEmpty()) return false
        if (lower.contains(CHALLENGE_PATH_FRAGMENT)) return true
        val schemeEnd = lower.indexOf("://")
        if (schemeEnd < 0) return false
        val host = lower.substring(schemeEnd + 3)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
            .substringBefore(':')
        return CHALLENGE_HOSTS.any { suffix -> host == suffix || host.endsWith(".$suffix") }
    }
}
