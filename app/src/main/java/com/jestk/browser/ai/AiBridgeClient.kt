package com.jestk.browser.ai

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * WebSocket session manager & public facade for the NavAI Cloudflare bridge.
 * Delegates HTTP REST calls to [AiBridgeHttp] and manages:
 * - `device_hello` capability announcement on socket open
 * - Immediate `pong` reply to bridge `ping`
 * - 18s outgoing `ping` keepalive frame (answered with `pong`)
 * - 65s `Stale` watchdog + 120s forced reconnect with exponential backoff (max 15s)
 * - Thread-safe `sendJson`, `recordFrameAnswered`, and honest `healthSnapshot`
 */
internal object AiBridgeClient {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val wsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .pingInterval(45, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var activeSocket: WebSocket? = null
    @Volatile private var activeSocketDeviceId: String? = null
    @Volatile private var connectedSinceMs: Long = 0L
    @Volatile private var connectStartedMs: Long = 0L
    @Volatile private var lastDropAtMs: Long = 0L
    @Volatile private var lastDropCode: Int? = null
    @Volatile private var lastDropReason: String? = null
    @Volatile private var lastFrameAtMs: Long = 0L
    @Volatile private var lastFrameId: String? = null
    @Volatile private var lastRoundTripMs: Long? = null
    @Volatile private var lastHeartbeatSentMs: Long = 0L
    @Volatile private var lastSocketStateName: String = "disconnected"
    @Volatile private var isCurrentlyStale: Boolean = false
    @Volatile private var pendingReconnect: Runnable? = null
    @Volatile private var heartbeatRunnable: Runnable? = null
    @Volatile private var watchdogRunnable: Runnable? = null
    @Volatile private var stableResetRunnable: Runnable? = null

    private val socketConnectingOrOpen = AtomicBoolean(false)
    private val reconnectScheduled = AtomicBoolean(false)
    private val desiredOpen = AtomicBoolean(false)
    private val handshakeComplete = AtomicBoolean(false)
    private val reconnectAttempt = AtomicInteger(0)
    private val totalReconnects = AtomicLong(0L)
    private val totalDrops = AtomicLong(0L)
    private val framesReceived = AtomicLong(0L)
    private val framesAnswered = AtomicLong(0L)

    fun lastDropDiagnostics(): JSONObject = JSONObject()
        .put("socketAgeMs", if (connectedSinceMs > 0L) (System.currentTimeMillis() - connectedSinceMs).coerceAtLeast(0L) else 0L)
        .put("lastDropAtMs", lastDropAtMs.takeIf { it > 0L } ?: JSONObject.NULL)
        .put("lastDropCode", lastDropCode ?: JSONObject.NULL)
        .put("lastDropReason", lastDropReason ?: JSONObject.NULL)

    /** Exponential backoff (1s -> 2s -> 4s -> 8s -> 15s -> 30s) with optional jitter. */
    internal fun computeReconnectBackoffMs(attempt: Int, jitterMs: Long = 0L): Long {
        val safeAttempt = attempt.coerceAtLeast(0).coerceAtMost(5)
        val base = when (safeAttempt) {
            0 -> 1_000L; 1 -> 2_000L; 2 -> 4_000L; 3 -> 8_000L; 4 -> 15_000L
            else -> AiProtocolConstants.MAX_RECONNECT_BACKOFF_MS
        }
        return (base + jitterMs.coerceIn(0L, 1_000L)).coerceAtMost(AiProtocolConstants.MAX_RECONNECT_BACKOFF_MS)
    }

    sealed interface BridgeResult<out T> {
        data class Success<T>(val value: T, val statusCode: Int, val rawBody: String) : BridgeResult<T>
        data class Failure(val kind: AiBridgeErrorKind, val statusCode: Int? = null, val rawBody: String? = null) : BridgeResult<Nothing>
    }

    data class CreatedConnector(val bridgeConnectorId: String?, val token: String, val state: AiConnectorLifecycleState)

    fun pairDevice(identity: AiDeviceKeyStore.DeviceIdentity): BridgeResult<Boolean> = AiBridgeHttp.pairDevice(identity)
    fun createConnector(identity: AiDeviceKeyStore.DeviceIdentity, label: String, providerLabel: String): BridgeResult<CreatedConnector> =
        AiBridgeHttp.createConnector(identity, label, providerLabel)
    fun listConnectors(identity: AiDeviceKeyStore.DeviceIdentity): BridgeResult<List<JSONObject>> = AiBridgeHttp.listConnectors(identity)
    fun revokeConnector(identity: AiDeviceKeyStore.DeviceIdentity, bridgeConnectorId: String?): BridgeResult<Boolean> =
        AiBridgeHttp.revokeConnector(identity, bridgeConnectorId)
    fun testAuthenticatedConnection(token: String?): BridgeResult<String> = AiBridgeHttp.testAuthenticatedConnection(token)

    fun sendJson(payload: String): Boolean = activeSocket?.send(payload) ?: false
    fun notifyAppState(state: AiAppLifecycleState) {
        val sock = activeSocket ?: return
        val frame = JSONObject()
            .put("type", "device_state")
            .put("appState", state.tag)
            .put("screenOn", state != AiAppLifecycleState.SCREEN_OFF)
            .put("browserAttached", AiBrowserBridge.isAttached())
            .put("activeEngine", AiBrowserBridge.activeEngineName())
            .put("tabCount", AiBrowserBridge.tabCount())
            .put("activeTabId", AiBrowserBridge.activeTab()?.id ?: JSONObject.NULL)
            .put("ts", System.currentTimeMillis())
            .toString()
        runCatching { sock.send(frame) }
    }
    fun notifyAppClosing() {
        val sock = activeSocket
        if (sock != null) {
            runCatching {
                sock.send(JSONObject().put("type", "device_closing").put("appState", AiAppLifecycleState.CLOSED.tag).toString())
                sock.close(1000, "app_closed")
            }
        }
        desiredOpen.set(false); stopWatchers(); cancelPendingReconnect()
    }
    fun recordFrameAnswered(frameId: String?) { framesAnswered.incrementAndGet(); if (!frameId.isNullOrBlank()) lastFrameId = frameId }
    fun reconnectAttemptCount(): Int = reconnectAttempt.get()

    fun healthSnapshot(activeConnectorId: String?): AiBridgeHealthSnapshot {
        val now = System.currentTimeMillis()
        val lastAt = lastFrameAtMs.takeIf { it > 0L }
        val stale = isCurrentlyStale || (handshakeComplete.get() && lastAt != null && now - lastAt > AiProtocolConstants.STALE_AFTER_MS)
        val uptime = if (connectedSinceMs > 0L && handshakeComplete.get()) (now - connectedSinceMs).coerceAtLeast(0L) else 0L
        val socketState = if (stale && handshakeComplete.get()) "stale" else lastSocketStateName
        val engine = AiBrowserBridge.activeEngineName()
        val attached = AiBrowserBridge.isAttached()
        val layered = AiReliabilityCore.buildLayeredHealth(
            bridgeReachable = handshakeComplete.get() || lastAt != null,
            webSocketState = socketState,
            extensionConnected = AiGeckoBridgeHost.isConnected(),
            browserUiAttached = attached,
            engineName = engine,
        )
        return AiBridgeHealthSnapshot(
            socketState = socketState, isStale = stale, lastFrameAtMs = lastAt, lastFrameId = lastFrameId,
            lastRoundTripMs = lastRoundTripMs, framesReceived = framesReceived.get(), framesAnswered = framesAnswered.get(),
            activeConnectorId = activeConnectorId, uptimeMs = uptime, reconnectAttempt = reconnectAttempt.get(),
            totalReconnects = totalReconnects.get(), totalDrops = totalDrops.get(),
            browserAttached = attached, activeEngine = engine, activeTabId = AiBrowserBridge.activeTab()?.id,
            tabCount = AiBrowserBridge.tabCount(), connectionSeq = AiReliabilityCore.currentConnectionSeq(),
            appState = layered.appState.tag, bridgeReachable = layered.bridgeReachable,
            extensionState = layered.extensionState, readyForTools = layered.readyForTools,
        )
    }

    fun connectWebSocket(
        identity: AiDeviceKeyStore.DeviceIdentity,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onToolMessage: (String) -> Unit,
        onReconnectScheduled: ((Int) -> Unit)? = null,
        force: Boolean = false,
    ) {
        desiredOpen.set(true)
        val now = System.currentTimeMillis()
        val sameDeviceActive = activeSocket != null && socketConnectingOrOpen.get() && activeSocketDeviceId == identity.deviceId
        if (sameDeviceActive && (!force || (!handshakeComplete.get() && (now - connectStartedMs) < 3_000L))) return
        stopWatchers(); cancelPendingReconnect()
        val previous = activeSocket; activeSocket = null
        connectStartedMs = now
        handshakeComplete.set(false); isCurrentlyStale = false; lastSocketStateName = "connecting"
        socketConnectingOrOpen.set(true); activeSocketDeviceId = identity.deviceId
        AiReliabilityCore.nextConnectionSeq()
        previous?.close(1000, "reconnect")

        val encodedId = URLEncoder.encode(identity.deviceId, "UTF-8")
        val encodedSecret = URLEncoder.encode(identity.deviceSecret, "UTF-8")
        val url = "${AiProtocolConstants.BRIDGE_WS_URL}?deviceId=$encodedId&secret=$encodedSecret"
        val request = Request.Builder().url(url).build()

        onState(AiSessionState.Connecting, null, null, null)
        activeSocket = wsClient.newWebSocket(
            request,
            createSocketListener(identity, onState, onToolMessage, onReconnectScheduled),
        )
    }

    fun disconnectWebSocket(onDisconnected: (() -> Unit)? = null) {
        desiredOpen.set(false)
        reconnectAttempt.set(0)
        handshakeComplete.set(false)
        isCurrentlyStale = false
        lastSocketStateName = "disconnected"
        connectedSinceMs = 0L
        stopWatchers()
        cancelPendingReconnect()
        AiToolExecutor.cancelAll()
        val socket = activeSocket
        activeSocket = null
        activeSocketDeviceId = null
        socketConnectingOrOpen.set(false)
        socket?.close(1000, "user_disconnect")
        onDisconnected?.invoke()
    }

    private fun createSocketListener(
        identity: AiDeviceKeyStore.DeviceIdentity,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onToolMessage: (String) -> Unit,
        onReconnectScheduled: ((Int) -> Unit)?,
    ): WebSocketListener = object : WebSocketListener() {
        private val closedHandled = AtomicBoolean(false)

        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (activeSocket !== webSocket) return
            // Do NOT reset reconnectAttempt here: if the bridge drops before handshake completes,
            // resetting on open causes an infinite 1-second reconnect storm (230/230 drops).
            lastFrameAtMs = System.currentTimeMillis()
            lastSocketStateName = "connecting"
            sendDeviceHello(webSocket, identity)
            // Stay Connecting until the bridge sends its explicit bridge_connected handshake.
            onState(AiSessionState.Connecting, AiBridgeErrorKind.NONE, response.code, null)
            startWatchers(identity, onState, onToolMessage, onReconnectScheduled)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (activeSocket !== webSocket) return
            val now = System.currentTimeMillis()
            lastFrameAtMs = now
            framesReceived.incrementAndGet()
            val wasStale = isCurrentlyStale
            isCurrentlyStale = false

            val json = runCatching { JSONObject(text) }.getOrNull()
            val type = json?.optString("type")?.ifBlank { json.optString("event") }.orEmpty().lowercase()
            if (json != null && json.has("callId") && !json.isNull("callId")) {
                lastFrameId = json.optString("callId").ifBlank { lastFrameId }
            } else if (json != null && json.has("id") && !json.isNull("id")) {
                lastFrameId = json.opt("id")?.toString()
            }

            when {
                isHandshakeAck(type, text) -> {
                    markHandshakeComplete(webSocket, now, onState, onReconnectScheduled, statusCode = 101)
                }
                type == "ping" || text.trim().equals("ping", ignoreCase = true) -> {
                    val pong = JSONObject().put("type", "pong").put("ts", now)
                    if (json != null && json.has("id") && !json.isNull("id")) pong.put("id", json.opt("id"))
                    webSocket.send(pong.toString())
                    recoverIfStale(wasStale, onState)
                }
                type == "pong" || type == "heartbeat_ack" || type == "heartbeat" -> {
                    if (lastHeartbeatSentMs > 0L) lastRoundTripMs = (now - lastHeartbeatSentMs).coerceAtLeast(0L)
                    recoverIfStale(wasStale, onState)
                }
                else -> {
                    if (!handshakeComplete.get() && isLikelyToolFrame(json, type)) {
                        markHandshakeComplete(webSocket, now, onState, onReconnectScheduled, statusCode = null)
                    } else {
                        recoverIfStale(wasStale, onState)
                    }
                    onToolMessage(text)
                }
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, reason)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (activeSocket !== webSocket || !closedHandled.compareAndSet(false, true)) return
            val unexpected = desiredOpen.get()
            if (unexpected) {
                lastDropAtMs = System.currentTimeMillis(); lastDropCode = code; lastDropReason = reason.take(120)
                android.util.Log.w("AiBridgeClient", "WS closed code=$code reason=${lastDropReason.orEmpty()}")
            }
            markSocketClosed(countAsDrop = unexpected)
            if (!unexpected) onState(AiSessionState.Disconnected, AiBridgeErrorKind.NONE, code, null)
            else {
                onState(AiSessionState.Disconnected, AiBridgeErrorKind.PHONE_OFFLINE, code, reason.take(200))
                scheduleReconnect(identity, onState, onToolMessage, onReconnectScheduled)
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (activeSocket !== webSocket || !closedHandled.compareAndSet(false, true)) return
            val unexpected = desiredOpen.get()
            val code = response?.code
            if (unexpected) {
                lastDropAtMs = System.currentTimeMillis(); lastDropCode = code; lastDropReason = t.javaClass.simpleName
                android.util.Log.w("AiBridgeClient", "WS failed http=$code err=${lastDropReason.orEmpty()}")
            }
            markSocketClosed(countAsDrop = unexpected)
            val kind = if (code != null) AiBridgeHttp.mapHttpError(code, response.message) else AiBridgeErrorKind.NETWORK_ERROR
            onState(AiSessionState.Disconnected, kind, code, t.javaClass.simpleName)
            if (unexpected) scheduleReconnect(identity, onState, onToolMessage, onReconnectScheduled)
        }
    }

    private fun isHandshakeAck(type: String, text: String): Boolean {
        val raw = text.trim().lowercase()
        return type == "bridge_connected" ||
            type == "device_hello_ack" ||
            type == "hello_ack" ||
            type == "connected" ||
            type == "ready" ||
            raw == "bridge_connected" ||
            raw == "device_hello_ack"
    }

    private fun isLikelyToolFrame(json: JSONObject?, type: String): Boolean {
        if (json == null) return false
        return type == "tool_call" ||
            json.optString("method").equals("tools/call", ignoreCase = true) ||
            json.has("callId") ||
            json.has("call_id") ||
            json.has("tool") ||
            json.has("toolName") ||
            json.has("call")
    }

    private fun markHandshakeComplete(
        webSocket: WebSocket,
        now: Long,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onReconnectScheduled: ((Int) -> Unit)?,
        statusCode: Int?,
    ) {
        handshakeComplete.set(true)
        if (connectedSinceMs <= 0L) connectedSinceMs = now
        lastSocketStateName = "connected"
        scheduleStableBackoffReset(webSocket, onReconnectScheduled)
        onState(AiSessionState.ConnectedIdle, AiBridgeErrorKind.NONE, statusCode, null)
    }

    /** Resets exponential backoff only after the socket stays healthy for 10 continuous seconds. */
    private fun scheduleStableBackoffReset(
        webSocket: WebSocket,
        onReconnectScheduled: ((Int) -> Unit)?,
    ) {
        stableResetRunnable?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            if (activeSocket === webSocket && handshakeComplete.get() && !isCurrentlyStale) {
                reconnectAttempt.set(0)
                onReconnectScheduled?.invoke(0)
            }
        }
        stableResetRunnable = task
        mainHandler.postDelayed(task, AiProtocolConstants.STABLE_CONNECTION_RESET_MS)
    }

