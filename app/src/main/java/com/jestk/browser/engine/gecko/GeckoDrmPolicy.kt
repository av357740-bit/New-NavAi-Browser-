package com.jestk.browser.engine.gecko

/** Reported Widevine DRM security capability level (Q17). */
enum class WidevineLevel {
    L1_HD,
    L3_SD,
    UNAVAILABLE,
}

/**
 * Pure Widevine DRM helper for GeckoView (Q17: Netflix/Hotstar/Spotify).
 *
 * Ensures protected media access always requires explicit user consent in private tabs and
 * maps raw MediaDrm security level strings without touching paid SDKs.
 */
object GeckoDrmPolicy {
    fun parseWidevineLevel(securityLevel: String?): WidevineLevel = when (securityLevel?.trim()?.uppercase()) {
        "L1" -> WidevineLevel.L1_HD
        "L3" -> WidevineLevel.L3_SD
        else -> WidevineLevel.UNAVAILABLE
    }

    /** True only when origin is HTTPS and not silently auto-granted in private browsing. */
    fun canPromptDrm(origin: String?, isPrivateMode: Boolean, allowDrmInPrivate: Boolean = false): Boolean {
        val lower = origin?.trim()?.lowercase().orEmpty()
        if (!lower.startsWith("https://")) return false
        return !isPrivateMode || allowDrmInPrivate
    }
}
