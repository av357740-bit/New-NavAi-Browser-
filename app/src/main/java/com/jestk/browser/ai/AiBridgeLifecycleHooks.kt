package com.jestk.browser.ai

import android.content.Context
import android.os.PowerManager

/** Handles browser UI attach/detach transitions so the AI bridge never runs as a headless zombie socket. */
internal object AiBridgeLifecycleHooks {

    fun onBrowserAttached(context: Context, isStoreReady: Boolean, shouldConnect: Boolean, connect: (Context) -> Unit) {
        if (!isStoreReady) return
        val appContext = context.applicationContext
        val screenOn = (appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
        val state = if (screenOn) AiAppLifecycleState.FOREGROUND else AiAppLifecycleState.SCREEN_OFF
        AiReliabilityCore.setAppLifecycleState(state)
        if (shouldConnect) {
            connect(appContext)
            AiBridgeClient.notifyAppState(state)
        }
    }

    fun onBrowserDetached(isStoreReady: Boolean, disconnect: () -> Unit) {
        if (!isStoreReady) return
        AiReliabilityCore.setAppLifecycleState(AiAppLifecycleState.CLOSED)
        AiBridgeClient.notifyAppState(AiAppLifecycleState.CLOSED)
        disconnect()
    }
}
