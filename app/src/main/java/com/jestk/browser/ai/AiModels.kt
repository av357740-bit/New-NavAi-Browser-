package com.jestk.browser.ai

/**
 * Real connection and execution state for the optional AI bridge.
 * Driven strictly by the live WebSocket handshake and active tool execution.
 */
sealed interface AiSessionState {
    data object Disconnected : AiSessionState
    data object Connecting : AiSessionState
    data object ConnectedIdle : AiSessionState
    data object Working : AiSessionState
}

enum class AiConnectorLifecycleState(val tag: String) {
    ACTIVE("active"),
    PENDING("pending"),
    REVOKED("revoked");

    companion object {
        fun fromTag(tag: String?): AiConnectorLifecycleState = entries.firstOrNull {
            it.tag.equals(tag, ignoreCase = true)
        } ?: PENDING
    }
}

enum class AiAutomationSpeed(
    val delayMs: Long,
    val typingDelayMs: Long,
    val tag: String,
) {
    FAST(delayMs = 0L, typingDelayMs = 0L, tag = "fast"),
    NORMAL(delayMs = 450L, typingDelayMs = 25L, tag = "normal"),
    SLOW(delayMs = 900L, typingDelayMs = 55L, tag = "slow");

    companion object {
        fun fromInstruction(text: String?): AiAutomationSpeed? {
            if (text.isNullOrBlank()) return null
            val s = text.lowercase()
            return when {
                s.contains("slow down") || s.contains("धीरे") || s.contains("slower") || s.contains("slow") -> SLOW
                s.contains("normal") || s.contains("सामान्य") || s.contains("medium") -> NORMAL
                s.contains("fast") || s.contains("तेज़") || s.contains("quick") || s.contains("max speed") -> FAST
                else -> null
            }
        }
    }
}

data class AiConnectorProfile(
    val id: String,
    val name: String,
    val providerLabel: String,
    val token: String,
    val bridgeConnectorId: String?,
    val state: AiConnectorLifecycleState = AiConnectorLifecycleState.PENDING,
    val lastUsedAtMs: Long? = null,
    val enabled: Boolean = true,
    val isActive: Boolean = false,
)

enum class AiBridgeErrorKind {
    NONE,
    NO_TOKEN,
    TOKEN_REJECTED,
    DEVICE_NOT_PAIRED,
    NETWORK_ERROR,
    PHONE_OFFLINE,
    UNKNOWN,
}

data class AiBridgeDiagnostics(
    val errorKind: AiBridgeErrorKind = AiBridgeErrorKind.NONE,
    val lastHttpStatus: Int? = null,
    val lastErrorBody: String? = null,
    val lastTestSuccess: Boolean? = null,
    val lastTestSummary: String? = null,
    val updatedAtMs: Long? = null,
)

/**
 * Viewport-relative coordinates for the active element highlighted by the AI overlay.
 */
data class AiVisualTarget(
    val centerXFraction: Float,
    val centerYFraction: Float,
    val leftFraction: Float,
    val topFraction: Float,
    val widthFraction: Float,
    val heightFraction: Float,
    val label: String,
    val isVisible: Boolean = true,
)

object AiProtocolConstants {
    const val CONNECTOR_ENDPOINT = "https://navai-browser.av357740.workers.dev"
    const val BRIDGE_WS_URL = "wss://navai-browser.av357740.workers.dev/ws/device"
    const val PING_PATH = "/api/device/ping"
    const val CONNECTORS_PATH = "/api/device/connectors"
    /** The bridge exposes connector creation on its own sub-route. */
    const val CONNECTORS_CREATE_PATH = "/api/device/connectors/create"
    const val LIST_TABS_PATH = "/api/v1/browser/list-tabs"

    /** Bridge accepts only tokens issued in this exact format. */
    val BRIDGE_TOKEN_REGEX = Regex("^navai_(live|cid|code|oat|ort)_[a-z0-9-]+_[a-f0-9]{12,}$")

    fun isValidBridgeToken(token: String?): Boolean =
        !token.isNullOrBlank() && BRIDGE_TOKEN_REGEX.matches(token.trim())
}
