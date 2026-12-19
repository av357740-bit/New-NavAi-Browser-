package com.jestk.browser.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import android.os.Handler
import android.os.Looper

/**
 * Speaks the deployed NavAI Cloudflare bridge protocol:
 * - GET /api/device/ping (X-Device-Id, X-Device-Secret)
 * - POST /api/device/connectors (X-Device-Id, X-Device-Secret)
 * - DELETE /api/device/connectors/{id} (X-Device-Id, X-Device-Secret)
 * - POST /api/v1/browser/list-tabs (Authorization: Bearer <token>)
 * - WSS /ws/device?deviceId=<id>&secret=<secret>
 *
 * Never invents tokens locally and never reports success from unauthenticated GET /.
 */
internal object AiBridgeClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /**
     * WebSockets must never hit a read timeout: the bridge can stay quiet for minutes
     * between tool calls. OkHttp's read timeout also covers WebSocket frames, so the
     * socket needs its own client with an infinite read timeout plus keep-alive pings.
     */
    private val wsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var activeSocket: WebSocket? = null

    /** Last state pushed to the UI, used to avoid reopening a healthy socket. */
    private val sessionStateHolder =
        java.util.concurrent.atomic.AtomicReference<AiSessionState>(AiSessionState.Disconnected)

    @Volatile
    private var desiredOpen = AtomicBoolean(false)

    private val reconnectAttempt = AtomicInteger(0)
    private var pendingReconnect: Runnable? = null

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

    fun pairDevice(identity: AiDeviceKeyStore.DeviceIdentity): BridgeResult<Boolean> {
        val request = Request.Builder()
            .url(AiProtocolConstants.CONNECTOR_ENDPOINT + AiProtocolConstants.PING_PATH)
            .header("X-Device-Id", identity.deviceId)
            .header("X-Device-Secret", identity.deviceSecret)
            .get()
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(400)
                if (response.isSuccessful) {
                    BridgeResult.Success(true, response.code, body)
                } else {
                    BridgeResult.Failure(
                        kind = mapHttpError(response.code, body),
                        statusCode = response.code,
                        rawBody = body,
                    )
                }
            }
        } catch (e: IOException) {
            BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    fun createConnector(
        identity: AiDeviceKeyStore.DeviceIdentity,
        label: String,
        providerLabel: String,
    ): BridgeResult<CreatedConnector> {
        // Always bind the device identity first on the bridge.
        val ping = pairDevice(identity)
        if (ping is BridgeResult.Failure) return ping

        val payload = JSONObject()
            .put("label", label.ifBlank { "NavAI Connector" })
            .put("provider", providerLabel.ifBlank { "custom" })
            .toString()

        val request = Request.Builder()
            .url(AiProtocolConstants.CONNECTOR_ENDPOINT + AiProtocolConstants.CONNECTORS_CREATE_PATH)
            .header("X-Device-Id", identity.deviceId)
            .header("X-Device-Secret", identity.deviceSecret)
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                // Parse the FULL body: the bridge returns a long JSON document (token, oauth
                // fields, mcp urls) and truncating it before parsing made every 201 look like
                // a failure. Only the copy kept for display is shortened.
                val fullBody = response.body?.string().orEmpty()
                val body = fullBody.take(4000)
                if (!response.isSuccessful) {
                    return BridgeResult.Failure(
                        kind = mapHttpError(response.code, body),
                        statusCode = response.code,
                        rawBody = body,
                    )
                }
                val json = runCatching { JSONObject(fullBody) }.getOrNull()
                    ?: return BridgeResult.Failure(AiBridgeErrorKind.UNKNOWN, response.code, body)
                val nested = json.optJSONObject("connector") ?: json
                val token = nested.optString("token")
                    .ifBlank { nested.optString("bearerToken") }
                    .ifBlank { json.optString("token") }
                if (!AiProtocolConstants.isValidBridgeToken(token)) {
                    return BridgeResult.Failure(AiBridgeErrorKind.TOKEN_REJECTED, response.code, body)
                }
                val connectorId = nested.optString("id")
                    .ifBlank { nested.optString("connectorId") }
                    .ifBlank { null }
                val state = AiConnectorLifecycleState.fromTag(nested.optString("state", "active"))
                BridgeResult.Success(
                    CreatedConnector(bridgeConnectorId = connectorId, token = token, state = state),
                    response.code,
                    sanitizeBody(body, token),
                )
            }
        } catch (e: IOException) {
            BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    fun revokeConnector(
        identity: AiDeviceKeyStore.DeviceIdentity,
        bridgeConnectorId: String?,
    ): BridgeResult<Boolean> {
        if (bridgeConnectorId.isNullOrBlank()) {
            return BridgeResult.Success(true, 200, "")
        }
        val encodedId = URLEncoder.encode(bridgeConnectorId, "UTF-8")
        val request = Request.Builder()
            .url("${AiProtocolConstants.CONNECTOR_ENDPOINT}${AiProtocolConstants.CONNECTORS_PATH}/$encodedId")
            .header("X-Device-Id", identity.deviceId)
            .header("X-Device-Secret", identity.deviceSecret)
            .delete()
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(300)
                if (response.isSuccessful || response.code == 404) {
                    BridgeResult.Success(true, response.code, body)
                } else {
                    BridgeResult.Failure(mapHttpError(response.code, body), response.code, body)
                }
            }
        } catch (e: IOException) {
            BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    /**
     * Real authenticated probe: calls POST /api/v1/browser/list-tabs with {}.
     * Never reports success from unauthenticated GET /.
     */
    fun testAuthenticatedConnection(token: String?): BridgeResult<String> {
        if (token.isNullOrBlank()) {
            return BridgeResult.Failure(AiBridgeErrorKind.NO_TOKEN)
        }
        if (!AiProtocolConstants.isValidBridgeToken(token)) {
            return BridgeResult.Failure(AiBridgeErrorKind.TOKEN_REJECTED, rawBody = "Token format mismatch")
        }
        val request = Request.Builder()
            .url(AiProtocolConstants.CONNECTOR_ENDPOINT + AiProtocolConstants.LIST_TABS_PATH)
            .header("Authorization", "Bearer ${token.trim()}")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(500)
                val sanitized = sanitizeBody(body, token)
                if (response.isSuccessful) {
                    BridgeResult.Success(sanitized, response.code, sanitized)
                } else {
                    BridgeResult.Failure(
                        kind = mapHttpError(response.code, sanitized),
                        statusCode = response.code,
                        rawBody = sanitized,
                    )
                }
            }
        } catch (e: IOException) {
            BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    fun connectWebSocket(
        identity: AiDeviceKeyStore.DeviceIdentity,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onToolMessage: (String) -> Unit,
    ) {
        desiredOpen.set(true)
        cancelPendingReconnect()
        // A socket that is already open must not be replaced: closing and reopening on every
        // recomposition made the bridge drop the phone (101 followed by SocketException).
        val existing = activeSocket
        if (existing != null && sessionStateHolder.get() != AiSessionState.Disconnected) {
            return
        }
        existing?.close(1000, "reconnect")
        activeSocket = null

        val encodedId = URLEncoder.encode(identity.deviceId, "UTF-8")
        val encodedSecret = URLEncoder.encode(identity.deviceSecret, "UTF-8")
        val url = "${AiProtocolConstants.BRIDGE_WS_URL}?deviceId=$encodedId&secret=$encodedSecret"
        val request = Request.Builder().url(url).build()

        sessionStateHolder.set(AiSessionState.Connecting)
        onState(AiSessionState.Connecting, null, null, null)
        activeSocket = wsClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt.set(0)
                sessionStateHolder.set(AiSessionState.ConnectedIdle)
                onState(AiSessionState.ConnectedIdle, AiBridgeErrorKind.NONE, response.code, null)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                onToolMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (activeSocket === webSocket) activeSocket = null
                if (!desiredOpen.get()) {
                    onState(AiSessionState.Disconnected, AiBridgeErrorKind.NONE, code, null)
                } else {
                    sessionStateHolder.set(AiSessionState.Disconnected)
                    onState(AiSessionState.Disconnected, AiBridgeErrorKind.PHONE_OFFLINE, code, reason.take(200))
                    scheduleReconnect(identity, onState, onToolMessage)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (activeSocket === webSocket) activeSocket = null
                val code = response?.code
                val kind = when {
                    code != null -> mapHttpError(code, response.message)
                    else -> AiBridgeErrorKind.NETWORK_ERROR
                }
                sessionStateHolder.set(AiSessionState.Disconnected)
                onState(AiSessionState.Disconnected, kind, code, t.javaClass.simpleName)
                if (desiredOpen.get()) {
                    scheduleReconnect(identity, onState, onToolMessage)
                }
            }
        })
    }

    fun disconnectWebSocket(onDisconnected: (() -> Unit)? = null) {
        desiredOpen.set(false)
        reconnectAttempt.set(0)
        cancelPendingReconnect()
        val socket = activeSocket
        activeSocket = null
        socket?.close(1000, "user_disconnect")
        onDisconnected?.invoke()
    }

    private fun scheduleReconnect(
        identity: AiDeviceKeyStore.DeviceIdentity,
        onState: (AiSessionState, AiBridgeErrorKind?, Int?, String?) -> Unit,
        onToolMessage: (String) -> Unit,
    ) {
        cancelPendingReconnect()
        val attempt = reconnectAttempt.getAndIncrement().coerceAtMost(5)
        val delayMs = (1000L shl attempt).coerceAtMost(30_000L)
        val task = Runnable {
            if (desiredOpen.get()) {
                connectWebSocket(identity, onState, onToolMessage)
            }
        }
        pendingReconnect = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelPendingReconnect() {
        pendingReconnect?.let { mainHandler.removeCallbacks(it) }
        pendingReconnect = null
    }

    private fun mapHttpError(statusCode: Int, body: String): AiBridgeErrorKind {
        val lower = body.lowercase()
        return when {
            statusCode == 401 || statusCode == 403 -> {
                if (lower.contains("unpaired") || lower.contains("device")) {
                    AiBridgeErrorKind.DEVICE_NOT_PAIRED
                } else {
                    AiBridgeErrorKind.TOKEN_REJECTED
                }
            }
            statusCode == 502 || statusCode == 503 || statusCode == 504 -> AiBridgeErrorKind.PHONE_OFFLINE
            lower.contains("not connected") || lower.contains("offline") -> AiBridgeErrorKind.PHONE_OFFLINE
            else -> AiBridgeErrorKind.UNKNOWN
        }
    }

    private fun isBridgeConnectedMessage(text: String): Boolean {
        val json = runCatching { JSONObject(text) }.getOrNull()
        if (json != null) {
            val type = json.optString("type").ifBlank { json.optString("event") }
            if (type.equals("bridge_connected", ignoreCase = true)) return true
        }
        return text.trim().equals("bridge_connected", ignoreCase = true)
    }

    private fun sanitizeBody(body: String, token: String): String =
        if (token.isNotBlank()) body.replace(token, "[redacted]") else body
}
