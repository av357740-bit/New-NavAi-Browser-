package com.studytracker.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Puts every ClassMate alarm back on the queue after the phone restarts or after
 * the app is updated - the system forgets all alarms on both events.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent?) {
        try {
            when (intent?.action) {
                Intent.ACTION_BOOT_COMPLETED,
                "android.intent.action.QUICKBOOT_POWERON",
                "com.htc.intent.action.QUICKBOOT_POWERON",
                Intent.ACTION_MY_PACKAGE_REPLACED,
                "android.intent.action.LOCKED_BOOT_COMPLETED" -> {
                    try {
                        AlarmNotifier.ensureChannel(ctx.applicationContext)
                        SmartNotificationEngine.ensureChannels(ctx.applicationContext)
                    } catch (e: Exception) {
                    }
                    try {
                        ReminderScheduler.reschedule(ctx.applicationContext)
                        SmartNotificationEngine.scheduleClockItems(ctx.applicationContext)
                        SmartNotificationEngine.schedulePeriodicWatcher(ctx.applicationContext)
                        WidgetData.scheduleMidnightWidgetRefresh(ctx.applicationContext)
                        WidgetData.updateAllWidgets(ctx.applicationContext)
                    } catch (e: Exception) {
                    }
                }
                Intent.ACTION_DATE_CHANGED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> {
                    try {
                        val app = ctx.applicationContext
                        WidgetData.updateAllWidgets(app)
                        WidgetData.scheduleMidnightWidgetRefresh(app)
                        SmartNotificationEngine.scheduleClockItems(app)
                        ReminderScheduler.reschedule(app)
                    } catch (e: Exception) {
                    }
                }
                else -> {
                }
            }
        } catch (e: Exception) {
            // a boot receiver that throws would be reported as a crash
        }
    }
}
