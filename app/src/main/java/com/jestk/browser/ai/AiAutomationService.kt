package com.jestk.browser.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.jestk.browser.R
import com.jestk.browser.ui.MainActivity

/**
 * Keeps the browser process alive during user-initiated AI automation while minimized
 * or when the screen turns off (Android 15/16 `specialUse` foreground service).
 *
 * - Never creates a headless WebView: keeping this process alive preserves the Activity's WebView.
 * - `stopWithTask="false"` ensures `onTaskRemoved` fires when the owner swipes the app from Recents.
 * - Partial WakeLock is acquired ONLY around active tool execution, never held permanently.
 */
class AiAutomationService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP || !AiBrowserBridge.isAttached()) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }
        val notification = buildNotification(this)
        val startedOk = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.isSuccess
        if (!startedOk) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Safety fallback if the OS imposes a foreground service timeout.
        releaseAllWakeLocks()
        AiRunPauseController.pause()
        stopSelfCleanly()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Owner swiped NavAI away from Recents: inform bridge cleanly that the app is closed.
        releaseAllWakeLocks()
        AiReliabilityCore.setAppLifecycleState(AiAppLifecycleState.CLOSED)
        AiBridgeClient.notifyAppClosing()
        AiToolExecutor.cancelAll()
        AiRunPauseController.resume()
        stopSelfCleanly()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        releaseAllWakeLocks()
        super.onDestroy()
    }

    private fun stopSelfCleanly() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun buildNotification(context: Context): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_navai_service)
            .setContentTitle(context.getString(R.string.ai_service_notification_title))
            .setContentText(context.getString(R.string.ai_service_notification_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "navai_ai_automation"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_START = "com.navai.browser.action.START_AI_SERVICE"
        private const val ACTION_STOP = "com.navai.browser.action.STOP_AI_SERVICE"
        private const val MAX_WAKELOCK_MS = 60_000L

        @Volatile
        private var wakeLock: PowerManager.WakeLock? = null
        private val wakeLockLock = Any()

        fun start(context: Context) {
            // Avoid launching a foreground service from background or headless OS restarts (Android 12+).
            if (!AiBrowserBridge.isAttached()) return
            if (AiReliabilityCore.appLifecycleState() != AiAppLifecycleState.FOREGROUND) return
            runCatching {
                val intent = Intent(context, AiAutomationService::class.java).apply { action = ACTION_START }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            releaseAllWakeLocks()
            runCatching {
                val intent = Intent(context, AiAutomationService::class.java).apply { action = ACTION_STOP }
                context.startService(intent)
            }
        }

        /** Acquires a bounded partial wake lock strictly for the duration of an active tool call. */
        fun acquireExecutionWakeLock(context: Context?, timeoutMs: Long = MAX_WAKELOCK_MS) {
            val app = context?.applicationContext ?: return
            val bounded = timeoutMs.coerceIn(1_000L, MAX_WAKELOCK_MS)
            synchronized(wakeLockLock) {
                val wl = wakeLock ?: run {
                    val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
                    pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NavAI:ToolExec").apply {
                        setReferenceCounted(true)
                    }.also { wakeLock = it }
                }
                runCatching {
                    wl.acquire(bounded)
                    Log.d(TAG, "WakeLock acquired timeoutMs=$bounded")
                }
            }
        }

        fun releaseExecutionWakeLock() {
            synchronized(wakeLockLock) {
                val wl = wakeLock ?: return
                runCatching {
                    if (wl.isHeld) {
                        wl.release()
                        Log.d(TAG, "WakeLock released")
                    }
                }
            }
        }

        private fun releaseAllWakeLocks() {
            synchronized(wakeLockLock) {
                val wl = wakeLock ?: return
                runCatching {
                    while (wl.isHeld) wl.release()
                    Log.d(TAG, "WakeLock released (all)")
                }
                wakeLock = null
            }
        }

        private const val TAG = "AiAutomationService"

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.ai_service_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }
}
