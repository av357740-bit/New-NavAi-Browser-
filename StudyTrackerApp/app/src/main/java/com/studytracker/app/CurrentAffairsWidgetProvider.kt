package com.studytracker.app

import android.appwidget.AppWidgetManager
import android.content.Context

/** 9th Resizable Home-Screen Widget: Today's Current Affairs (आज का करंट अफेयर). */
class CurrentAffairsWidgetProvider : BaseWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        try {
            WidgetData.scheduleMidnightWidgetRefresh(ctx)
        } catch (_: Exception) {
        }
        for (id in ids) {
            try {
                mgr.updateAppWidget(id, WidgetRenderer.currentAffairs(ctx, id))
            } catch (_: Exception) {
            }
        }
    }
}
