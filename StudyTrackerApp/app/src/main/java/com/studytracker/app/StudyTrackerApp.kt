package com.studytracker.app

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import androidx.core.content.ContextCompat

/**
 * Application entry point - extra real-time refresh triggers.
 *
 * The widgets already refresh every 30 minutes (updatePeriodMillis) and when the
 * screen turns on. This class adds two more safe triggers so the widgets pick up
 * changes sooner:
 *   1. when the app is opened / comes to the foreground (activity lifecycle), and
 *   2. when the network becomes available again (ConnectivityManager callback).
 *
 * android.intent.action.SCREEN_ON cannot be declared in the manifest on modern
 * Android (the platform blocks it), so it is registered DYNAMICALLY here.
 * Everything is wrapped in try/catch and throttled, so a failure can never crash
 * the app or hammer the server.
 */
class StudyTrackerApp : Application() {

    // Throttle: many triggers in a row (foreground + network + ...) must not
    // hammer the server.
    @Volatile private var lastAutoRefresh = 0L
    private val minGapMs = 15_000L

    private fun autoRefresh(ctx: Context) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastAutoRefresh < minGapMs) return
            lastAutoRefresh = now
            Thread {
                try {
                    WidgetData.refreshAndUpdate(ctx.applicationContext)
                } catch (e: Exception) {
                    // ignore - widgets keep their last good state
                }
            }.start()
        } catch (e: Exception) {
        }
    }

    /** Trigger 1 (kept from before): the phone screen turns on. */
    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent?) {
            if (i?.action != Intent.ACTION_SCREEN_ON) return
            val pending = goAsync()
            Thread {
                try {
                    WidgetData.refreshAndUpdate(c.applicationContext)
                } catch (e: Exception) {
                    // ignore - widgets keep their last good state
                } finally {
                    pending.finish()
                }
            }.start()
        }
    }

    /** Trigger 2 (new): the app is opened / comes to the foreground. */
    private val activityCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            autoRefresh(activity)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
        override fun onActivityResumed(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    }

    /** Trigger 3 (new): the network becomes available again. */
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            autoRefresh(this@StudyTrackerApp)
        }
    }

    override fun onCreate() {
        super.onCreate()

        // Trigger 1: screen on (registered dynamically).
        try {
            val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
            try {
                ContextCompat.registerReceiver(
                    this, screenOnReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED
                )
            } catch (e: Exception) {
                try {
                    registerReceiver(screenOnReceiver, filter)
                } catch (e2: Exception) {
                }
            }
        } catch (e: Exception) {
        }

        // Trigger 2: foreground.
        try {
            registerActivityLifecycleCallbacks(activityCallbacks)
        } catch (e: Exception) {
        }

        // Trigger 3: network available again.
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(networkCallback)
        } catch (e: Exception) {
        }

        // Initialize Smart Notification Channels, periodic watcher & Clock alarms
        try {
            AlarmNotifier.ensureChannel(this)
            SmartNotificationEngine.ensureChannels(this)
            SmartNotificationEngine.schedulePeriodicWatcher(this)
            SmartNotificationEngine.scheduleClockItems(this)
            WidgetData.scheduleMidnightWidgetRefresh(this)
        } catch (_: Exception) {
        }
    }
}
