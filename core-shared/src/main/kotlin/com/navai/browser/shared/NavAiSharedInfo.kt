package com.navai.browser.shared

/** Target platforms supported by the shared NavAI Browser core. */
enum class NavAiPlatform(val id: String) {
    ANDROID("android"),
    WINDOWS("windows"),
    LINUX("linux"),
    MACOS("macos"),
    ;

    companion object {
        /** Resolves the current JVM host platform name safely without Android imports. */
        fun fromOsName(osName: String?): NavAiPlatform {
            val normalized = osName?.trim()?.lowercase().orEmpty()
            return when {
                normalized.contains("win") -> WINDOWS
                normalized.contains("mac") || normalized.contains("darwin") -> MACOS
                else -> LINUX
            }
        }
    }
}

/** Shared cross-platform identity and module metadata for Android and future Windows `.exe`. */
object NavAiSharedInfo {
    const val APP_NAME: String = "NavAI Browser"
    const val SHARED_CORE_VERSION: String = "1.0.0"

    /** Formats a clean startup label shared across mobile and desktop entrypoints. */
    fun startupLabel(platform: NavAiPlatform): String =
        "$APP_NAME Core v$SHARED_CORE_VERSION (${platform.id})"
}