    private fun recoverIfStale(wasStale: Boolean, onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit) {
        if (wasStale && handshakeComplete.get()) {
            lastSocketStateName = "connected"
            onState(AiSessionState.ConnectedIdle, AiBridgeErrorKind.NONE, null, null)
        }
    }

    private fun markSocketClosed(countAsDrop: Boolean) {
        if (countAsDrop) totalDrops.incrementAndGet()
        activeSocket = null
        socketConnectingOrOpen.set(false)
        handshakeComplete.set(false)
        isCurrentlyStale = false
        lastSocketStateName = "disconnected"
        connectedSinceMs = 0L
        stopWatchers()
        AiToolExecutor.cancelAll()
    }

    private fun sendDeviceHello(webSocket: WebSocket, identity: AiDeviceKeyStore.DeviceIdentity) {
        val guidance = JSONObject()
            .put("askUpfrontOnce", true)
            .put("completeTasksWithoutUnnecessaryStops", true)
            .put("smoothScrollSupported", true)
            .put("humanLikeDefault", true)
            .put("fastPreviewForms", true)
            .put("narrationLanguage", "en+hi-Devanagari (NO Hinglish)")
            .put("resumeChecksOwnerEditsFirst", true)
            .put("note", "Gather all required task details upfront. Move smoothly like a human by default; honor user fast/slow requests. Write top-bar step narration ONLY in clean English + Hindi Devanagari mix (NEVER Hinglish). When appState is minimized, keep working normally; stop when appState is screen_off, closing, or closed. After owner pause+resume, check ownerEditedDuringPause FIRST before continuing. Pause only for genuine final submit, payment, OTP, CAPTCHA, password, or file upload.")
        val activeEngine = AiBrowserBridge.activeEngineName()
        val hello = JSONObject()
            .put("type", "device_hello")
            .put("deviceId", identity.deviceId)
            .put("connectionSeq", AiReliabilityCore.currentConnectionSeq())
            .put("appState", AiReliabilityCore.appLifecycleState().tag)
            .put("screenOn", AiReliabilityCore.isScreenOn())
            .put("version", AiProtocolConstants.APP_PROTOCOL_VERSION)
            .put("browserAttached", AiBrowserBridge.isAttached())
            .put("activeEngine", activeEngine)
            .put("capabilities", AiReliabilityCore.capabilitiesJson(activeEngine))
            .put("extensionConnected", AiGeckoBridgeHost.isConnected())
            .put("tabCount", AiBrowserBridge.tabCount())
            .put("activeTabId", AiBrowserBridge.activeTab()?.id ?: JSONObject.NULL)
            .put("automationSpeed", AiConnectorStore.automationSpeed.value.tag)
            .put("tools", JSONArray(AiToolRegistry.allToolNames()))
            .put("guidance", guidance)
            .toString()
        webSocket.send(hello)
    }

