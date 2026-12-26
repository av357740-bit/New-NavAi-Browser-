package com.jestk.browser.engine.gecko.ai

import com.jestk.browser.engine.core.PageScriptBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.WebExtension
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Thin transport wrapper around [WebExtension.Port] enabling deterministic JVM unit testing. */
internal interface NavAiPortTransport {
    fun postMessage(message: JSONObject)
    fun disconnect()
}

private class GeckoPortTransport(
    private val port: WebExtension.Port,
) : NavAiPortTransport {
    override fun postMessage(message: JSONObject) {
        port.postMessage(message)
    }

    override fun disconnect() {
        port.disconnect()
    }
}

/**
 * GeckoView implementation of [PageScriptBridge] backed by the built-in
 * `navai-bridge@navai.browser` WebExtension native messaging port (Phase 7.2).
 *
 * All AI keys remain strictly inside Kotlin. Incoming connections/messages are gated by
 * [NavAiBridgeSecurity] (Q11), commands time out after 12s by default, and challenge /
 * CAPTCHA pages are blocked before any message leaves the app process.
 */
class GeckoDomBridge(
    private val tabUrlProvider: (tabId: String) -> String? = { null },
    private val geckoTabIdResolver: (tabId: String) -> Int? = { null },
    private val commandTimeoutMs: Long = NavAiBridgeSecurity.DEFAULT_COMMAND_TIMEOUT_MS,
    private val platformName: String = NavAiBridgeSecurity.PLATFORM_ANDROID,
    private val humanApprovalChecker: (suspend (action: String, tabId: String) -> Boolean)? = null,
) : PageScriptBridge {

    private val activePort = AtomicReference<NavAiPortTransport?>(null)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Result<String>>>()
    private val requestSeq = AtomicLong(0L)

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    var onConnected: (() -> Unit)? = null

    @Volatile
    var onTelemetryEvent: ((type: String, payload: JSONObject) -> Unit)? = null

    /** GeckoView delegate attached strictly to the bundled `navai-bridge` extension. */
    val messageDelegate: WebExtension.MessageDelegate = object : WebExtension.MessageDelegate {
        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender,
        ): GeckoResult<Any> {
            val trusted = NavAiBridgeSecurity.isTrustedSender(
                extensionId = sender.webExtension.id,
                nativeApp = nativeApp,
                environmentType = sender.environmentType,
            )
            if (!trusted) {
                return GeckoResult.fromValue(unauthorizedResponse())
            }
            return GeckoResult.fromValue(handleOneShotMessage(message))
        }

        override fun onConnect(port: WebExtension.Port) {
            val sender = port.sender
            val extId = runCatching { sender.webExtension.id }.getOrNull()
            val envType = sender.environmentType
            val trusted = NavAiBridgeSecurity.isTrustedSender(
                extensionId = extId,
                nativeApp = port.name,
                environmentType = envType,
            )
            if (!trusted) {
                runCatching {
                    android.util.Log.w("GeckoDomBridge", "Rejected port ext=$extId app=${port.name} env=$envType")
                }
                runCatching { port.disconnect() }
                return
            }
            val transport = GeckoPortTransport(port)
            port.setDelegate(
                object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) {
                        onIncomingPortMessage(message)
                    }

                    override fun onDisconnect(port: WebExtension.Port) {
                        onPortDisconnected(transport)
                    }
                },
            )
            runCatching { android.util.Log.i("GeckoDomBridge", "Connected port ext=$extId app=${port.name}") }
            onPortConnected(transport)
        }
    }

    /**
     * Attaches [messageDelegate] to [extension] only if its ID matches the bundled
     * `navai-bridge@navai.browser` extension. Returns `false` for any third-party extension.
     */
    fun attachTo(extension: WebExtension): Boolean {
        if (!NavAiBridgeSecurity.isTrustedExtensionId(extension.id)) {
            return false
        }
        extension.setMessageDelegate(messageDelegate, NavAiBridgeSecurity.NATIVE_APP_NAME)
        return true
    }

    /** Clears the message delegate and drops any active bridge connection. */
    fun detach(extension: WebExtension? = null) {
        if (extension != null && NavAiBridgeSecurity.isTrustedExtensionId(extension.id)) {
            extension.setMessageDelegate(null, NavAiBridgeSecurity.NATIVE_APP_NAME)
        }
        val previous = activePort.getAndSet(null)
        _isConnected.value = false
        previous?.let { runCatching { it.disconnect() } }
        drainPending(IllegalStateException("bridge_detached"))
    }

    override suspend fun sendCommand(
        tabId: String,
        action: String,
        payloadJson: String,
    ): Result<String> {
        val normalizedAction = action.trim()
        if (!NavAiBridgeSecurity.isValidAction(normalizedAction)) {
            return Result.failure(IllegalArgumentException("invalid_or_forbidden_action:$normalizedAction"))
        }

        val currentUrl = tabUrlProvider(tabId)
        if (NavAiBridgeSecurity.isChallengeUrl(currentUrl)) {
            return Result.failure(SecurityException("challenge_page_blocked"))
        }

        val payloadObject = parsePayload(payloadJson).getOrElse { return Result.failure(it) }
        if (NavAiBridgeSecurity.containsForbiddenSecretKey(payloadObject)) {
            return Result.failure(SecurityException("secret_key_blocked_on_bridge"))
        }

        if (NavAiBridgeSecurity.isExtensionManagementAction(normalizedAction)) {
            val approved = humanApprovalChecker?.invoke(normalizedAction, tabId) == true
            if (!approved) {
                return Result.failure(SecurityException("human_approval_required:$normalizedAction"))
            }
        }

        val port = activePort.get()
            ?: return Result.failure(IllegalStateException("bridge_not_connected"))

        val requestId = "req-${requestSeq.incrementAndGet()}"
        val deferred = CompletableDeferred<Result<String>>()
        pending[requestId] = deferred

        val envelope = JSONObject().apply {
            put("id", requestId)
            put("action", normalizedAction)
            put("payload", payloadObject)
            put("platform", platformName)
            geckoTabIdResolver(tabId)?.let { numericTabId ->
                put("tabId", numericTabId)
            }
        }

        try {
            port.postMessage(envelope)
        } catch (err: Throwable) {
            pending.remove(requestId)
            return Result.failure(err)
        }

        val outcome = withTimeoutOrNull(commandTimeoutMs) {
            deferred.await()
        }
        if (outcome == null) {
            pending.remove(requestId)
            return Result.failure(TimeoutException("bridge_timeout:$normalizedAction"))
        }
        return outcome
    }

    /** Sends a trusted internal control message (e.g. adblock_config / adblock_rules_chunk) over the active port. */
    fun postControlMessage(message: JSONObject): Boolean {
        val port = activePort.get() ?: return false
        return runCatching { port.postMessage(message) }.isSuccess
    }

    internal fun onPortConnected(transport: NavAiPortTransport) {
        val previous = activePort.getAndSet(transport)
        if (previous != null && previous !== transport) {
            drainPending(IllegalStateException("bridge_reconnected"))
            runCatching { previous.disconnect() }
        }
        _isConnected.value = true
        onConnected?.invoke()
    }

    internal fun onPortDisconnected(transport: NavAiPortTransport) {
        if (activePort.compareAndSet(transport, null)) {
            _isConnected.value = false
            drainPending(IllegalStateException("bridge_disconnected"))
        }
    }

    internal fun onIncomingPortMessage(rawMessage: Any?) {
        val json = toJsonObject(rawMessage) ?: return
        val eventType = json.optString("type", "").trim()
        if (eventType.isNotEmpty() && !json.has("id")) {
            onTelemetryEvent?.invoke(eventType, json)
            return
        }
        val id = json.optString("id", "").trim()
        if (id.isEmpty()) return
        val deferred = pending.remove(id) ?: return
        if (json.optBoolean("ok", false)) {
            val resultText = when {
                !json.has("result") || json.isNull("result") -> "null"
                else -> json.opt("result")?.toString() ?: "null"
            }
            deferred.complete(Result.success(resultText))
        } else {
            val error = NavAiBridgeSecurity.sanitizeErrorMessage(json.optString("error", "command_failed"))
            deferred.complete(Result.failure(IllegalStateException(error)))
        }
    }

    internal fun handleOneShotMessage(rawMessage: Any?): JSONObject {
        val json = toJsonObject(rawMessage)
        val type = json?.optString("type", "")?.trim().orEmpty()
        return if (type == "ping") {
            JSONObject().put("ok", true).put("platform", platformName)
        } else {
            JSONObject().put("ok", false).put("error", "use_persistent_port")
        }
    }

    private fun parsePayload(payloadJson: String): Result<JSONObject> {
        val trimmed = payloadJson.trim()
        if (trimmed.isEmpty()) return Result.success(JSONObject())
        return try {
            Result.success(JSONObject(trimmed))
        } catch (err: JSONException) {
            Result.failure(IllegalArgumentException("invalid_payload_json", err))
        }
    }

    private fun toJsonObject(raw: Any?): JSONObject? = when (raw) {
        is JSONObject -> raw
        is String -> runCatching { JSONObject(raw) }.getOrNull()
        else -> null
    }

    private fun drainPending(error: Throwable) {
        val keys = pending.keys().toList()
        for (key in keys) {
            pending.remove(key)?.complete(Result.failure(error))
        }
    }

    private fun unauthorizedResponse(): JSONObject =
        JSONObject()
            .put("ok", false)
            .put("error", "unauthorized_sender")
}
