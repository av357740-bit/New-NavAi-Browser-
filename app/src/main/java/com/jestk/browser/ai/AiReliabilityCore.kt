package com.jestk.browser.ai

import org.json.JSONObject
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Explicit app lifecycle state reported to connected AIs so minimized != closed and screen_off == unavailable. */
enum class AiAppLifecycleState(val tag: String) {
    FOREGROUND("foreground"),
    MINIMIZED("minimized"),
    SCREEN_OFF("screen_off"),
    CLOSING("closing"),
    CLOSED("closed"),
}

/** 4-layer health breakdown eliminating misleading "online: true while browser detached" reports. */
data class AiLayeredHealth(
    val bridgeReachable: Boolean,
    val webSocketState: String,
    val extensionState: String,
    val browserUiAttached: Boolean,
    val appState: AiAppLifecycleState,
    val readyForTools: Boolean,
)

/** Per-tool timeout, safe-retry, and error-classification policy. */
data class AiToolPolicy(
    val timeoutMs: Long,
    val idempotentReadOnly: Boolean,
    val maxTransientRetries: Int,
    val requiresPageDom: Boolean,
    val supportsGeckoView: Boolean,
)

/** Rolling per-tool execution counters. */
data class AiToolStatsSnapshot(
    val toolName: String,
    val calls: Long,
    val successes: Long,
    val failures: Long,
    val avgLatencyMs: Long,
)

/**
 * Pure Kotlin reliability core powering:
 * - Standardized error codes & endpoint classification (`/api/mcp` vs REST base URL)
 * - Bounded idempotency cache (prevents duplicate execution after retries)
 * - Per-tool timeout & safe retry policies
 * - Bounded P50/P95/P99 latency ring buffer & per-tool metrics (zero unbounded memory growth)
 * - Connection sequence IDs & correlation IDs
 */
object AiReliabilityCore {

    const val MCP_ENDPOINT_PATH = "/api/mcp"
    const val MAX_IDEMPOTENCY_ENTRIES = 256
    const val IDEMPOTENCY_TTL_MS = 60_000L
    const val MAX_LATENCY_SAMPLES = 512

    // Standardized error codes across all 38 tools.
    const val ERR_DEVICE_OFFLINE = "device_offline"
    const val ERR_APP_CLOSED = "app_closed"
    const val ERR_BROWSER_UI_DETACHED = "browser_ui_detached"
    const val ERR_TAB_MISSING = "tab_missing"
    const val ERR_GECKO_BRIDGE_UNAVAILABLE = "gecko_bridge_unavailable"
    const val ERR_UNSUPPORTED_ON_ENGINE = "unsupported_on_engine"
    const val ERR_UNSUPPORTED_TOOL = "unsupported_tool"
    const val ERR_INVALID_ARGUMENTS = "invalid_arguments"
    const val ERR_SELECTOR_NOT_FOUND = "selector_not_found"
    const val ERR_NEEDS_HUMAN = "needs_human"
    const val ERR_BLOCKED_SENSITIVE = "blocked_sensitive_domain"
    const val ERR_TIMEOUT_PAUSED = "timeout_paused"
    const val ERR_DUPLICATE_IN_PROGRESS = "duplicate_in_progress"
    const val ERR_TOOL_ERROR = "tool_error"

    private val connectionSeq = AtomicLong(0L)
    private val correlationSeq = AtomicLong(0L)
    private val bootId: String = java.util.UUID.randomUUID().toString().replace("-", "").take(6)
    private val duplicateBlockedCount = AtomicLong(0L)
    private val droppedRequestsCount = AtomicLong(0L)

    @Volatile
    private var appLifecycleState: AiAppLifecycleState = AiAppLifecycleState.FOREGROUND

    private val readOnlyTools: Set<String> = setOf(
        "list-tabs",
        "inspect-screen",
        "read-viewport",
        "read-full-page",
        "extract-table",
        "extract-cards",
        "extract-links-and-media",
        "read-pdf-or-canvas",
        "get-page-diff",
        "get-clock-and-locale",
        "get-bridge-health",
    )

    private val geckoSupportedTools: Set<String> = setOf(
        "open-url",
        "browser-back-forward",
        "reload-page",
        "list-tabs",
        "open-tab",
        "switch-tab",
        "close-tab",
        "close-duplicate-tabs",
        "inspect-screen",
        "read-viewport",
        "read-full-page",
        "extract-table",
        "extract-cards",
        "extract-links-and-media",
        "read-pdf-or-canvas",
        "get-page-diff",
        "scroll-page",
        "scroll-to-element",
        "click-target",
        "type-text",
        "fill-form-steps",
        "select-option",
        "set-date-or-slider",
        "press-key",
        "wait-for-condition",
        "control-media",
        "find-in-page",
        "get-clock-and-locale",
        "get-bridge-health",
        "request-human-step",
        "execute-step-plan",
        "clear-highlights",
        "ui-new-tab",
        "ui-open-search",
        "ui-press-back",
        "ui-focus-address",
        "ui-open-menu",
        "page-zoom",
    )

