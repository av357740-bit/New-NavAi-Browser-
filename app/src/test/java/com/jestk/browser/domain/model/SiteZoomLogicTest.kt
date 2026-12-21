package com.jestk.browser.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SiteZoomLogicTest {

    @Test
    fun clamp_respectsMinAndMaxBounds() {
        assertThat(SiteZoomPolicy.clamp(10)).isEqualTo(50)
        assertThat(SiteZoomPolicy.clamp(50)).isEqualTo(50)
        assertThat(SiteZoomPolicy.clamp(125)).isEqualTo(125)
        assertThat(SiteZoomPolicy.clamp(200)).isEqualTo(200)
        assertThat(SiteZoomPolicy.clamp(350)).isEqualTo(200)
    }

    @Test
    fun snapToStep_roundsToClosestFixedStep() {
        assertThat(SiteZoomPolicy.STEPS).containsExactly(50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200).inOrder()
        assertThat(SiteZoomPolicy.snapToStep(66)).isEqualTo(67)
        assertThat(SiteZoomPolicy.snapToStep(70)).isEqualTo(67)
        assertThat(SiteZoomPolicy.snapToStep(73)).isEqualTo(75)
        assertThat(SiteZoomPolicy.snapToStep(103)).isEqualTo(100)
        assertThat(SiteZoomPolicy.snapToStep(118)).isEqualTo(125)
        assertThat(SiteZoomPolicy.snapToStep(190)).isEqualTo(200)
        assertThat(SiteZoomPolicy.snapToStep(10)).isEqualTo(50)
        assertThat(SiteZoomPolicy.snapToStep(999)).isEqualTo(200)
    }

    @Test
    fun combinedCap_limitsPageZoomTimesTextZoomTo200Percent() {
        assertThat(SiteZoomPolicy.capTextZoomForPageZoom(100, 150)).isEqualTo(150)
        assertThat(SiteZoomPolicy.capTextZoomForPageZoom(100, 240)).isEqualTo(200)
        assertThat(SiteZoomPolicy.capTextZoomForPageZoom(150, 180)).isEqualTo(133)
        assertThat(SiteZoomPolicy.capTextZoomForPageZoom(200, 150)).isEqualTo(100)
        assertThat(SiteZoomPolicy.effectiveTextZoom(systemFontScale = 1.3f, userTextZoomPercent = 120, pageZoomPercent = 100))
            .isEqualTo(156)
        assertThat(SiteZoomPolicy.effectiveTextZoom(systemFontScale = 1.5f, userTextZoomPercent = 150, pageZoomPercent = 150))
            .isEqualTo(133)
    }

    @Test
    fun normalizeHost_handlesPunycodePortsCaseAndSkipsNonPersistentTargets() {
        assertThat(SiteZoomPolicy.normalizeHost("HTTPS://Example.COM:8443/path?q=1")).isEqualTo("example.com")
        assertThat(SiteZoomPolicy.normalizeHost("Sub.Domain.Org.")).isEqualTo("sub.domain.org")
        assertThat(SiteZoomPolicy.normalizeHost("https://bücher.example/index.html")).isEqualTo("xn--bcher-kva.example")
        assertThat(SiteZoomPolicy.normalizeHost("https://пример.испытание/test")).isEqualTo("xn--e1afmkfd.xn--80akhbyknj4f")

        assertThat(SiteZoomPolicy.normalizeHost("about:blank")).isNull()
        assertThat(SiteZoomPolicy.normalizeHost("file:///sdcard/page.html")).isNull()
        assertThat(SiteZoomPolicy.normalizeHost("data:text/html,hi")).isNull()
        assertThat(SiteZoomPolicy.normalizeHost("javascript:void(0)")).isNull()
        assertThat(SiteZoomPolicy.normalizeHost("http://192.168.1.10:8080/")).isNull()
        assertThat(SiteZoomPolicy.normalizeHost("http://127.0.0.1/app")).isNull()
        assertThat(SiteZoomPolicy.normalizeHost("http://[::1]:3000/")).isNull()
        assertThat(SiteZoomPolicy.normalizeHost("[2001:db8::1]")).isNull()
        assertThat(SiteZoomPolicy.normalizeHost("")).isNull()
    }

    @Test
    fun resolvePercent_enforcesIncognitoOverPersistedOverDefault() {
        val persisted = mapOf("example.com" to 125)
        val incognito = mapOf("example.com" to 150)

        assertThat(
            SiteZoomPolicy.resolvePercent("https://example.com/a", persisted, incognito, globalDefault = 110, isIncognito = false)
        ).isEqualTo(125)
        assertThat(
            SiteZoomPolicy.resolvePercent("https://example.com/a", persisted, incognito, globalDefault = 110, isIncognito = true)
        ).isEqualTo(150)
        assertThat(
            SiteZoomPolicy.resolvePercent("https://example.com/a", persisted, emptyMap(), globalDefault = 110, isIncognito = true)
        ).isEqualTo(125)
        assertThat(
            SiteZoomPolicy.resolvePercent("https://newsite.org/", persisted, incognito, globalDefault = 110, isIncognito = false)
        ).isEqualTo(110)
        assertThat(
            SiteZoomPolicy.resolvePercent("file:///tmp/a.html", persisted, incognito, globalDefault = 110, isIncognito = false)
        ).isEqualTo(110)
    }

    @Test
    fun toCssZoomFactor_formatsCleanly() {
        assertThat(SiteZoomPolicy.toCssZoomFactor(100)).isEqualTo("1")
        assertThat(SiteZoomPolicy.toCssZoomFactor(200)).isEqualTo("2")
        assertThat(SiteZoomPolicy.toCssZoomFactor(50)).isEqualTo("0.5")
        assertThat(SiteZoomPolicy.toCssZoomFactor(67)).isEqualTo("0.67")
        assertThat(SiteZoomPolicy.toCssZoomFactor(125)).isEqualTo("1.25")
    }

    @Test
    fun shouldForceDesktopViewport_activatesBelow67PercentOrWhenExplicitlyEnabled() {
        assertThat(SiteZoomPolicy.shouldForceDesktopViewport(50, explicitDesktopMode = false)).isTrue()
        assertThat(SiteZoomPolicy.shouldForceDesktopViewport(66, explicitDesktopMode = false)).isTrue()
        assertThat(SiteZoomPolicy.shouldForceDesktopViewport(67, explicitDesktopMode = false)).isFalse()
        assertThat(SiteZoomPolicy.shouldForceDesktopViewport(100, explicitDesktopMode = false)).isFalse()
        assertThat(SiteZoomPolicy.shouldForceDesktopViewport(100, explicitDesktopMode = true)).isTrue()
        assertThat(SiteZoomPolicy.shouldForceDesktopViewport(150, explicitDesktopMode = true)).isTrue()
    }

    @Test
    fun reflowTextZoom_scalesTextAtOrAbove67AndKeepsLegibleBaselineBelow67() {
        assertThat(SiteZoomPolicy.reflowTextZoom(systemFontScale = 1f, userTextZoomPercent = 100, pageZoomPercent = 50))
            .isEqualTo(100)
        assertThat(SiteZoomPolicy.reflowTextZoom(systemFontScale = 1f, userTextZoomPercent = 100, pageZoomPercent = 67))
            .isEqualTo(67)
        assertThat(SiteZoomPolicy.reflowTextZoom(systemFontScale = 1f, userTextZoomPercent = 100, pageZoomPercent = 100))
            .isEqualTo(100)
        assertThat(SiteZoomPolicy.reflowTextZoom(systemFontScale = 1f, userTextZoomPercent = 100, pageZoomPercent = 150))
            .isEqualTo(150)
        assertThat(SiteZoomPolicy.reflowTextZoom(systemFontScale = 1.3f, userTextZoomPercent = 100, pageZoomPercent = 100))
            .isEqualTo(130)
        assertThat(SiteZoomPolicy.reflowTextZoom(systemFontScale = 1.5f, userTextZoomPercent = 120, pageZoomPercent = 200))
            .isEqualTo(200)
        assertThat(SiteZoomPolicy.reflowTextZoom(systemFontScale = 0.5f, userTextZoomPercent = 80, pageZoomPercent = 67))
            .isEqualTo(50)
    }
}
