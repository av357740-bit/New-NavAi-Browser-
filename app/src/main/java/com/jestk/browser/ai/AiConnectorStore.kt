package com.jestk.browser.ai

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages encrypted multi-connector configuration, live WebSocket session state,
 * automation speed mode, visual cursor/highlight state, and RAM-only form memory.
 *
 * Privacy Invariants:
 * - AI is strictly OFF by default.
 * - Tokens are only issued by the bridge and stored encrypted via Android Keystore.
 * - Form values stay in RAM only during active execution and are wiped immediately.
 */
object AiConnectorStore {

    const val CONNECTOR_ENDPOINT = AiProtocolConstants.CONNECTOR_ENDPOINT

    private const val PREFS_NAME = "navai_ai_preferences"
    private const val KEY_AI_ENABLED = "ai_automation_enabled"
    private const val KEY_CONNECTOR_MODE = "ai_connector_mode_enabled"
    private const val KEY_SPEED_MODE = "ai_speed_mode"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isAiEnabled = MutableStateFlow(false)
    val isAiEnabled: StateFlow<Boolean> = _isAiEnabled.asStateFlow()

    private val _isConnectorMode = MutableStateFlow(false)
    val isConnectorMode: StateFlow<Boolean> = _isConnectorMode.asStateFlow()

    private val _connectors = MutableStateFlow<List<AiConnectorProfile>>(emptyList())
    val connectors: StateFlow<List<AiConnectorProfile>> = _connectors.asStateFlow()

    private val _connectorToken = MutableStateFlow("")
    val connectorToken: StateFlow<String> = _connectorToken.asStateFlow()

    private val _deviceId = MutableStateFlow("")
    val deviceId: StateFlow<String> = _deviceId.asStateFlow()

    private val _isSheetVisible = MutableStateFlow(false)
    val isSheetVisible: StateFlow<Boolean> = _isSheetVisible.asStateFlow()

    private val _sessionState = MutableStateFlow<AiSessionState>(AiSessionState.Disconnected)
    val sessionState: StateFlow<AiSessionState> = _sessionState.asStateFlow()

    private val _diagnostics = MutableStateFlow(AiBridgeDiagnostics())
    val diagnostics: StateFlow<AiBridgeDiagnostics> = _diagnostics.asStateFlow()

    private val _automationSpeed = MutableStateFlow(AiAutomationSpeed.FAST)
    val automationSpeed: StateFlow<AiAutomationSpeed> = _automationSpeed.asStateFlow()

    private val _speedInstruction = MutableStateFlow("")
    val speedInstruction: StateFlow<String> = _speedInstruction.asStateFlow()

    private val _visualTarget = MutableStateFlow<AiVisualTarget?>(null)
    val visualTarget: StateFlow<AiVisualTarget?> = _visualTarget.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val activeWorkCount = AtomicInteger(0)

    @Volatile
    private var lastWsState: AiSessionState = AiSessionState.Disconnected

    @Volatile
    private var ephemeralFormData: String? = null

    @Volatile
    private var appContextRef: Context? = null
    private var isInitialized = false

    fun init(context: Context) {
        appContextRef = context.applicationContext
        if (isInitialized) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val identity = AiDeviceKeyStore.getOrCreateIdentity(context)
        _deviceId.value = identity.deviceId
        _isAiEnabled.value = prefs.getBoolean(KEY_AI_ENABLED, false)
        _isConnectorMode.value = prefs.getBoolean(KEY_CONNECTOR_MODE, false)
        val savedSpeed = prefs.getString(KEY_SPEED_MODE, AiAutomationSpeed.FAST.tag)
        _automationSpeed.value = AiAutomationSpeed.entries.firstOrNull { it.tag == savedSpeed } ?: AiAutomationSpeed.FAST
        _connectors.value = parseConnectors(AiDeviceKeyStore.loadConnectorsJson(context))
        syncActiveTokenMirror()
        isInitialized = true
        if (_isAiEnabled.value && _isConnectorMode.value) {
            connectWebSocket(context)
        }
    }