    private val domRequiredTools: Set<String> = setOf(
        "inspect-screen", "read-viewport", "read-full-page", "extract-table",
        "extract-cards", "extract-links-and-media", "read-pdf-or-canvas", "get-page-diff",
        "scroll-page", "scroll-to-element", "click-target", "type-text",
        "fill-form-steps", "select-option", "set-date-or-slider", "press-key",
        "wait-for-condition", "control-media",
    )

    private data class CachedEntry(val responseJson: String, val storedAtMs: Long, val inProgress: Boolean)

    private val idempotencyMap: MutableMap<String, CachedEntry> = Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedEntry>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean =
                size > MAX_IDEMPOTENCY_ENTRIES
        },
    )

    private val latencySamples = ArrayDeque<Long>(MAX_LATENCY_SAMPLES)
    private val latencyLock = Any()

    private class MutableToolStats {
        val calls = AtomicLong(0L)
        val successes = AtomicLong(0L)
        val failures = AtomicLong(0L)
        val totalLatencyMs = AtomicLong(0L)
    }

    private val perToolStats = ConcurrentHashMap<String, MutableToolStats>()

    /** Returns the copy-ready endpoint URL matching how the connector's AI provider connects. */
    fun endpointUrlFor(providerLabel: String?, connectorName: String? = null): String {
        val hint = "${providerLabel.orEmpty()} ${connectorName.orEmpty()}".lowercase(Locale.ROOT)
        val isMcpClient = hint.contains("chatgpt") ||
            hint.contains("openai") ||
            hint.contains("open ai") ||
            hint.contains("gpt") ||
            hint.contains("claude") ||
            hint.contains("mcp")
        val isRestApiClient = hint.contains("sarvam") && !hint.contains("mcp")
        return if (isMcpClient && !isRestApiClient) {
            AiProtocolConstants.CONNECTOR_ENDPOINT + MCP_ENDPOINT_PATH
        } else {
            AiProtocolConstants.CONNECTOR_ENDPOINT
        }
    }

    fun isMcpEndpoint(url: String): Boolean = url.endsWith(MCP_ENDPOINT_PATH)

    fun nextConnectionSeq(): Long = connectionSeq.incrementAndGet()
    fun currentConnectionSeq(): Long = connectionSeq.get()
    fun nextCorrelationId(): String = "corr-$bootId-${correlationSeq.incrementAndGet()}"

    fun setAppLifecycleState(state: AiAppLifecycleState) {
        appLifecycleState = state
    }

    fun appLifecycleState(): AiAppLifecycleState = appLifecycleState

    fun isScreenOn(): Boolean = appLifecycleState != AiAppLifecycleState.SCREEN_OFF

    fun policyFor(toolName: String, baseTimeoutMs: Long = 15_000L): AiToolPolicy {
        val key = AiToolRegistry.lookup(toolName)?.name ?: AiToolRegistry.normalizeToolName(toolName)
        val isReadOnly = key in readOnlyTools
        return AiToolPolicy(
            timeoutMs = baseTimeoutMs,
            idempotentReadOnly = isReadOnly,
            maxTransientRetries = if (isReadOnly) 1 else 0,
            requiresPageDom = key in domRequiredTools,
            supportsGeckoView = key in geckoSupportedTools,
        )
    }

    /**
     * Checks idempotency before executing a callId.
     * Returns `null` if safe to execute (and reserves it as in-progress),
     * or returns the cached JSON response / in-progress marker for duplicates.
     */
    fun reserveOrGetCached(callId: String?, nowMs: Long = System.currentTimeMillis()): String? {
        val key = callId?.trim().orEmpty()
        if (key.isEmpty()) return null
        synchronized(idempotencyMap) {
            val existing = idempotencyMap[key]
            if (existing != null && (nowMs - existing.storedAtMs) < IDEMPOTENCY_TTL_MS) {
                duplicateBlockedCount.incrementAndGet()
                return if (existing.inProgress) "__IN_PROGRESS__" else existing.responseJson
            }
            idempotencyMap[key] = CachedEntry("", nowMs, inProgress = true)
            return null
        }
    }

    fun completeCached(callId: String?, responseJson: String, nowMs: Long = System.currentTimeMillis()) {
        val key = callId?.trim().orEmpty()
        if (key.isEmpty()) return
        synchronized(idempotencyMap) {
            idempotencyMap[key] = CachedEntry(responseJson, nowMs, inProgress = false)
        }
    }

    fun releaseInProgress(callId: String?) {
        val key = callId?.trim().orEmpty()
        if (key.isEmpty()) return
        synchronized(idempotencyMap) {
            if (idempotencyMap[key]?.inProgress == true) idempotencyMap.remove(key)
        }
    }

    fun recordToolOutcome(toolName: String, success: Boolean, latencyMs: Long) {
        val safeLatency = latencyMs.coerceAtLeast(0L)
        val stats = perToolStats.computeIfAbsent(toolName) { MutableToolStats() }
        stats.calls.incrementAndGet()
        if (success) stats.successes.incrementAndGet() else stats.failures.incrementAndGet()
        stats.totalLatencyMs.addAndGet(safeLatency)
        synchronized(latencyLock) {
            if (latencySamples.size >= MAX_LATENCY_SAMPLES) latencySamples.removeFirst()
            latencySamples.addLast(safeLatency)
        }
    }

    fun recordDroppedRequest() {
        droppedRequestsCount.incrementAndGet()
    }

    fun duplicateBlocked(): Long = duplicateBlockedCount.get()
    fun droppedRequests(): Long = droppedRequestsCount.get()

    fun latencyPercentiles(): Triple<Long, Long, Long> {
        val sorted = synchronized(latencyLock) {
            if (latencySamples.isEmpty()) return Triple(0L, 0L, 0L)
            latencySamples.sorted()
        }
        fun pct(p: Double): Long {
            val idx = ((sorted.size - 1) * p).toInt().coerceIn(0, sorted.lastIndex)
            return sorted[idx]
        }
        return Triple(pct(0.50), pct(0.95), pct(0.99))
    }

    fun latencySampleCount(): Int = synchronized(latencyLock) { latencySamples.size }

    fun toolStatsSnapshot(): List<AiToolStatsSnapshot> = perToolStats.entries
        .sortedBy { it.key }
        .map { (name, s) ->
            val calls = s.calls.get()
            AiToolStatsSnapshot(
                toolName = name,
                calls = calls,
                successes = s.successes.get(),
                failures = s.failures.get(),
                avgLatencyMs = if (calls > 0L) s.totalLatencyMs.get() / calls else 0L,
            )
        }

    fun buildLayeredHealth(
        bridgeReachable: Boolean,
        webSocketState: String,
        extensionConnected: Boolean,
        browserUiAttached: Boolean,
        engineName: String,
    ): AiLayeredHealth {
        val app = appLifecycleState
        val extState = when {
            engineName == "webview" -> "not_required"
            extensionConnected -> "connected"
            else -> "standby"
        }
        val wsUp = webSocketState == "connected"
        val ready = wsUp && browserUiAttached &&
            app != AiAppLifecycleState.SCREEN_OFF &&
            app != AiAppLifecycleState.CLOSING &&
            app != AiAppLifecycleState.CLOSED
        return AiLayeredHealth(
            bridgeReachable = bridgeReachable,
            webSocketState = webSocketState,
            extensionState = extState,
            browserUiAttached = browserUiAttached,
            appState = app,
            readyForTools = ready,
        )
    }

    /** Reports engine capability flags so connected AIs know what runs natively before calling a tool. */
    fun capabilitiesJson(engineName: String): JSONObject {
        val isGecko = engineName == "geckoview"
        return JSONObject()
            .put("engine", engineName)
            .put("webview", !isGecko)
            .put("geckoview", isGecko)
            .put("perSiteZoom", true)
            .put("desktopMode", true)
            .put("pullRefreshPill", true)
            .put("backgroundAudio", true)
            .put("shadowDom", true)
            .put("sameOriginIframe", true)
            .put("screenStateAware", true)
    }

    fun diagnosticsJson(): JSONObject {
        val (p50, p95, p99) = latencyPercentiles()
        val toolsObj = JSONObject()
        toolStatsSnapshot().take(40).forEach { s ->
            toolsObj.put(
                s.toolName,
                JSONObject()
                    .put("calls", s.calls)
                    .put("ok", s.successes)
                    .put("fail", s.failures)
                    .put("avgMs", s.avgLatencyMs),
            )
        }
        return JSONObject()
            .put("connectionSeq", currentConnectionSeq())
            .put("appState", appLifecycleState.tag)
            .put("latencyP50Ms", p50)
            .put("latencyP95Ms", p95)
            .put("latencyP99Ms", p99)
            .put("duplicateBlocked", duplicateBlocked())
            .put("droppedRequests", droppedRequests())
            .put("perToolStats", toolsObj)
    }

    /** Clears transient caches (used in tests and on hard terminate). */
    fun resetForTests() {
        synchronized(idempotencyMap) { idempotencyMap.clear() }
        synchronized(latencyLock) { latencySamples.clear() }
        perToolStats.clear()
        duplicateBlockedCount.set(0L)
        droppedRequestsCount.set(0L)
        appLifecycleState = AiAppLifecycleState.FOREGROUND
    }
}
