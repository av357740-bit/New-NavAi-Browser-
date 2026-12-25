package com.navai.browser.desktop

import com.navai.browser.shared.NavAiPlatform
import com.navai.browser.shared.NavAiSharedInfo

/** Default window geometry for the upcoming Compose Multiplatform Desktop shell (W-PR #3). */
data class DesktopWindowConfig(
    val title: String = NavAiSharedInfo.APP_NAME,
    val widthDp: Int = 1280,
    val heightDp: Int = 800,
    val minWidthDp: Int = 800,
    val minHeightDp: Int = 600,
)

/** Pure JVM desktop bootstrap helpers verified before adding Compose/jpackage in W-PR #3..#8. */
object DesktopBootstrap {
    fun defaultWindowConfig(): DesktopWindowConfig = DesktopWindowConfig()

    fun resolvePlatform(osName: String? = System.getProperty("os.name")): NavAiPlatform =
        NavAiPlatform.fromOsName(osName)

    fun buildStartupBanner(osName: String? = System.getProperty("os.name")): String {
        val platform = resolvePlatform(osName)
        val config = defaultWindowConfig()
        return "${NavAiSharedInfo.startupLabel(platform)} | desktop ${config.widthDp}x${config.heightDp}"
    }
}
