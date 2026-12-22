package com.jestk.browser.engine.gecko

import com.jestk.browser.engine.core.BrowserClearDataFlag
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.StorageController

/**
 * Pure configuration describing how a [GeckoSession] should be isolated for a workspace or
 * private browsing session. Keeps settings logic testable without native Gecko libraries.
 */
data class GeckoSessionIsolationConfig(
    val usePrivateMode: Boolean,
    val contextId: String?,
    val useTrackingProtection: Boolean = true,
    val suspendMediaWhenInactive: Boolean = true,
) {
    /** Converts this config into a [GeckoSessionSettings] instance for GeckoView 153. */
    fun toSettings(): GeckoSessionSettings =
        GeckoSessionSettings.Builder()
            .usePrivateMode(usePrivateMode)
            .apply {
                if (contextId != null) {
                    contextId(contextId)
                }
            }
            .useTrackingProtection(useTrackingProtection)
            .suspendMediaWhenInactive(suspendMediaWhenInactive)
            .build()

    companion object {
        private const val CONTEXT_PREFIX = "navai-ws-"

        /**
         * Builds isolation settings for a tab. Private tabs always get `usePrivateMode = true`
         * and a null `contextId` so GeckoView never mixes them with persistent workspace jars.
         */
        fun forTab(
            workspaceId: String?,
            isIncognito: Boolean,
            useTrackingProtection: Boolean = true,
        ): GeckoSessionIsolationConfig {
            if (isIncognito) {
                return GeckoSessionIsolationConfig(
                    usePrivateMode = true,
                    contextId = null,
                    useTrackingProtection = useTrackingProtection,
                    suspendMediaWhenInactive = true,
                )
            }
            val normalized = normalizeContextId(workspaceId)
            return GeckoSessionIsolationConfig(
                usePrivateMode = false,
                contextId = normalized,
                useTrackingProtection = useTrackingProtection,
                suspendMediaWhenInactive = true,
            )
        }

        /** Normalizes a workspace ID into a deterministic GeckoView `contextId`, or null for default. */
        fun normalizeContextId(workspaceId: String?): String? {
            val cleaned = workspaceId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val safe = cleaned.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            return if (safe.startsWith(CONTEXT_PREFIX)) safe else "$CONTEXT_PREFIX$safe"
        }
    }
}

/**
 * Maps engine-agnostic [BrowserClearDataFlag] buckets to GeckoView [StorageController.ClearFlags]
 * bitmasks for atomic data clearing (Q15).
 */
object GeckoClearFlagsMapper {
    fun toStorageClearFlags(flags: Set<BrowserClearDataFlag>): Long {
        var mask = 0L
        if (BrowserClearDataFlag.COOKIES in flags) {
            mask = mask or StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.AUTH_SESSIONS
        }
        if (BrowserClearDataFlag.CACHE in flags) {
            mask = mask or StorageController.ClearFlags.ALL_CACHES
        }
        if (BrowserClearDataFlag.SITE_STORAGE in flags) {
            mask = mask or StorageController.ClearFlags.DOM_STORAGES
        }
        if (BrowserClearDataFlag.PERMISSIONS in flags) {
            mask = mask or StorageController.ClearFlags.PERMISSIONS
        }
        return mask
    }
}

/** Safe UTF-8 codec for GeckoView [GeckoSession.SessionState] persistence. */
object GeckoSessionStateCodec {
    fun encode(state: GeckoSession.SessionState?): ByteArray? =
        state?.toString()?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)

    fun decode(bytes: ByteArray): GeckoSession.SessionState? {
        if (bytes.isEmpty()) return null
        return runCatching {
            GeckoSession.SessionState.fromString(bytes.toString(Charsets.UTF_8))
        }.getOrNull()
    }
}
