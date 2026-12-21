// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.data.local.entity.SiteDesktopModeEntity
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.domain.model.WebPrefs
import com.jestk.browser.domain.model.Workspace
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for Phase 3 desktop/mobile policy:
 * - 4-layer precedence truth table (`exempt > page > site > workspace > default`)
 * - In-memory page override lifecycle & tab isolation
 * - PSL registrable-domain matching (`co.uk` / `co.in` never collapse to bare public suffix)
 * - Exemption list (`accounts.google.com`, YouTube sign-in, banking/UPI/UIDAI, remote config)
 * - Pre-redirect mobile/desktop pair detection
 */
class DesktopModePolicyTest {

    @Before
    fun setUp() {
        PageDesktopOverrides.clearAll()
        SiteDesktopMode.shared.update(emptyList())
        DesktopModeExemptions.setRemoteExemptions(emptySet())
    }

    @After
    fun tearDown() {
        PageDesktopOverrides.clearAll()
        SiteDesktopMode.shared.update(emptyList())
        DesktopModeExemptions.setRemoteExemptions(emptySet())
    }

    @Test
    fun precedenceTruthTable_matchesExactOrder() {
        // Exempt always wins -> false
        assertThat(resolveDesktopMode(pageOverride = true, siteRule = true, workspaceDesktop = true, appDefault = true, isExempt = true)).isFalse()
        // Page beats site, workspace, and default in BOTH directions
        assertThat(resolveDesktopMode(pageOverride = false, siteRule = true, workspaceDesktop = true, appDefault = true)).isFalse()
        assertThat(resolveDesktopMode(pageOverride = true, siteRule = false, workspaceDesktop = false, appDefault = false)).isTrue()
        // Site beats workspace and default
        assertThat(resolveDesktopMode(pageOverride = null, siteRule = false, workspaceDesktop = true, appDefault = true)).isFalse()
        assertThat(resolveDesktopMode(pageOverride = null, siteRule = true, workspaceDesktop = false, appDefault = false)).isTrue()
        // Workspace beats app default
        assertThat(resolveDesktopMode(pageOverride = null, siteRule = null, workspaceDesktop = true, appDefault = false)).isTrue()
        assertThat(resolveDesktopMode(pageOverride = null, siteRule = null, workspaceDesktop = false, appDefault = true)).isFalse()
        // App default fallback
        assertThat(resolveDesktopMode(pageOverride = null, siteRule = null, workspaceDesktop = null, appDefault = true)).isTrue()
        assertThat(resolveDesktopMode(pageOverride = null, siteRule = null, workspaceDesktop = null, appDefault = false)).isFalse()
    }

    @Test
    fun workspaceToggleNeverBlocksPageChoiceInEitherDirection() {
        val url = "https://example.org/article"
        val tab = Tab(id = "t1", url = url, workspaceId = Workspace.DEFAULT_WORK_ID)
        val wsOn = listOf(Workspace.DEFAULT_WORK.copy(webPrefs = WebPrefs(desktopUa = true)))
        val wsOff = listOf(Workspace.DEFAULT_WORK.copy(webPrefs = WebPrefs(desktopUa = false)))

        // Workspace ON, no page choice -> desktop
        assertThat(webPrefsFor(tab, wsOn, Workspace.DEFAULT_WORK_ID).desktopUa).isTrue()
        // Workspace ON, page forced OFF -> mobile
        PageDesktopOverrides.set("t1", url, false)
        assertThat(webPrefsFor(tab, wsOn, Workspace.DEFAULT_WORK_ID).desktopUa).isFalse()

        // Workspace OFF, page forced ON -> desktop
        PageDesktopOverrides.set("t1", url, true)
        assertThat(webPrefsFor(tab, wsOff, Workspace.DEFAULT_WORK_ID).desktopUa).isTrue()
    }

    @Test
    fun pageOverridesArePerTabAndClearOnNavigation() {
        PageDesktopOverrides.set("t1", "https://example.com/a/#top", true)
        // Same page (trailing slash/fragment normalized) hits
        assertThat(PageDesktopOverrides.get("t1", "https://example.com/a")).isTrue()
        // Another tab is isolated
        assertThat(PageDesktopOverrides.get("t2", "https://example.com/a")).isNull()
        // Another page in same tab misses
        assertThat(PageDesktopOverrides.get("t1", "https://example.com/b")).isNull()
        // Navigating clears entry
        PageDesktopOverrides.clearIfNavigated("t1", "https://example.com/b")
        assertThat(PageDesktopOverrides.get("t1", "https://example.com/a")).isNull()
    }

