package com.navai.browser.desktop

import com.google.common.truth.Truth.assertThat
import com.navai.browser.shared.NavAiPlatform
import org.junit.Test

class DesktopBootstrapTest {

    @Test
    fun `defaultWindowConfig provides sane desktop dimensions`() {
        val cfg = DesktopBootstrap.defaultWindowConfig()
        assertThat(cfg.title).isEqualTo("NavAI Browser")
        assertThat(cfg.widthDp).isEqualTo(1280)
        assertThat(cfg.heightDp).isEqualTo(800)
        assertThat(cfg.minWidthDp).isAtMost(cfg.widthDp)
        assertThat(cfg.minHeightDp).isAtMost(cfg.heightDp)
    }

    @Test
    fun `resolvePlatform and buildStartupBanner use shared core module`() {
        assertThat(DesktopBootstrap.resolvePlatform("Windows 10")).isEqualTo(NavAiPlatform.WINDOWS)
        assertThat(DesktopBootstrap.buildStartupBanner("Windows 11"))
            .isEqualTo("NavAI Browser Core v1.0.0 (windows) | desktop 1280x800")
    }
}
