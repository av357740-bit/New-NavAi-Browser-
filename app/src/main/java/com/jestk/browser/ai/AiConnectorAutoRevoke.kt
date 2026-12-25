package com.jestk.browser.ai

/**
 * Pure Kotlin helpers for persistent AI connector lifetime and 30-day inactivity auto-revoke.
 *
 * Connected AI profiles stay connected indefinitely until manually revoked OR until they have
 * zero activity for [AiProtocolConstants.AUTO_REVOKE_INACTIVE_MS] (30 days). Revoked profiles
 * have their token wiped so they can never reconnect without fresh user authorization.
 */
internal object AiConnectorAutoRevoke {

    /** Returns true when a usable connector has been idle for at least [maxInactiveMs]. */
    fun isInactiveExpired(
        profile: AiConnectorProfile,
        nowMs: Long,
        maxInactiveMs: Long = AiProtocolConstants.AUTO_REVOKE_INACTIVE_MS,
    ): Boolean {
        if (profile.state == AiConnectorLifecycleState.REVOKED) return false
        val lastUsed = profile.lastUsedAtMs ?: return false
        return lastUsed > 0L && (nowMs - lastUsed) >= maxInactiveMs
    }

    /** Returns all non-revoked profiles whose inactivity window has elapsed. */
    fun findExpired(
        list: List<AiConnectorProfile>,
        nowMs: Long,
        maxInactiveMs: Long = AiProtocolConstants.AUTO_REVOKE_INACTIVE_MS,
    ): List<AiConnectorProfile> = list.filter { isInactiveExpired(it, nowMs, maxInactiveMs) }

    /** Permanently revokes every profile whose id is in [targetIds], wiping its stored token. */
    fun applyPermanentRevoke(
        list: List<AiConnectorProfile>,
        targetIds: Set<String>,
    ): List<AiConnectorProfile> {
        if (targetIds.isEmpty()) return list
        return list.map { item ->
            if (item.id in targetIds) {
                item.copy(
                    token = "",
                    state = AiConnectorLifecycleState.REVOKED,
                    enabled = false,
                    isActive = false,
                )
            } else {
                item
            }
        }
    }

    /**
     * Stamps `lastUsedAtMs = nowMs` on legacy active connectors missing a timestamp so their
     * 30-day inactivity clock starts cleanly without prematurely revoking them.
     */
    fun stampMissingLastUsed(
        list: List<AiConnectorProfile>,
        nowMs: Long,
    ): Pair<List<AiConnectorProfile>, Boolean> {
        var changed = false
        val updated = list.map { item ->
            if (item.state != AiConnectorLifecycleState.REVOKED && (item.lastUsedAtMs == null || item.lastUsedAtMs <= 0L)) {
                changed = true
                item.copy(lastUsedAtMs = nowMs)
            } else {
                item
            }
        }
        return updated to changed
    }
}
