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
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var activeSocket: WebSocket? = null
    @Volatile private var activeSocketDeviceId: String? = null
    @Volatile private var connectedSinceMs: Long = 0L
    @Volatile private var lastFrameAtMs: Long = 0L
    @Volatile private var lastFrameId: String? = null
    @Volatile private var lastRoundTripMs: Long? = null
    @Volatile private var lastHeartbeatSentMs: Long = 0L
    @Volatile private var lastSocketStateName: String = "disconnected"
    @Volatile private var isCurrentlyStale: Boolean = false
    @Volatile private var pendingReconnect: Runnable? = null
    @Volatile private var heartbeatRunnable: Runnable? = null
    @Volatile private var watchdogRunnable: Runnable? = null

    private val socketConnectingOrOpen = AtomicBoolean(false)
    private val desiredOpen = AtomicBoolean(false)
    private val handshakeComplete = AtomicBoolean(false)
    private val reconnectAttempt = AtomicInteger(0)
    private val framesReceived = AtomicLong(0L)
    private val framesAnswered = AtomicLong(0L)

    sealed interface BridgeResult<out T> {
        data class Success<T>(val value: T, val statusCode: Int, val rawBody: String) : BridgeResult<T>
        data class Failure(
            val kind: AiBridgeErrorKind,
            val statusCode: Int? = null,
            val rawBody: String? = null,
        ) : BridgeResult<Nothing>
    }

    data class CreatedConnector(
        val bridgeConnectorId: String?,
        val token: String,
        val state: AiConnectorLifecycleState,
    )

    fun pairDevice(identity: AiDeviceKeyStore.DeviceIdentity): BridgeResult<Boolean> =
        AiBridgeHttp.pairDevice(identity)

    fun createConnector(
        identity: AiDeviceKeyStore.DeviceIdentity,
        label: String,
        providerLabel: String,
    ): BridgeResult<CreatedConnector> = AiBridgeHttp.createConnector(identity, label, providerLabel)

    fun listConnectors(identity: AiDeviceKeyStore.DeviceIdentity): BridgeResult<List<JSONObject>> =
        AiBridgeHttp.listConnectors(identity)

    fun revokeConnector(
        identity: AiDeviceKeyStore.DeviceIdentity,
        bridgeConnectorId: String?,
    ): BridgeResult<Boolean> = AiBridgeHttp.revokeConnector(identity, bridgeConnectorId)

    fun testAuthenticatedConnection(token: String?): BridgeResult<String> =
        AiBridgeHttp.testAuthenticatedConnection(token)

    fun sendJson(payload: String): Boolean = activeSocket?.send(payload) ?: false

    fun recordFrameAnswered(frameId: String?) {
        framesAnswered.incrementAndGet()
        if (!frameId.isNullOrBlank()) lastFrameId = frameId
    }

    fun reconnectAttemptCount(): Int = reconnectAttempt.get()

    fun healthSnapshot(activeConnectorId: String?): AiBridgeHealthSnapshot {
        val now = System.currentTimeMillis()
        val lastAt = lastFrameAtMs.takeIf { it > 0L }
        val stale = isCurrentlyStale || (handshakeComplete.get() && lastAt != null && now - lastAt > AiProtocolConstants.STALE_AFTER_MS)
        val uptime = if (connectedSinceMs > 0L && handshakeComplete.get()) (now - connectedSinceMs).coerceAtLeast(0L) else 0L
        return AiBridgeHealthSnapshot(
            socketState = if (stale && handshakeComplete.get()) "stale" else lastSocketStateName,
            isStale = stale,
            lastFrameAtMs = lastAt,
            lastFrameId = lastFrameId,
            lastRoundTripMs = lastRoundTripMs,
            framesReceived = framesReceived.get(),
            framesAnswered = framesAnswered.get(),
            activeConnectorId = activeConnectorId,
            uptimeMs = uptime,
            reconnectAttempt = reconnectAttempt.get(),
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
        if (!force && activeSocket != null && socketConnectingOrOpen.get() && activeSocketDeviceId == identity.deviceId) {
            return
        }
        stopWatchers()
        cancelPendingReconnect()
        val previous = activeSocket
        activeSocket = null
        handshakeComplete.set(false)
        isCurrentlyStale = false
        lastSocketStateName = "connecting"
        socketConnectingOrOpen.set(true)
        activeSocketDeviceId = identity.deviceId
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
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (activeSocket !== webSocket) return
            reconnectAttempt.set(0)
            onReconnectScheduled?.invoke(0)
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
                    markHandshakeComplete(now, onState, onReconnectScheduled, statusCode = 101)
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
                        markHandshakeComplete(now, onState, onReconnectScheduled, statusCode = null)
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
            if (activeSocket !== webSocket) return
            markSocketClosed()
            if (!desiredOpen.get()) {
                onState(AiSessionState.Disconnected, AiBridgeErrorKind.NONE, code, null)
            } else {
                onState(AiSessionState.Disconnected, AiBridgeErrorKind.PHONE_OFFLINE, code, reason.take(200))
                scheduleReconnect(identity, onState, onToolMessage, onReconnectScheduled)
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (activeSocket !== webSocket) return
            markSocketClosed()
            val code = response?.code
            val kind = if (code != null) AiBridgeHttp.mapHttpError(code, response.message) else AiBridgeErrorKind.NETWORK_ERROR
            onState(AiSessionState.Disconnected, kind, code, t.javaClass.simpleName)
            if (desiredOpen.get()) scheduleReconnect(identity, onState, onToolMessage, onReconnectScheduled)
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
        now: Long,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onReconnectScheduled: ((Int) -> Unit)?,
        statusCode: Int?,
    ) {
        handshakeComplete.set(true)
        if (connectedSinceMs <= 0L) connectedSinceMs = now
        lastSocketStateName = "connected"
        reconnectAttempt.set(0)
        onReconnectScheduled?.invoke(0)
        onState(AiSessionState.ConnectedIdle, AiBridgeErrorKind.NONE, statusCode, null)
    }

    private fun recoverIfStale(wasStale: Boolean, onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit) {
        if (wasStale && handshakeComplete.get()) {
            lastSocketStateName = "connected"
            onState(AiSessionState.ConnectedIdle, AiBridgeErrorKind.NONE, null, null)
        }
    }

    private fun markSocketClosed() {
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
            .put("fastPreviewForms", true)
            .put("note", "Gather all required task details upfront before starting. Avoid mid-task questions or unnecessary stops on normal multi-step tasks (forms, reading, practice/mock tests, quizzes, navigation). Pause only for genuine final submit, payment, OTP, CAPTCHA, password, or file upload.")
        val hello = JSONObject()
            .put("type", "device_hello")
            .put("deviceId", identity.deviceId)
            .put("version", AiProtocolConstants.APP_PROTOCOL_VERSION)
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
                        markSocketClosed()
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
        heartbeatRunnable = null
        watchdogRunnable = null
    }

    private fun scheduleReconnect(
        identity: AiDeviceKeyStore.DeviceIdentity,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onToolMessage: (String) -> Unit,
        onReconnectScheduled: ((Int) -> Unit)?,
    ) {
        cancelPendingReconnect()
        val attempt = reconnectAttempt.getAndIncrement()
        val delayMs = (1000L shl attempt.coerceAtMost(4)).coerceAtMost(15_000L)
        onReconnectScheduled?.invoke(attempt + 1)
        val task = Runnable {
            if (desiredOpen.get()) connectWebSocket(identity, onState, onToolMessage, onReconnectScheduled, force = true)
        }
        pendingReconnect = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelPendingReconnect() {
        pendingReconnect?.let { mainHandler.removeCallbacks(it) }
        pendingReconnect = null
    }
}