    private fun startWatchers(
        identity: AiDeviceKeyStore.DeviceIdentity,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onToolMessage: (String) -> Unit,
        onReconnectScheduled: ((Int) -> Unit)?,
    ) {
        stopWatchers()
        val hb = object : Runnable {
            override fun run() {
                val sock = activeSocket ?: return
                lastHeartbeatSentMs = System.currentTimeMillis()
                // Bridge v1.4.0 answers {"type":"ping"} with {"type":"pong"} (not "heartbeat").
                val frame = JSONObject()
                    .put("type", "ping")
                    .put("deviceId", identity.deviceId)
                    .put("appState", AiReliabilityCore.appLifecycleState().tag)
                    .put("ts", lastHeartbeatSentMs)
                    .toString()
                sock.send(frame)
                mainHandler.postDelayed(this, AiProtocolConstants.HEARTBEAT_INTERVAL_MS)
            }
        }
        val wd = object : Runnable {
            override fun run() {
                val sock = activeSocket ?: return
                val silenceMs = System.currentTimeMillis() - lastFrameAtMs
                when {
                    silenceMs >= AiProtocolConstants.DISCONNECT_AFTER_STALE_MS -> {
                        markSocketClosed(countAsDrop = desiredOpen.get())
                        sock.cancel()
                        onState(AiSessionState.Disconnected, AiBridgeErrorKind.STALE_CONNECTION, null, "stale_timeout")
                        if (desiredOpen.get()) scheduleReconnect(identity, onState, onToolMessage, onReconnectScheduled)
                    }
                    silenceMs >= AiProtocolConstants.STALE_AFTER_MS && !isCurrentlyStale -> {
                        isCurrentlyStale = true
                        lastSocketStateName = "stale"
                        onState(AiSessionState.Stale, AiBridgeErrorKind.STALE_CONNECTION, null, null)
                        mainHandler.postDelayed(this, AiProtocolConstants.HEALTH_WATCHDOG_INTERVAL_MS)
                    }
                    else -> mainHandler.postDelayed(this, AiProtocolConstants.HEALTH_WATCHDOG_INTERVAL_MS)
                }
            }
        }
        heartbeatRunnable = hb
        watchdogRunnable = wd
        mainHandler.postDelayed(hb, AiProtocolConstants.HEARTBEAT_INTERVAL_MS)
        mainHandler.postDelayed(wd, AiProtocolConstants.HEALTH_WATCHDOG_INTERVAL_MS)
    }

