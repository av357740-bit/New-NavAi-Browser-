package com.jestk.browser.ai

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages encrypted multi-connector configuration, live WebSocket session state,
 * strict revoke persistence (SHA-256 hashes in Keystore), automation speed mode,
 * visual cursor/highlight state, and RAM-only form memory.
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

    private val _automationSpeed = MutableStateFlow(AiAutomationSpeed.NORMAL)
    val automationSpeed: StateFlow<AiAutomationSpeed> = _automationSpeed.asStateFlow()

    private val _speedInstruction = MutableStateFlow("")
    val speedInstruction: StateFlow<String> = _speedInstruction.asStateFlow()

    private val _visualTarget = MutableStateFlow<AiVisualTarget?>(null)
    val visualTarget: StateFlow<AiVisualTarget?> = _visualTarget.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()
    private val _verifiedConnectorKeys = MutableStateFlow<Set<String>>(emptySet())
    val verifiedConnectorKeys: StateFlow<Set<String>> = _verifiedConnectorKeys.asStateFlow()

    private val activeWorkCount = AtomicInteger(0)

    @Volatile private var pendingVisualClear: Job? = null
    @Volatile private var lastWsState: AiSessionState = AiSessionState.Disconnected
    @Volatile private var ephemeralFormData: String? = null
    @Volatile private var appContextRef: Context? = null
    @Volatile private var revokedTokenHashes: Set<String> = emptySet()
    private var isInitialized = false

    fun init(context: Context) {
        val appContext = context.applicationContext
        appContextRef = appContext
        if (isInitialized) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val identity = AiDeviceKeyStore.getOrCreateIdentity(context)
        _deviceId.value = identity.deviceId
        revokedTokenHashes = AiDeviceKeyStore.loadRevokedTokenHashes(context)
        AiRunPauseController.init(context); AiScreenStateMonitor.start(appContext)
        _isAiEnabled.value = prefs.getBoolean(KEY_AI_ENABLED, false)
        _isConnectorMode.value = prefs.getBoolean(KEY_CONNECTOR_MODE, false)
        val savedSpeed = prefs.getString(KEY_SPEED_MODE, AiAutomationSpeed.NORMAL.tag)
        _automationSpeed.value = AiAutomationSpeed.entries.firstOrNull { it.tag == savedSpeed } ?: AiAutomationSpeed.NORMAL
        val loaded = AiConnectorPersistence.parse(AiDeviceKeyStore.loadConnectorsJson(context), revokedTokenHashes)
        val (stamped, didStamp) = AiConnectorAutoRevoke.stampMissingLastUsed(loaded, System.currentTimeMillis())
        _connectors.value = stamped
        if (didStamp) AiDeviceKeyStore.saveConnectorsJson(appContext, AiConnectorPersistence.serialize(stamped))
        syncActiveTokenMirror()
        isInitialized = true
        enforceInactivityAutoRevoke(appContext)
        // Never open a headless zombie socket before MainActivity attaches AiBrowserBridge.
        if (_isAiEnabled.value && _isConnectorMode.value && hasActiveUsableConnector() && AiBrowserBridge.isAttached()) connectWebSocket(appContext)
    }
    fun onBrowserAttached(context: Context) {
        appContextRef = context.applicationContext
        AiBridgeLifecycleHooks.onBrowserAttached(context, isInitialized, _isAiEnabled.value && _isConnectorMode.value && hasActiveUsableConnector()) { connectWebSocket(it) }
    }
    fun onBrowserDetached() { AiBridgeLifecycleHooks.onBrowserDetached(isInitialized, ::disconnectWebSocket) }
    fun openSheet() { if (_isAiEnabled.value) _isSheetVisible.value = true }
    fun closeSheet() { _isSheetVisible.value = false }
    fun updateVisualTarget(target: AiVisualTarget?) {
        if (target == null) return
        pendingVisualClear?.cancel(); pendingVisualClear = null
        _visualTarget.value = target
    }
    fun clearVisualTarget() { pendingVisualClear?.cancel(); pendingVisualClear = null; _visualTarget.value = null }

    /** Keeps the cursor visible smoothly between back-to-back tool steps before fading out when idle. */
    fun scheduleClearVisualTarget(delayMs: Long = 2_400L) {
        pendingVisualClear?.cancel()
        pendingVisualClear = scope.launch {
            delay(delayMs)
            if (activeWorkCount.get() == 0 && _sessionState.value !is AiSessionState.Working) _visualTarget.value = null
        }
    }

    fun beginWork() {
        pendingVisualClear?.cancel(); pendingVisualClear = null; AiActionBannerController.markWorkStarted()
        if (activeWorkCount.incrementAndGet() == 1) appContextRef?.let { AiAutomationService.start(it) }
        touchActiveLastUsed(); publishSessionState()
    }
    fun endWork() {
        while (true) {
            val current = activeWorkCount.get()
            if (current <= 0) break
            if (activeWorkCount.compareAndSet(current, current - 1)) {
                if (current == 1) {
                    appContextRef?.let { AiAutomationService.stop(it) }
                    AiActionBannerController.scheduleRunIdle()
                }
                break
            }
        }
        publishSessionState()
    }

    fun isTokenRevoked(token: String?): Boolean =
        !token.isNullOrBlank() && revokedTokenHashes.contains(AiDeviceKeyStore.hashToken(token))

    fun markConnectorVerifiedWorking(connectorKey: String?) {
        val key = connectorKey?.trim().orEmpty()
        if (key.isNotEmpty() && key !in _verifiedConnectorKeys.value) _verifiedConnectorKeys.value += key
    }

    fun markActiveConnectorVerifiedWorking() {
        val active = _connectors.value.firstOrNull { it.isActive && it.enabled && it.state == AiConnectorLifecycleState.ACTIVE } ?: return
        markConnectorVerifiedWorking(active.bridgeConnectorId ?: active.id)
    }

    fun isConnectorConnectedAndWorking(profile: AiConnectorProfile, sessionState: AiSessionState, verifiedKeys: Set<String>): Boolean {
        if (!profile.enabled || profile.state != AiConnectorLifecycleState.ACTIVE) return false
        if (sessionState !is AiSessionState.ConnectedIdle && sessionState !is AiSessionState.Working) return false
        return verifiedKeys.contains(profile.id) || (!profile.bridgeConnectorId.isNullOrBlank() && verifiedKeys.contains(profile.bridgeConnectorId))
    }

    fun setAutomationSpeed(context: Context, speed: AiAutomationSpeed) {
        init(context)
        _automationSpeed.value = speed
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SPEED_MODE, speed.tag).apply()
    }

    fun setSpeedInstruction(context: Context, instruction: String) {
        _speedInstruction.value = instruction
        AiAutomationSpeed.fromInstruction(instruction)?.let { setAutomationSpeed(context, it) }
    }

    fun setAiEnabled(context: Context, enabled: Boolean) {
        init(context)
        _isAiEnabled.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AI_ENABLED, enabled).apply()
        if (!enabled) {
            _isSheetVisible.value = false
            activeWorkCount.set(0)
            AiRunPauseController.resume()
            clearEphemeralData()
            clearVisualTarget(); AiActionBannerController.forceIdle()
            disconnectWebSocket()
        } else if (_isConnectorMode.value && hasActiveUsableConnector()) {
            connectWebSocket(context)
        }
    }

    fun setConnectorMode(context: Context, enabled: Boolean) {
        init(context)
        _isConnectorMode.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_CONNECTOR_MODE, enabled).apply()
        if (enabled && _isAiEnabled.value && hasActiveUsableConnector()) {
            connectWebSocket(context)
        } else {
            activeWorkCount.set(0)
            _verifiedConnectorKeys.value = emptySet()
            AiRunPauseController.resume(); AiActionBannerController.forceIdle()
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
                    if (isTokenRevoked(created.token)) {
                        recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, res.statusCode, "token_revoked")
                        _isBusy.value = false
                        return@launch
                    }
                    val shouldActivate = _connectors.value.none {
                        it.isActive && it.state != AiConnectorLifecycleState.REVOKED
                    }
                    val profile = AiConnectorProfile(
                        id = UUID.randomUUID().toString(), name = name.trim().ifBlank { "Connector ${_connectors.value.size + 1}" },
                        providerLabel = providerLabel.trim().ifBlank { "Custom AI" }, token = created.token,
                        bridgeConnectorId = created.bridgeConnectorId, state = created.state,
                        lastUsedAtMs = System.currentTimeMillis(), enabled = true, isActive = shouldActivate,
                    )
                    updateConnectors(appContext, _connectors.value + profile)
                    _diagnostics.value = AiBridgeDiagnostics(errorKind = AiBridgeErrorKind.NONE, lastHttpStatus = res.statusCode, updatedAtMs = System.currentTimeMillis())
                    if (_isAiEnabled.value && _isConnectorMode.value) connectWebSocket(appContext)
                }
                is AiBridgeClient.BridgeResult.Failure -> recordFailure(res.kind, res.statusCode, res.rawBody)
            }
            _isBusy.value = false
        }
    }

    fun setActiveConnector(context: Context, connectorId: String): Boolean {
        init(context)
        val target = _connectors.value.find { it.id == connectorId } ?: return false
        if (target.state == AiConnectorLifecycleState.REVOKED || isTokenRevoked(target.token)) {
            recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, null, "token_revoked")
            return false
        }
        val appContext = context.applicationContext
        val updated = _connectors.value.map {
            if (it.state == AiConnectorLifecycleState.REVOKED) it
            else it.copy(isActive = it.id == connectorId, enabled = if (it.id == connectorId) true else it.enabled)
        }
        updateConnectors(appContext, updated)
        if (_isAiEnabled.value && _isConnectorMode.value) connectWebSocket(appContext)
        return true
    }

    fun setConnectorEnabled(context: Context, connectorId: String, enabled: Boolean) {
        init(context)
        val target = _connectors.value.find { it.id == connectorId } ?: return
        if (target.state == AiConnectorLifecycleState.REVOKED && enabled) {
            recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, null, "token_revoked")
            return
        }
        val appContext = context.applicationContext
        val updated = _connectors.value.map { item ->
            if (item.id == connectorId) item.copy(enabled = enabled, isActive = if (!enabled) false else item.isActive)
            else item
        }
        updateConnectors(appContext, updated)
        if (!enabled) {
            clearVerifiedFor(target)
            if (target.isActive) disconnectWebSocket()
        }
    }

    fun rotateConnector(context: Context, connectorId: String) {
        init(context)
        val target = _connectors.value.find { it.id == connectorId } ?: return
        if (target.state == AiConnectorLifecycleState.REVOKED) {
            recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, null, "token_revoked")
            return
        }
        _isBusy.value = true
        val appContext = context.applicationContext
        scope.launch {
            val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
            when (val created = AiBridgeClient.createConnector(identity, target.name, target.providerLabel)) {
                is AiBridgeClient.BridgeResult.Success -> {
                    if (isTokenRevoked(created.value.token)) {
                        recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, created.statusCode, "token_revoked")
                        _isBusy.value = false
                        return@launch
                    }
                    persistRevokedHash(appContext, target.token)
                    clearVerifiedFor(target)
                    AiBridgeClient.revokeConnector(identity, target.bridgeConnectorId)
                    val updated = _connectors.value.map { item ->
                        if (item.id == connectorId) item.copy(
                            token = created.value.token, bridgeConnectorId = created.value.bridgeConnectorId,
                            state = created.value.state, lastUsedAtMs = System.currentTimeMillis(),
                        ) else item
                    }
                    updateConnectors(appContext, updated)
                    _diagnostics.value = AiBridgeDiagnostics(errorKind = AiBridgeErrorKind.NONE, lastHttpStatus = created.statusCode, updatedAtMs = System.currentTimeMillis())
                    if (target.isActive && _isAiEnabled.value && _isConnectorMode.value) connectWebSocket(appContext, force = true)
                }
                is AiBridgeClient.BridgeResult.Failure -> recordFailure(created.kind, created.statusCode, created.rawBody)
            }
            _isBusy.value = false
        }
    }

    /**
     * Strict revoke: calls DELETE on bridge, permanently records SHA-256 hash in Keystore,
     * wipes token, marks row REVOKED (kept grey in UI), and closes socket ONLY if active.
     */
    fun revokeConnector(context: Context, connectorId: String) {
        init(context)
        val target = _connectors.value.find { it.id == connectorId } ?: return
        if (target.state == AiConnectorLifecycleState.REVOKED) return
        val appContext = context.applicationContext
        persistRevokedHash(appContext, target.token)
        val updated = _connectors.value.map { item ->
            if (item.id == connectorId) item.copy(token = "", state = AiConnectorLifecycleState.REVOKED, enabled = false, isActive = false)
            else item
        }
        updateConnectors(appContext, updated)
        clearVerifiedFor(target)
        if (target.isActive) {
            activeWorkCount.set(0)
            AiRunPauseController.resume()
            disconnectWebSocket()
            recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, null, "token_revoked")
        }
        scope.launch {
            val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
            AiBridgeClient.revokeConnector(identity, target.bridgeConnectorId)
        }
    }

    /** Revokes an active row (keeping it grey); deletes an already-revoked grey row while keeping its hash blocked. */
    fun deleteConnector(context: Context, connectorId: String) {
        init(context)
        val target = _connectors.value.find { it.id == connectorId } ?: return
        if (target.state != AiConnectorLifecycleState.REVOKED) {
            revokeConnector(context, connectorId)
            return
        }
        updateConnectors(context.applicationContext, _connectors.value.filterNot { it.id == connectorId })
    }

    fun testActiveConnector(context: Context) {
        init(context)
        enforceInactivityAutoRevoke(context.applicationContext)
        val activeToken = _connectorToken.value
        if (isTokenRevoked(activeToken)) { recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, null, "token_revoked"); return }
        _isBusy.value = true
        scope.launch {
            when (val res = AiBridgeClient.testAuthenticatedConnection(activeToken)) {
                is AiBridgeClient.BridgeResult.Success -> {
                    touchActiveLastUsed()
                    _connectors.value.firstOrNull { it.token == activeToken }?.let { markConnectorVerifiedWorking(it.bridgeConnectorId ?: it.id) }
                    _diagnostics.value = AiBridgeDiagnostics(
                        errorKind = AiBridgeErrorKind.NONE, lastHttpStatus = res.statusCode,
                        lastTestSuccess = true, lastTestSummary = res.value,
                        reconnectAttempt = AiBridgeClient.reconnectAttemptCount(), updatedAtMs = System.currentTimeMillis(),
                    )
                }
                is AiBridgeClient.BridgeResult.Failure -> _diagnostics.value = AiBridgeDiagnostics(
                    errorKind = res.kind, lastHttpStatus = res.statusCode, lastErrorBody = res.rawBody,
                    lastTestSuccess = false, reconnectAttempt = AiBridgeClient.reconnectAttemptCount(), updatedAtMs = System.currentTimeMillis(),
                )
            }
            _isBusy.value = false
        }
    }

    fun connectWebSocket(context: Context, force: Boolean = false) {
        init(context)
        val appContext = context.applicationContext
        enforceInactivityAutoRevoke(appContext)
        val active = _connectors.value.firstOrNull { it.isActive && it.enabled }
        if (active != null && (active.state == AiConnectorLifecycleState.REVOKED || isTokenRevoked(active.token))) {
            recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, null, "token_revoked"); return
        }
        if (active == null && _connectors.value.isNotEmpty() && _connectors.value.all { it.state == AiConnectorLifecycleState.REVOKED }) {
            recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, null, "token_revoked"); return
        }
        val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
        _deviceId.value = identity.deviceId
        AiBridgeClient.connectWebSocket(
            identity = identity,
            onState = { state, errorKind, statusCode, body ->
                lastWsState = state
                if (state is AiSessionState.Disconnected) _verifiedConnectorKeys.value = emptySet()
                if (errorKind != null && errorKind != AiBridgeErrorKind.NONE) recordFailure(errorKind, statusCode, body)
                else if (state is AiSessionState.ConnectedIdle) _diagnostics.value = _diagnostics.value.copy(
                    errorKind = AiBridgeErrorKind.NONE, lastHttpStatus = statusCode,
                    reconnectAttempt = 0, updatedAtMs = System.currentTimeMillis(),
                )
                publishSessionState()
            },
            onToolMessage = { frame -> if (AiToolRouter.handle(frame)) touchActiveLastUsed() },
            onReconnectScheduled = { attempt ->
                _diagnostics.value = _diagnostics.value.copy(reconnectAttempt = attempt, updatedAtMs = System.currentTimeMillis())
            },
            force = force,
        )
    }

    fun disconnectWebSocket() {
        _verifiedConnectorKeys.value = emptySet(); AiActionBannerController.forceIdle()
        appContextRef?.let { AiAutomationService.stop(it) }
        AiBridgeClient.disconnectWebSocket { lastWsState = AiSessionState.Disconnected; publishSessionState() }
    }

    fun incrementActiveCallCount() {
        val active = _connectors.value.firstOrNull { it.isActive && it.enabled && it.state != AiConnectorLifecycleState.REVOKED } ?: return
        val updated = _connectors.value.map { if (it.id == active.id) it.copy(callCount = it.callCount + 1L, lastUsedAtMs = System.currentTimeMillis()) else it }
        _connectors.value = updated
        appContextRef?.let { AiDeviceKeyStore.saveConnectorsJson(it, AiConnectorPersistence.serialize(updated)) }
    }

    fun terminateAll(context: Context) {
        init(context)
        val appContext = context.applicationContext
        val existing = _connectors.value
        existing.forEach { if (it.token.isNotBlank()) persistRevokedHash(appContext, it.token) }
        scope.launch {
            val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
            existing.forEach { AiBridgeClient.revokeConnector(identity, it.bridgeConnectorId) }
        }
        AiDeviceKeyStore.clearAll(appContext); AiReliabilityCore.resetForTests(); AiWorkflowCheckpoints.clear()
        _connectors.value = emptyList(); _verifiedConnectorKeys.value = emptySet(); _connectorToken.value = ""
        _isConnectorMode.value = false; _isSheetVisible.value = false; activeWorkCount.set(0)
        AiRunPauseController.resume(); clearVisualTarget(); clearEphemeralData(); AiActionBannerController.forceIdle()
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_CONNECTOR_MODE, false).apply()
        disconnectWebSocket()
        _diagnostics.value = AiBridgeDiagnostics(errorKind = AiBridgeErrorKind.TOKEN_REVOKED)
    }

    fun setEphemeralData(data: String) { ephemeralFormData = data }
    fun getEphemeralData(): String? = ephemeralFormData
    fun clearEphemeralData() { ephemeralFormData = null }

    /** Permanently revokes any connector idle for 30+ days so old tokens can never reconnect. */
    private fun enforceInactivityAutoRevoke(context: Context) {
        val expired = AiConnectorAutoRevoke.findExpired(_connectors.value, System.currentTimeMillis())
        if (expired.isEmpty()) return
        val appContext = context.applicationContext
        expired.forEach { if (it.token.isNotBlank()) persistRevokedHash(appContext, it.token); clearVerifiedFor(it) }
        val wasActiveRevoked = expired.any { it.isActive }
        updateConnectors(appContext, AiConnectorAutoRevoke.applyPermanentRevoke(_connectors.value, expired.map { it.id }.toSet()))
        if (wasActiveRevoked) {
            activeWorkCount.set(0); AiRunPauseController.resume(); disconnectWebSocket()
            recordFailure(AiBridgeErrorKind.TOKEN_REVOKED, null, "auto_revoked_inactive_30d")
        }
        scope.launch {
            val identity = AiDeviceKeyStore.getOrCreateIdentity(appContext)
            expired.forEach { AiBridgeClient.revokeConnector(identity, it.bridgeConnectorId) }
        }
    }

    private fun clearVerifiedFor(profile: AiConnectorProfile) { _verifiedConnectorKeys.value -= setOfNotNull(profile.id, profile.bridgeConnectorId) }
    private fun hasActiveUsableConnector(): Boolean = _connectors.value.any { it.enabled && it.state != AiConnectorLifecycleState.REVOKED }
    private fun persistRevokedHash(context: Context, token: String) {
        if (token.isBlank()) return
        revokedTokenHashes = revokedTokenHashes + AiDeviceKeyStore.hashToken(token)
        AiDeviceKeyStore.saveRevokedTokenHashes(context, revokedTokenHashes)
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
            errorKind = kind, lastHttpStatus = statusCode, lastErrorBody = body,
            lastTestSuccess = null,
            reconnectAttempt = AiBridgeClient.reconnectAttemptCount(), updatedAtMs = System.currentTimeMillis(),
        )
    }
    private fun touchActiveLastUsed() {
        val active = _connectors.value.firstOrNull { it.isActive && it.enabled && it.state != AiConnectorLifecycleState.REVOKED } ?: return
        val updated = _connectors.value.map { if (it.id == active.id) it.copy(lastUsedAtMs = System.currentTimeMillis()) else it }
        _connectors.value = updated
        appContextRef?.let { AiDeviceKeyStore.saveConnectorsJson(it, AiConnectorPersistence.serialize(updated)) }
    }
    private fun updateConnectors(context: Context, list: List<AiConnectorProfile>) {
        _connectors.value = list; syncActiveTokenMirror()
        AiDeviceKeyStore.saveConnectorsJson(context, AiConnectorPersistence.serialize(list))
    }
    private fun syncActiveTokenMirror() {
        val active = _connectors.value.firstOrNull { it.isActive && it.enabled && it.state != AiConnectorLifecycleState.REVOKED }
            ?: _connectors.value.firstOrNull { it.enabled && it.state != AiConnectorLifecycleState.REVOKED }
        _connectorToken.value = active?.token.orEmpty()
    }
}
