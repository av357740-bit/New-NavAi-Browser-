package com.jestk.browser.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicInteger

/**
 * High-level connection and execution state for the optional AI connector.
 * Drives the top-edge cyan indicator without leaking sensitive form details.
 */
sealed interface AiSessionState {
    data object Disconnected : AiSessionState
    data object ConnectedIdle : AiSessionState
    data object Working : AiSessionState
}

/**
 * Manages configuration and ephemeral memory for NavAI AI Form Automation.
 *
 * Privacy Invariants:
 * - Default state is strictly OFF.
 * - Form values are kept ONLY in RAM during active execution and cleared immediately.
 * - No typed values are ever logged, persisted to disk, or sent to telemetry.
 */
object AiConnectorStore {

    /** The single constant endpoint for the owner's AI Connector worker. */
    const val CONNECTOR_ENDPOINT = "https://navai-browser.av357740.workers.dev"

    private const val PREFS_NAME = "navai_ai_preferences"
    private const val KEY_AI_ENABLED = "ai_automation_enabled"
    private const val KEY_CONNECTOR_MODE = "ai_connector_mode_enabled"
    private const val KEY_CONNECTOR_TOKEN = "ai_connector_token"

    private val _isAiEnabled = MutableStateFlow(false)
    val isAiEnabled: StateFlow<Boolean> = _isAiEnabled.asStateFlow()

    private val _isConnectorMode = MutableStateFlow(false)
    val isConnectorMode: StateFlow<Boolean> = _isConnectorMode.asStateFlow()

    private val _connectorToken = MutableStateFlow("")
    val connectorToken: StateFlow<String> = _connectorToken.asStateFlow()

    private val _isSheetVisible = MutableStateFlow(false)
    val isSheetVisible: StateFlow<Boolean> = _isSheetVisible.asStateFlow()

    private val _sessionState = MutableStateFlow<AiSessionState>(AiSessionState.Disconnected)
    val sessionState: StateFlow<AiSessionState> = _sessionState.asStateFlow()

    private val activeWorkCount = AtomicInteger(0)

    /** Ephemeral in-memory storage for active form automation task (cleared after execution). */
    @Volatile
    private var ephemeralFormData: String? = null

    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isAiEnabled.value = prefs.getBoolean(KEY_AI_ENABLED, false)
        _isConnectorMode.value = prefs.getBoolean(KEY_CONNECTOR_MODE, false)
        _connectorToken.value = prefs.getString(KEY_CONNECTOR_TOKEN, "") ?: ""
        isInitialized = true
        refreshSessionState()
    }

    fun openSheet() {
        if (_isAiEnabled.value) {
            _isSheetVisible.value = true
        }
    }

    fun closeSheet() {
        _isSheetVisible.value = false
    }

    fun beginWork() {
        activeWorkCount.incrementAndGet()
        refreshSessionState()
    }

    fun endWork() {
        while (true) {
            val current = activeWorkCount.get()
            if (current <= 0) break
            if (activeWorkCount.compareAndSet(current, current - 1)) break
        }
        refreshSessionState()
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
        }
        refreshSessionState()
    }

    fun setConnectorMode(context: Context, enabled: Boolean) {
        init(context)
        _isConnectorMode.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONNECTOR_MODE, enabled)
            .apply()
        if (enabled && _connectorToken.value.isEmpty()) {
            rotateToken(context)
        } else {
            if (!enabled) activeWorkCount.set(0)
            refreshSessionState()
        }
    }

    fun rotateToken(context: Context): String {
        init(context)
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val random = SecureRandom()
        val newToken = "navai_" + (1..32).map { chars[random.nextInt(chars.length)] }.joinToString("")
        _connectorToken.value = newToken
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONNECTOR_TOKEN, newToken)
            .apply()
        refreshSessionState()
        return newToken
    }

    fun terminateConnector(context: Context) {
        init(context)
        _connectorToken.value = ""
        _isConnectorMode.value = false
        _isSheetVisible.value = false
        activeWorkCount.set(0)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONNECTOR_MODE, false)
            .putString(KEY_CONNECTOR_TOKEN, "")
            .apply()
        clearEphemeralData()
        refreshSessionState()
    }

    private fun refreshSessionState() {
        val connected = _isAiEnabled.value && _isConnectorMode.value && _connectorToken.value.isNotEmpty()
        _sessionState.value = when {
            !connected -> AiSessionState.Disconnected
            activeWorkCount.get() > 0 -> AiSessionState.Working
            else -> AiSessionState.ConnectedIdle
        }
    }

    /**
     * Stores form automation JSON in RAM only.
     */
    fun setEphemeralData(data: String) {
        ephemeralFormData = data
    }

    fun getEphemeralData(): String? = ephemeralFormData

    /**
     * Wipes any form automation data from RAM. Must be called in a finally block after filling.
     */
    fun clearEphemeralData() {
        ephemeralFormData = null
    }
}