    private fun stopWatchers() {
        heartbeatRunnable?.let { mainHandler.removeCallbacks(it) }
        watchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        stableResetRunnable?.let { mainHandler.removeCallbacks(it) }
        heartbeatRunnable = null
        watchdogRunnable = null
        stableResetRunnable = null
    }

    private fun scheduleReconnect(
        identity: AiDeviceKeyStore.DeviceIdentity,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onToolMessage: (String) -> Unit,
        onReconnectScheduled: ((Int) -> Unit)?,
    ) {
        if (!reconnectScheduled.compareAndSet(false, true)) return
        pendingReconnect?.let { mainHandler.removeCallbacks(it) }
        val attempt = reconnectAttempt.getAndIncrement()
        val jitter = ((System.nanoTime() and 0x7fffffffL) % 600L)
        val delayMs = computeReconnectBackoffMs(attempt, jitter)
        onReconnectScheduled?.invoke(attempt + 1)
        val task = Runnable {
            reconnectScheduled.set(false)
            pendingReconnect = null
            if (desiredOpen.get()) {
                totalReconnects.incrementAndGet()
                connectWebSocket(identity, onState, onToolMessage, onReconnectScheduled, force = true)
            }
        }
        pendingReconnect = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelPendingReconnect() {
        pendingReconnect?.let { mainHandler.removeCallbacks(it) }
        pendingReconnect = null
        reconnectScheduled.set(false)
    }
}
