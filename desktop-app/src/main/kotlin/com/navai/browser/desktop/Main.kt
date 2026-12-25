package com.navai.browser.desktop

/** JVM desktop entrypoint prepared for future Windows `.exe` packaging via `jpackage` (W-PR #8). */
fun main() {
    println(DesktopBootstrap.buildStartupBanner())
}