    @Test
    fun siteDesktopModeUsesPslNotDotTrimming() {
        val store = SiteDesktopMode()
        store.update(
            listOf(
                SiteDesktopModeEntity("bbc.co.uk", true),
                SiteDesktopModeEntity("times.co.in", true),
                SiteDesktopModeEntity("co.uk", false),
            ),
        )
        assertThat(store.isDesktop("https://m.bbc.co.uk/news")).isTrue()
        assertThat(store.isDesktop("https://news.times.co.in/article")).isTrue()
        // Unrelated .co.uk site must resolve its own registrable domain, not bare co.uk.
        assertThat(normalizeRegistrableDomain("https://sub.other.co.uk/page")).isEqualTo("other.co.uk")
        assertThat(store.isDesktop("https://sub.other.co.uk/page")).isNull()
    }

    @Test
    fun exemptionsBlockGoogleSignInAndSensitiveDomains() {
        assertThat(DesktopModeExemptions.isExempt("https://accounts.google.com/signin")).isTrue()
        assertThat(DesktopModeExemptions.isExempt("https://myaccount.google.com/security")).isTrue()
        assertThat(DesktopModeExemptions.isExempt("https://www.youtube.com/signin?next=/")).isTrue()
        assertThat(DesktopModeExemptions.isExempt("https://m.youtube.com/ServiceLogin")).isTrue()
        assertThat(DesktopModeExemptions.isExempt("https://retail.onlinesbi.sbi/")).isTrue()
        assertThat(DesktopModeExemptions.isExempt("https://www.hdfcbank.com/")).isTrue()
        assertThat(DesktopModeExemptions.isExempt("https://paytm.com/")).isTrue()
        assertThat(DesktopModeExemptions.isExempt("https://myaadhaar.uidai.gov.in/")).isTrue()
        assertThat(DesktopModeExemptions.isExempt("https://www.barclays.co.uk/")).isTrue()

        // Normal sites stay eligible
        assertThat(DesktopModeExemptions.isExempt("https://example.com/")).isFalse()
        assertThat(DesktopModeExemptions.isExempt("https://www.bbc.co.uk/news")).isFalse()
        assertThat(DesktopModeExemptions.isExempt("https://www.youtube.com/watch?v=abc")).isFalse()

        // Remote exemption hook works by registrable domain
        DesktopModeExemptions.setRemoteExemptions(setOf("https://auth.example.co.in/login"))
        assertThat(DesktopModeExemptions.isExempt("https://www.example.co.in/profile")).isTrue()
    }

    @Test
    fun exemptSiteOverridesEvenPageChoiceAndSiteRule() {
        val url = "https://accounts.google.com/signin"
        SiteDesktopMode.shared.update(listOf(SiteDesktopModeEntity("accounts.google.com", true)))
        PageDesktopOverrides.set("t1", url, true)
        val tab = Tab(id = "t1", url = url, workspaceId = Workspace.DEFAULT_WORK_ID)
        val work = listOf(Workspace.DEFAULT_WORK.copy(webPrefs = WebPrefs(desktopUa = true)))

        assertThat(webPrefsFor(tab, work, Workspace.DEFAULT_WORK_ID).desktopUa).isFalse()
    }

    @Test
    fun mobileRedirectPairPreservesPreRedirectUrlOnlyOnSameSiteVariant() {
        assertThat(isMobileRedirectPair("https://example.com/news", "https://m.example.com/news")).isTrue()
        assertThat(isMobileRedirectPair("https://www.example.com/news", "https://mobile.example.com/news")).isTrue()
        assertThat(isMobileRedirectPair("https://m.example.com/news", "https://example.com/news")).isTrue()
        assertThat(isMobileRedirectPair("https://example.com/news", "https://other.com/news")).isFalse()
        assertThat(isMobileRedirectPair("https://example.com/news", "https://example.com/other")).isFalse()
    }

    @Test
    fun pageKeyNormalizesSchemeAndWwwPrefix() {
        val httpKey = PageDesktopOverrides.pageKey("http://example.com/news")
        val httpsWwwKey = PageDesktopOverrides.pageKey("https://www.example.com/news/")
        val fragmentKey = PageDesktopOverrides.pageKey("https://example.com/news#top")

        assertThat(httpKey).isEqualTo("example.com/news")
        assertThat(httpsWwwKey).isEqualTo(httpKey)
        assertThat(fragmentKey).isEqualTo(httpKey)

        PageDesktopOverrides.set("t-norm", "http://example.com/news", true)
        assertThat(PageDesktopOverrides.get("t-norm", "https://www.example.com/news/")).isTrue()
        PageDesktopOverrides.clearIfNavigated("t-norm", "https://www.example.com/news#section")
        assertThat(PageDesktopOverrides.get("t-norm", "https://example.com/news")).isTrue()
    }
}
