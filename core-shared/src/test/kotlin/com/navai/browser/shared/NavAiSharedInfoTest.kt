package com.navai.browser.shared

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NavAiSharedInfoTest {

    @Test
    fun `fromOsName maps desktop operating systems accurately`() {
        assertThat(NavAiPlatform.fromOsName("Windows 11")).isEqualTo(NavAiPlatform.WINDOWS)
        assertThat(NavAiPlatform.fromOsName("Mac OS X")).isEqualTo(NavAiPlatform.MACOS)
        assertThat(NavAiPlatform.fromOsName("Linux")).isEqualTo(NavAiPlatform.LINUX)
        assertThat(NavAiPlatform.fromOsName(null)).isEqualTo(NavAiPlatform.LINUX)
    }

    @Test
    fun `startupLabel formats app name version and platform id`() {
        assertThat(NavAiSharedInfo.startupLabel(NavAiPlatform.WINDOWS))
            .isEqualTo("NavAI Browser Core v1.0.0 (windows)")
        assertThat(NavAiSharedInfo.startupLabel(NavAiPlatform.ANDROID))
            .isEqualTo("NavAI Browser Core v1.0.0 (android)")
    }
}
