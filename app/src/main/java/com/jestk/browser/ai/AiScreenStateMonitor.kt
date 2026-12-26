package com.jestk.browser.ai

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Monitors device screen power state and network handoffs for AI automation reliability:
 * - Minimized app keeps working (`appState = "minimized"`).
 * - Screen OFF (`ACTION_SCREEN_OFF`) marks the browser unavailable (`appState = "screen_off"`),
 *   stops in-flight tools, and pauses automation.
 * - Screen ON (`ACTION_SCREEN_ON`) restores the previous state and resumes listening cleanly.
 * - Network handoff (Wi-Fi <-> 4G/5G) nudges the WebSocket to reconnect without waiting for timeout.
 */
object AiScreenStateMonitor {

    private val started = AtomicBoolean(false)

    @Volatile
    private var stateBeforeScreenOff: AiAppLifecycleState = AiAppLifecycleState.MINIMIZED

    @Volatile
    private var lastNetworkId: Long? = null

    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) {
            AiReliabilityCore.setAppLifecycleState(AiAppLifecycleState.SCREEN_OFF)
        }
        registerScreenReceiver(appContext)
        registerNetworkCallback(appContext)
    }

    /** Handles screen power transitions (public for deterministic unit testing). */
    fun onScreenPowerChanged(screenOn: Boolean) {
        if (!screenOn) {
            val current = AiReliabilityCore.appLifecycleState()
            if (current == AiAppLifecycleState.FOREGROUND || current == AiAppLifecycleState.MINIMIZED) {
                stateBeforeScreenOff = current
            }
            AiReliabilityCore.setAppLifecycleState(AiAppLifecycleState.SCREEN_OFF)
            AiBridgeClient.notifyAppState(AiAppLifecycleState.SCREEN_OFF)
            AiToolExecutor.cancelAll()
            AiBrowserBridge.appContext()?.let { AiAutomationService.stop(it) }
            if (AiConnectorStore.sessionState.value is AiSessionState.Working) {
                AiRunPauseController.pause()
            }
        } else {
            val current = AiReliabilityCore.appLifecycleState()
            if (current == AiAppLifecycleState.SCREEN_OFF) {
                val restored = if (stateBeforeScreenOff == AiAppLifecycleState.FOREGROUND) {
                    AiAppLifecycleState.MINIMIZED
                } else {
                    stateBeforeScreenOff
                }
                AiReliabilityCore.setAppLifecycleState(restored)
                AiBridgeClient.notifyAppState(restored)
            }
        }
    }

    private fun registerScreenReceiver(appContext: Context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> onScreenPowerChanged(screenOn = false)
                    Intent.ACTION_SCREEN_ON -> {
                        onScreenPowerChanged(screenOn = true)
                        ctx?.let { reconnectIfNeeded(it.applicationContext) }
                    }
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    private fun registerNetworkCallback(appContext: Context) {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val handle = network.networkHandle
                val prev = lastNetworkId
                lastNetworkId = handle
                if (prev != null && prev != handle && AiReliabilityCore.isScreenOn()) {
                    val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                    if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) {
                        reconnectIfNeeded(appContext)
                    }
                }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
    }

    private fun reconnectIfNeeded(appContext: Context) {
        if (!AiConnectorStore.isAiEnabled.value || !AiConnectorStore.isConnectorMode.value) return
        val wsState = AiConnectorStore.sessionState.value
        if (wsState is AiSessionState.Disconnected || wsState is AiSessionState.Stale) {
            AiConnectorStore.connectWebSocket(appContext, force = true)
        }
    }
}
