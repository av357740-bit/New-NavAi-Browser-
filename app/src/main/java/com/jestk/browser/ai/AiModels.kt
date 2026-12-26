package com.jestk.browser.ai

/**
 * Real connection and execution state for the optional AI bridge.
 * Driven strictly by the live WebSocket handshake, heartbeat freshness, and active tool execution.
 */
sealed interface AiSessionState {
    data object Disconnected : AiSessionState
    data object Connecting : AiSessionState
    data object ConnectedIdle : AiSessionState
    data object Stale : AiSessionState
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
    NORMAL(delayMs = 240L, typingDelayMs = 20L, tag = "normal"),
    SLOW(delayMs = 550L, typingDelayMs = 35L, tag = "slow");

    companion object {
        fun fromInstruction(text: String?): AiAutomationSpeed? {
            if (text.isNullOrBlank()) return null
            val s = text.lowercase()
            return when {
                s.contains("slow down") || s.contains("धीरे") || s.contains("धीमा") ||
                    s.contains("आराम से") || s.contains("slower") || s.contains("slow") -> SLOW
                s.contains("normal") || s.contains("सामान्य") || s.contains("medium") ||
                    s.contains("smooth") || s.contains("human") || s.contains("natural") ||
                    s.contains("default") -> NORMAL
                s.contains("faster") || s.contains("speed up") || s.contains("fast") ||
                    s.contains("तेज़") || s.contains("तेज") || s.contains("quick") ||
                    s.contains("max speed") -> FAST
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
    val callCount: Long = 0L,
)

enum class AiBridgeErrorKind {
    NONE,
    NO_TOKEN,
    TOKEN_REJECTED,
    TOKEN_REVOKED,
    DEVICE_NOT_PAIRED,
    NETWORK_ERROR,
    PHONE_OFFLINE,
    STALE_CONNECTION,
    UNKNOWN,
}

data class AiBridgeDiagnostics(
    val errorKind: AiBridgeErrorKind = AiBridgeErrorKind.NONE,
    val lastHttpStatus: Int? = null,
    val lastErrorBody: String? = null,
    val lastTestSuccess: Boolean? = null,
    val lastTestSummary: String? = null,
    val reconnectAttempt: Int = 0,
    val updatedAtMs: Long? = null,
)

/** Honest snapshot returned by `get-bridge-health`. */
data class AiBridgeHealthSnapshot(
    val socketState: String,
    val isStale: Boolean,
    val lastFrameAtMs: Long?,
    val lastFrameId: String?,
    val lastRoundTripMs: Long?,
    val framesReceived: Long,
    val framesAnswered: Long,
    val activeConnectorId: String?,
    val uptimeMs: Long,
    val reconnectAttempt: Int,
    val totalReconnects: Long = 0L,
    val totalDrops: Long = 0L,
    val browserAttached: Boolean = false,
    val activeEngine: String = "none",
    val activeTabId: String? = null,
    val tabCount: Int = 0,
    val connectionSeq: Long = 0L,
    val appState: String = AiAppLifecycleState.FOREGROUND.tag,
    val bridgeReachable: Boolean = false,
    val extensionState: String = "standby",
    val readyForTools: Boolean = false,
)

/** Snapshot for the floating pause/resume button and thin elapsed pill. */
data class AiPauseSnapshot(
    val isPaused: Boolean = false,
    val pausedSinceMs: Long? = null,
    val elapsedSeconds: Long = 0L,
    val pendingFrameId: String? = null,
    val autoResumeOnForeground: Boolean = false,
)

/** Viewport-relative coordinates for the active element highlighted by the AI overlay. */
data class AiVisualTarget(
    val centerXFraction: Float,
    val centerYFraction: Float,
    val leftFraction: Float,
    val topFraction: Float,
    val widthFraction: Float,
    val heightFraction: Float,
    val label: String,
    val isVisible: Boolean = true,
    val previewText: String? = null,
)

object AiProtocolConstants {
    const val CONNECTOR_ENDPOINT = "https://navai-browser.av357740.workers.dev"
    const val BRIDGE_WS_URL = "wss://navai-browser.av357740.workers.dev/ws/device"
    const val PING_PATH = "/api/device/ping"
    const val CONNECTORS_PATH = "/api/device/connectors"
    const val CONNECTORS_CREATE_PATH = "/api/device/connectors/create"
    const val CONNECTORS_LIST_PATH = "/api/device/connectors/list"
    const val LIST_TABS_PATH = "/api/v1/browser/list-tabs"
    const val APP_PROTOCOL_VERSION = "1.0.0"

    const val HEARTBEAT_INTERVAL_MS = 18_000L
    const val STALE_AFTER_MS = 65_000L
    const val DISCONNECT_AFTER_STALE_MS = 120_000L
    const val HEALTH_WATCHDOG_INTERVAL_MS = 5_000L
    const val STABLE_CONNECTION_RESET_MS = 10_000L
    const val MAX_RECONNECT_BACKOFF_MS = 30_000L
    const val AUTO_REVOKE_INACTIVE_MS = 30L * 24 * 60 * 60 * 1000L
    const val BACKGROUND_AUTO_PAUSE_MS = 3_000L
    const val MAX_PAUSE_HOLD_MS = 900_000L
    const val RUN_IDLE_GRACE_MS = 15_000L

    /** Bridge accepts only tokens issued in this exact format. */
    val BRIDGE_TOKEN_REGEX = Regex("^navai_(live|cid|code|oat|ort)_[a-z0-9-]+_[a-f0-9]{12,}$")

    fun isValidBridgeToken(token: String?): Boolean =
        !token.isNullOrBlank() && BRIDGE_TOKEN_REGEX.matches(token.trim())
}
