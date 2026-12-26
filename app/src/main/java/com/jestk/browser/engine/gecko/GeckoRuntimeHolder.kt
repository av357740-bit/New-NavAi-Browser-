package com.jestk.browser.engine.gecko

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.MainThread
import org.mozilla.geckoview.GeckoRuntime
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "GeckoRuntimeHolder"

/**
 * Process-wide strict singleton owner for [GeckoRuntime].
 *
 * Mozilla GeckoView allows only one [GeckoRuntime] instance per Android process; creating a second
 * instance crashes the app. Keep all creation routed through [getOrCreate] or [warmupAsync].
 */
object GeckoRuntimeHolder {
    private val lock = Any()

    @Volatile
    private var instance: GeckoRuntime? = null

    @Volatile
    private var onShutdownListener: (() -> Unit)? = null

    private val warmupScheduled = AtomicBoolean(false)

    /** True once the single process-wide runtime has been initialized. */
    fun isInitialized(): Boolean = instance != null

    /** Registers a callback invoked if Gecko requests process shutdown. */
    fun setOnShutdownListener(listener: (() -> Unit)?) {
        onShutdownListener = listener
    }

    /** Returns the existing [GeckoRuntime] or creates it lazily on the main thread. */
    @MainThread
    fun getOrCreate(
        context: Context,
        configOverride: GeckoRuntimeConfig? = null,
    ): GeckoRuntime {
        instance?.let { return it }
        synchronized(lock) {
            instance?.let { return it }
            val appContext = context.applicationContext
            val isDebug = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            val config = configOverride ?: GeckoRuntimeConfig.forApp(isDebug = isDebug)
            val runtime = GeckoRuntime.create(appContext, config.toSettings())
            runtime.notifyTelemetryPrefChanged(config.telemetryEnabled)
            GeckoAdBlockerSync.applyToRuntime(runtime)
            runtime.setDelegate {
                Log.w(TAG, "GeckoRuntime signaled shutdown")
                synchronized(lock) {
                    instance = null
                    warmupScheduled.set(false)
                }
                onShutdownListener?.invoke()
            }
            instance = runtime
            Log.i(
                TAG,
                "Initialized GeckoRuntime (debug=$isDebug, extProcess=${config.extensionsProcessEnabled}, telemetry=${config.telemetryEnabled})",
            )
            return runtime
        }
    }

    /**
     * Posts lazy runtime creation to the main looper so cold start renders Home immediately
     * without blocking the first frame.
     */
    fun warmupAsync(context: Context) {
        if (instance != null || !warmupScheduled.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        Handler(Looper.getMainLooper()).post {
            runCatching { getOrCreate(appContext) }
                .onFailure { err ->
                    warmupScheduled.set(false)
                    Log.e(TAG, "GeckoRuntime async warmup failed", err)
                }
        }
    }

    /**
     * Returns the current runtime if already created, without initializing Gecko.
     */
    fun peek(): GeckoRuntime? = instance
}