    fun openSheet() {
        if (_isAiEnabled.value) _isSheetVisible.value = true
    }

    fun closeSheet() {
        _isSheetVisible.value = false
    }

    fun beginWork() {
        activeWorkCount.incrementAndGet()
        touchActiveLastUsed()
        publishSessionState()
    }

    fun endWork() {
        while (true) {
            val current = activeWorkCount.get()
            if (current <= 0) break
            if (activeWorkCount.compareAndSet(current, current - 1)) break
        }
        publishSessionState()
    }

    fun updateVisualTarget(target: AiVisualTarget?) {
        _visualTarget.value = target
    }

    fun clearVisualTarget() {
        _visualTarget.value = null
    }

    fun setAutomationSpeed(context: Context, speed: AiAutomationSpeed) {
        init(context)
        _automationSpeed.value = speed
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SPEED_MODE, speed.tag)
            .apply()
    }

    fun setSpeedInstruction(context: Context, instruction: String) {
        _speedInstruction.value = instruction
        AiAutomationSpeed.fromInstruction(instruction)?.let { detected ->
            setAutomationSpeed(context, detected)
        }
    }

    fun setAiEnabled(context: Context, enabled: Boolean) {
        init(context)
        _isAiEnabled.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AI_ENABLED, enabled)
            .apply()
        if (!enabled) {
            _isSheetVisible.value = false
            activeWorkCount.set(0)
            clearEphemeralData()
            clearVisualTarget()
            disconnectWebSocket()
        } else if (_isConnectorMode.value) {
            connectWebSocket(context)
        }
    }

    fun setConnectorMode(context: Context, enabled: Boolean) {
        init(context)
        _isConnectorMode.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONNECTOR_MODE, enabled)
            .apply()
        if (enabled && _isAiEnabled.value) {
            connectWebSocket(context)
        } else {
            activeWorkCount.set(0)
            disconnectWebSocket()
        }
    }

    fun addAndPairConnector(context: Context, name: String, providerLabel: String) {
        init(context)
        _isBusy.value = true
        val appContext = context.applicationContext
        scope.launch {
            val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
            when (val res = AiBridgeClient.createConnector(identity, name, providerLabel)) {
                is AiBridgeClient.BridgeResult.Success -> {
                    val created = res.value
                    val shouldActivate = _connectors.value.none { it.isActive }
                    val profile = AiConnectorProfile(
                        id = UUID.randomUUID().toString(),
                        name = name.trim().ifBlank { "Connector ${_connectors.value.size + 1}" },
                        providerLabel = providerLabel.trim().ifBlank { "Custom AI" },
                        token = created.token,
                        bridgeConnectorId = created.bridgeConnectorId,
                        state = created.state,
                        lastUsedAtMs = System.currentTimeMillis(),
                        enabled = true,
                        isActive = shouldActivate,
                    )
                    updateConnectors(appContext, _connectors.value + profile)
                    _diagnostics.value = AiBridgeDiagnostics(
                        errorKind = AiBridgeErrorKind.NONE,
                        lastHttpStatus = res.statusCode,
                        lastErrorBody = null,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    if (_isAiEnabled.value && _isConnectorMode.value) {
                        connectWebSocket(appContext)
                    }
                }
                is AiBridgeClient.BridgeResult.Failure -> {
                    recordFailure(res.kind, res.statusCode, res.rawBody)
                }
            }
            _isBusy.value = false
        }
    }

    fun setActiveConnector(context: Context, connectorId: String) {
        init(context)
        val appContext = context.applicationContext
        val updated = _connectors.value.map {
            it.copy(isActive = it.id == connectorId, enabled = if (it.id == connectorId) true else it.enabled)
        }
        updateConnectors(appContext, updated)
        if (_isAiEnabled.value && _isConnectorMode.value) {
            connectWebSocket(appContext)
        }
    }

    fun setConnectorEnabled(context: Context, connectorId: String, enabled: Boolean) {
        init(context)
        val appContext = context.applicationContext
        val updated = _connectors.value.map { item ->
            if (item.id == connectorId) {
                item.copy(enabled = enabled, isActive = if (!enabled) false else item.isActive)
            } else {
                item
            }
        }
        updateConnectors(appContext, updated)
    }

    fun rotateConnector(context: Context, connectorId: String) {
        init(context)
        val target = _connectors.value.find { it.id == connectorId } ?: return
        _isBusy.value = true
        val appContext = context.applicationContext
        scope.launch {
            val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
            when (val created = AiBridgeClient.createConnector(identity, target.name, target.providerLabel)) {
                is AiBridgeClient.BridgeResult.Success -> {
                    AiBridgeClient.revokeConnector(identity, target.bridgeConnectorId)
                    val updated = _connectors.value.map { item ->
                        if (item.id == connectorId) {
                            item.copy(
                                token = created.value.token,
                                bridgeConnectorId = created.value.bridgeConnectorId,
                                state = created.value.state,
                                lastUsedAtMs = System.currentTimeMillis(),
                            )
                        } else {
                            item
                        }
                    }
                    updateConnectors(appContext, updated)
                    _diagnostics.value = AiBridgeDiagnostics(
                        errorKind = AiBridgeErrorKind.NONE,
                        lastHttpStatus = created.statusCode,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    if (target.isActive && _isAiEnabled.value && _isConnectorMode.value) {
                        connectWebSocket(appContext)
                    }
                }
                is AiBridgeClient.BridgeResult.Failure -> {
                    recordFailure(created.kind, created.statusCode, created.rawBody)
                }
            }
            _isBusy.value = false
        }
    }

    fun deleteConnector(context: Context, connectorId: String) {
        init(context)
        val target = _connectors.value.find { it.id == connectorId } ?: return
        val appContext = context.applicationContext
        val remaining = _connectors.value.filterNot { it.id == connectorId }
        val promoted = if (target.isActive && remaining.isNotEmpty()) {
            remaining.mapIndexed { idx, item -> item.copy(isActive = idx == 0 && item.enabled) }
        } else {
            remaining
        }
        updateConnectors(appContext, promoted)
        scope.launch {
            val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
            AiBridgeClient.revokeConnector(identity, target.bridgeConnectorId)
        }
    }

    fun testActiveConnector(context: Context) {
        init(context)
        val activeToken = _connectorToken.value
        _isBusy.value = true
        scope.launch {
            when (val res = AiBridgeClient.testAuthenticatedConnection(activeToken)) {
                is AiBridgeClient.BridgeResult.Success -> {
                    touchActiveLastUsed()
                    _diagnostics.value = AiBridgeDiagnostics(
                        errorKind = AiBridgeErrorKind.NONE,
                        lastHttpStatus = res.statusCode,
                        lastErrorBody = null,
                        lastTestSuccess = true,
                        lastTestSummary = res.value,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                is AiBridgeClient.BridgeResult.Failure -> {
                    _diagnostics.value = AiBridgeDiagnostics(
                        errorKind = res.kind,
                        lastHttpStatus = res.statusCode,
                        lastErrorBody = res.rawBody,
                        lastTestSuccess = false,
                        lastTestSummary = null,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
            }
            _isBusy.value = false
        }
    }

    fun connectWebSocket(context: Context) {
        val appContext = context.applicationContext
        val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
        _deviceId.value = identity.deviceId
        AiBridgeClient.connectWebSocket(
            identity = identity,
            onState = { state, errorKind, statusCode, body ->
                lastWsState = state
                if (errorKind != null && errorKind != AiBridgeErrorKind.NONE) {
                    recordFailure(errorKind, statusCode, body)
                } else if (state is AiSessionState.ConnectedIdle) {
                    _diagnostics.value = _diagnostics.value.copy(
                        errorKind = AiBridgeErrorKind.NONE,
                        lastHttpStatus = statusCode,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                publishSessionState()
            },
            onToolMessage = { _ ->
                // Active connector processes incoming bridge frames.
                touchActiveLastUsed()
            },
        )
    }

    fun disconnectWebSocket() {
        AiBridgeClient.disconnectWebSocket {
            lastWsState = AiSessionState.Disconnected
            publishSessionState()
        }
    }

    fun terminateAll(context: Context) {
        init(context)
        val appContext = context.applicationContext
        val existing = _connectors.value
        scope.launch {
            val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
            existing.forEach { AiBridgeClient.revokeConnector(identity, it.bridgeConnectorId) }
        }
        AiDeviceKeyStore.clearAll(appContext)
        _connectors.value = emptyList()
        _connectorToken.value = ""
        _isConnectorMode.value = false
        _isSheetVisible.value = false
        activeWorkCount.set(0)
        clearVisualTarget()
        clearEphemeralData()
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONNECTOR_MODE, false)
            .apply()
        disconnectWebSocket()
        _diagnostics.value = AiBridgeDiagnostics(errorKind = AiBridgeErrorKind.NO_TOKEN)
    }

    fun setEphemeralData(data: String) {
        ephemeralFormData = data
    }

    fun getEphemeralData(): String? = ephemeralFormData

    fun clearEphemeralData() {
        ephemeralFormData = null
    }

    private fun publishSessionState() {
        _sessionState.value = when {
            activeWorkCount.get() > 0 && lastWsState !is AiSessionState.Disconnected -> AiSessionState.Working
            activeWorkCount.get() > 0 && !_isConnectorMode.value -> AiSessionState.Working
            else -> lastWsState
        }
    }

    private fun recordFailure(kind: AiBridgeErrorKind, statusCode: Int?, body: String?) {
        _diagnostics.value = _diagnostics.value.copy(
            errorKind = kind,
            lastHttpStatus = statusCode,
            lastErrorBody = body,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun touchActiveLastUsed() {
        val active = _connectors.value.firstOrNull { it.isActive && it.enabled } ?: return
        val updated = _connectors.value.map {
            if (it.id == active.id) it.copy(lastUsedAtMs = System.currentTimeMillis()) else it
        }
        _connectors.value = updated
        appContextRef?.let { AiDeviceKeyStore.saveConnectorsJson(it, serializeConnectors(updated)) }
    }

    private fun updateConnectors(context: Context, list: List<AiConnectorProfile>) {
        _connectors.value = list
        syncActiveTokenMirror()
        AiDeviceKeyStore.saveConnectorsJson(context, serializeConnectors(list))
    }

    private fun syncActiveTokenMirror() {
        val active = _connectors.value.firstOrNull { it.isActive && it.enabled }
            ?: _connectors.value.firstOrNull { it.enabled }
        _connectorToken.value = active?.token.orEmpty()
    }

    private fun serializeConnectors(list: List<AiConnectorProfile>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("providerLabel", item.providerLabel)
                    .put("token", item.token)
                    .put("bridgeConnectorId", item.bridgeConnectorId ?: "")
                    .put("state", item.state.tag)
                    .put("lastUsedAtMs", item.lastUsedAtMs ?: -1L)
                    .put("enabled", item.enabled)
                    .put("isActive", item.isActive),
            )
        }
        return arr.toString()
    }

    private fun parseConnectors(raw: String?): List<AiConnectorProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val token = obj.optString("token")
                    if (!AiProtocolConstants.isValidBridgeToken(token)) continue
                    val used = obj.optLong("lastUsedAtMs", -1L).takeIf { it > 0L }
                    add(
                        AiConnectorProfile(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = obj.optString("name", "Connector"),
                            providerLabel = obj.optString("providerLabel", "Custom AI"),
                            token = token,
                            bridgeConnectorId = obj.optString("bridgeConnectorId").ifBlank { null },
                            state = AiConnectorLifecycleState.fromTag(obj.optString("state")),
                            lastUsedAtMs = used,
                            enabled = obj.optBoolean("enabled", true),
                            isActive = obj.optBoolean("isActive", false),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
