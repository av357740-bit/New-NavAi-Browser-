package com.studytracker.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

/** Builds the RemoteViews for every widget. Rows live in a scrolling ListView. */
object WidgetRenderer {

    // The single nearest/latest item is highlighted GREEN (was amber/gold).
    // Every other row stays white.
    private const val HIGHLIGHT = 0xFF34D399.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    private fun sp(ctx: Context, base: Float, kind: String = ""): Float =
        base * WidgetData.textScale(ctx, kind) / 100f

    private fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()

    private fun size(v: RemoteViews, id: Int, ctx: Context, base: Float, kind: String = "") {
        v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp(ctx, base, kind))
    }

    private fun cardRes(ctx: Context): Int = when {
        WidgetData.opacity(ctx) >= 90 -> R.drawable.widget_card_100
        WidgetData.opacity(ctx) >= 65 -> R.drawable.widget_card_75
        WidgetData.opacity(ctx) >= 45 -> R.drawable.widget_card_50
        else -> R.drawable.widget_card_30
    }

    private fun base(
        ctx: Context,
        title: String,
        tab: String,
        appWidgetId: Int = 0,
        deepLinkTab: String = tab
    ): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_card)
        val (minW, minH) = WidgetData.widgetSize(ctx, appWidgetId)
        val isNarrow = minW in 1..155
        val isShort = minH in 1..115
        val isVeryCompact = isNarrow || isShort

        v.setTextViewText(R.id.w_title, title)
        v.setTextViewText(R.id.w_credit, "Architected by Pravej Ahmad")
        size(v, R.id.w_title, ctx, if (isNarrow) 9f else 10f, tab)
        size(v, R.id.w_credit, ctx, 7f, tab)
        size(v, R.id.w_count, ctx, 9f, tab)
        size(v, R.id.w_updated, ctx, 9f, tab)
        size(v, R.id.w_empty, ctx, 11f, tab)
        v.setInt(R.id.w_root, "setBackgroundResource", cardRes(ctx))

        // Responsive card padding combining user's Card Density preset + live home-screen resize dimensions (API 31+ safe)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val basePadDp = when (WidgetData.cardDensity(ctx)) {
                "compact" -> 8
                "large" -> 18
                else -> 14
            }
            val padDp = if (isVeryCompact) basePadDp.coerceAtMost(7) else basePadDp
            val padPx = dp(ctx, padDp)
            v.setViewPadding(R.id.w_root, padPx, padPx, padPx, padPx)
        }

        // Hide secondary chrome when shrunk very small so primary text/tasks never clip
        v.setViewVisibility(R.id.w_updated, if (isNarrow) View.GONE else View.VISIBLE)
        v.setViewVisibility(R.id.w_credit, if (isVeryCompact) View.GONE else View.VISIBLE)

        // refresh icon: spins while a refresh is running, otherwise shows the last update time
        if (WidgetData.isRefreshing(ctx)) {
            v.setImageViewResource(R.id.w_refresh, R.drawable.ic_refresh_spin)
            v.setTextViewText(R.id.w_updated, "Refreshing...")
        } else {
            v.setImageViewResource(R.id.w_refresh, R.drawable.ic_refresh)
            v.setTextViewText(R.id.w_updated, WidgetData.lastUpdateLabel(ctx))
        }
        v.setOnClickPendingIntent(R.id.w_refresh, WidgetData.refreshPendingIntent(ctx, 42))
        // Tapping the card opens the app on THIS widget's own page (deep link),
        // not just the home screen.
        WidgetData.openAppPendingIntent(ctx, deepLinkTab)?.let { v.setOnClickPendingIntent(R.id.w_root, it) }

        listOf(R.id.w_big, R.id.w_sub, R.id.w_bar, R.id.w_count, R.id.w_graph)
            .forEach { v.setViewVisibility(it, View.GONE) }
        v.setTextViewText(R.id.w_empty, "")
        return v
    }

    /** Wires the scrolling list for this widget with a unique per-instance URI. */
    fun applyList(ctx: Context, v: RemoteViews, kind: String, appWidgetId: Int = 0) {
        val intent = Intent(ctx, WidgetListService::class.java)
            .setData(Uri.parse("st://$kind/$appWidgetId"))
            .putExtra("kind", kind)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        v.setRemoteAdapter(R.id.w_list, intent)
        v.setEmptyView(R.id.w_list, R.id.w_empty)
        v.setPendingIntentTemplate(R.id.w_list, WidgetData.tickTemplate(ctx))
    }

    private fun big(ctx: Context, v: RemoteViews, text: String?, kind: String, color: Int = WHITE, appWidgetId: Int = 0) {
        if (text.isNullOrBlank()) return
        val (minW, minH) = WidgetData.widgetSize(ctx, appWidgetId)
        val baseSp = if (minW in 1..155 || minH in 1..105) 15f else 18f
        size(v, R.id.w_big, ctx, baseSp, kind)
        v.setTextColor(R.id.w_big, color)
        v.setTextViewText(R.id.w_big, text)
        v.setViewVisibility(R.id.w_big, View.VISIBLE)
    }

    private fun sub(ctx: Context, v: RemoteViews, text: String?, kind: String) {
        if (text.isNullOrBlank()) return
        size(v, R.id.w_sub, ctx, 11f, kind)
        v.setTextViewText(R.id.w_sub, text)
        v.setViewVisibility(R.id.w_sub, View.VISIBLE)
    }

    private fun empty(ctx: Context, v: RemoteViews, text: String, kind: String) {
        size(v, R.id.w_empty, ctx, 11f, kind)
        v.setTextViewText(R.id.w_empty, text)
    }

    /**
     * No cached data at all (fresh install / not signed in yet): show a clear
     * English message instead of a blank card. Returns true when it handled it.
     */
    private fun noData(ctx: Context, v: RemoteViews, kind: String, appWidgetId: Int = 0): Boolean {
        if (WidgetData.hasData(ctx)) return false
        big(ctx, v, "No data yet", kind, WHITE, appWidgetId)
        sub(ctx, v, "Open Study Tracker and sign in once", kind)
        empty(ctx, v, "No data yet - open the app and sign in once", kind)
        return true
    }

    private fun count(ctx: Context, v: RemoteViews, n: Int, kind: String) {
        if (n <= 0) return
        size(v, R.id.w_count, ctx, 9f, kind)
        v.setTextViewText(R.id.w_count, n.toString())
        v.setViewVisibility(R.id.w_count, View.VISIBLE)
    }

    private fun bar(ctx: Context, v: RemoteViews, pct: Int) {
        v.setProgressBar(R.id.w_bar, 100, pct.coerceIn(0, 100), false)
        v.setViewVisibility(R.id.w_bar, View.VISIBLE)
    }

    private val GRAPH_LABELS = intArrayOf(
        R.id.w_gl0, R.id.w_gl1, R.id.w_gl2, R.id.w_gl3, R.id.w_gl4, R.id.w_gl5, R.id.w_gl6
    )
    private val GRAPH_BARS = intArrayOf(
        R.id.w_gb0, R.id.w_gb1, R.id.w_gb2, R.id.w_gb3, R.id.w_gb4, R.id.w_gb5, R.id.w_gb6
    )
    private val GRAPH_PCTS = intArrayOf(
        R.id.w_gp0, R.id.w_gp1, R.id.w_gp2, R.id.w_gp3, R.id.w_gp4, R.id.w_gp5, R.id.w_gp6
    )

    /** Real last-7-days bar graph: 7 rows, each a horizontal bar set from real data. */
    private fun graph(ctx: Context, v: RemoteViews, kind: String) {
        val days = WidgetData.last7Days(ctx)
        v.setViewVisibility(R.id.w_graph, View.VISIBLE)
        for (i in 0 until 7) {
            val d = days.getOrNull(i) ?: continue
            // the graph labels follow the user's text-size setting too
            v.setTextViewTextSize(GRAPH_LABELS[i], TypedValue.COMPLEX_UNIT_SP, sp(ctx, 9f, kind))
            v.setTextViewTextSize(GRAPH_PCTS[i], TypedValue.COMPLEX_UNIT_SP, sp(ctx, 9f, kind))
            v.setTextViewText(GRAPH_LABELS[i], d.label)
            v.setProgressBar(GRAPH_BARS[i], 100, d.pct.coerceIn(0, 100), false)
            v.setTextViewText(GRAPH_PCTS[i], "${d.pct}%")
        }
    }

    // ---------------------------------------------------------------- Day
    fun day(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "day"
        val v = base(ctx, "DAY", kind, appWidgetId)
        val s = WidgetData.study(ctx)
        val name = s?.optJSONObject("settings")?.optString("studentName", "") ?: ""
        big(ctx, v, "Day ${WidgetData.dayOfRoutine(ctx)}", kind, WHITE, appWidgetId)
        sub(ctx, v, listOf(name, WidgetData.prettyDate(WidgetData.todayStr()))
            .filter { it.isNotBlank() }.joinToString(" · "), kind)
        empty(ctx, v, if (s == null) "No data yet - open the app and sign in once" else "No target exam set", kind)
        applyList(ctx, v, kind, appWidgetId)
        return v
    }

    // --------------------------------------------------------------- Exam
    fun exam(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "exam"
        val v = base(ctx, "UPCOMING EXAM", kind, appWidgetId)
        if (noData(ctx, v, kind, appWidgetId)) {
            applyList(ctx, v, kind, appWidgetId)
            return v
        }
        val items = WidgetData.examRows(ctx)
        count(ctx, v, items.size, kind)
        if (items.isEmpty()) {
            big(ctx, v, "No exam scheduled", kind, WHITE, appWidgetId)
            empty(ctx, v, "Nothing upcoming", kind)
        } else {
            val days = WidgetData.examDays(ctx)
            val bigTxt = when {
                days == null -> items[0].text
                days == 0 -> "EXAM TODAY"
                days == 1 -> "1 day left"
                else -> "$days days left"
            }
            big(ctx, v, bigTxt, kind, HIGHLIGHT, appWidgetId)
            val firstName = items[0].text.substringBefore("  ·  ")
            val firstMeta = items[0].text.substringAfter("  ·  ", "")
            val rangePart = Regex("\\([^)]+\\)").find(firstMeta)?.value
            sub(ctx, v, if (rangePart != null) "$firstName · ${rangePart.removeSurrounding("(", ")")}" else firstName, kind)
        }
        applyList(ctx, v, kind, appWidgetId)
        return v
    }

    // ------------------------------------------------------------ Selected Recruitment (Govt & Private)
    fun recruit(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "recruit"
        val v = base(ctx, "SELECTED RECRUITMENT", kind, appWidgetId, deepLinkTab = "selected_recruitments")
        if (noData(ctx, v, kind, appWidgetId)) {
            applyList(ctx, v, kind, appWidgetId)
            return v
        }
        val items = WidgetData.recruitmentRows(ctx)
        val realItems = items.filter { !it.header && it.marker == "bullet" }
        count(ctx, v, realItems.size, kind)
        if (realItems.isEmpty()) {
            big(ctx, v, "No selected recruitment", kind, WHITE, appWidgetId)
            empty(ctx, v, "Select jobs in Career tab", kind)
        } else {
            val days = WidgetData.recruitDays(ctx)
            val bigTxt = when {
                days == null -> "${realItems.size} selected"
                days == 0 -> "LAST DAY TODAY"
                days == 1 -> "1 day left"
                else -> "$days days left"
            }
            big(ctx, v, bigTxt, kind, HIGHLIGHT, appWidgetId)
            sub(ctx, v, realItems[0].text.substringBefore("  ·  "), kind)
        }
        applyList(ctx, v, kind, appWidgetId)
        return v
    }

    // --------------------------------------------------------- Other tasks
    fun otherTasks(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "other"
        val v = base(ctx, "OTHER TASKS", kind, appWidgetId)
        if (noData(ctx, v, kind, appWidgetId)) {
            applyList(ctx, v, kind, appWidgetId)
            return v
        }
        val items = WidgetData.otherRows(ctx)
        val pending = items.count { !it.done }
        val done = items.count { it.done }
        big(ctx, v, "$pending pending · $done done", kind, WHITE, appWidgetId)
        empty(ctx, v, "No other tasks", kind)
        applyList(ctx, v, kind, appWidgetId)
        return v
    }

    // ------------------------------------------------------------ Progress
    fun progress(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "progress"
        val v = base(ctx, "PROGRESS", kind, appWidgetId)
        if (noData(ctx, v, kind, appWidgetId)) {
            applyList(ctx, v, kind, appWidgetId)
            return v
        }
        val s = WidgetData.study(ctx)
        var total = 0
        var done = 0
        val subjects = WidgetData.arr(s, "subjects")
        for (i in 0 until subjects.length()) {
            val subj = subjects.optJSONObject(i) ?: continue
            val chapters = WidgetData.chaptersOf(subj)
            for (c in chapters) {
                total++
                if (c.optString("status", "") == "Completed" || c.optBoolean("completed", false)) done++
            }
        }
        val pct = if (total > 0) (done * 100 / total).coerceIn(0, 100) else 0
        big(ctx, v, "Syllabus · $done / $total chapters", kind, WHITE, appWidgetId)
        sub(ctx, v, "$pct%", kind)
        bar(ctx, v, pct)
        val (_, minH) = WidgetData.widgetSize(ctx, appWidgetId)
        if (minH == 0 || minH > 165) {
            graph(ctx, v, kind)
        }
        empty(ctx, v, "No syllabus data yet", kind)
        applyList(ctx, v, kind, appWidgetId)
        return v
    }

    // --------------------------------------------------------- Today plan
    fun today(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "today"
        val v = base(ctx, "TODAY'S PLAN", kind, appWidgetId)
        if (noData(ctx, v, kind, appWidgetId)) {
            applyList(ctx, v, kind, appWidgetId)
            return v
        }
        val items = WidgetData.todayRows(ctx)
        val done = items.count { it.done }
        big(ctx, v, "$done / ${items.size} done", kind, WHITE, appWidgetId)
        empty(ctx, v, "Nothing planned for today", kind)
        applyList(ctx, v, kind, appWidgetId)
        return v
    }

    // ----------------------------------------------------- Today's Task
    fun todayTask(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "todaytask"
        val v = base(ctx, "TODAY'S TASK", kind, appWidgetId)
        if (noData(ctx, v, kind, appWidgetId)) {
            applyList(ctx, v, kind, appWidgetId)
            return v
        }
        val items = WidgetData.todayRows(ctx)
        val done = items.count { it.done }
        big(ctx, v, "$done / ${items.size} done", kind, WHITE, appWidgetId)
        empty(ctx, v, "Nothing planned for today", kind)
        applyList(ctx, v, kind, appWidgetId)
        return v
    }

    // ----------------------------------------------------- Clock & Next Alarm (8th Widget)
    fun clock(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "clock"
        val v = RemoteViews(ctx.packageName, R.layout.widget_clock)
        val (minW, minH) = WidgetData.widgetSize(ctx, appWidgetId)
        val isCompact = minW in 1..155 || minH in 1..100
        v.setInt(R.id.w_root, "setBackgroundResource", cardRes(ctx))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val basePadDp = when (WidgetData.cardDensity(ctx)) {
                "compact" -> 8
                "large" -> 18
                else -> 14
            }
            val padPx = dp(ctx, if (isCompact) basePadDp.coerceAtMost(7) else basePadDp)
            v.setViewPadding(R.id.w_root, padPx, padPx, padPx, padPx)
        }

        size(v, R.id.w_clock_title, ctx, if (isCompact) 8.5f else 10f, kind)
        size(v, R.id.w_clock_time, ctx, if (isCompact) 22f else 28f, kind)
        size(v, R.id.w_clock_date, ctx, if (isCompact) 9.5f else 11f, kind)
        size(v, R.id.w_clock_next, ctx, if (isCompact) 10.5f else 12f, kind)
        size(v, R.id.w_clock_label, ctx, if (isCompact) 9.5f else 11f, kind)
        size(v, R.id.w_credit, ctx, 7f, kind)
        v.setViewVisibility(R.id.w_credit, if (isCompact) View.GONE else View.VISIBLE)

        val (nextTimeLine, nextLabelLine) = SmartNotificationEngine.nextClockWidgetSummary(ctx)
        v.setTextViewText(R.id.w_clock_next, nextTimeLine)
        v.setTextViewText(R.id.w_clock_label, nextLabelLine)

        WidgetData.openAppPendingIntent(ctx, "clock")?.let {
            v.setOnClickPendingIntent(R.id.w_root, it)
        }
        return v
    }

    // ----------------------------------------------------- Today's Current Affairs (9th Widget)
    fun currentAffairs(ctx: Context, appWidgetId: Int = 0): RemoteViews {
        val kind = "currentaffairs"
        val v = RemoteViews(ctx.packageName, R.layout.widget_current_affairs)
        val (minW, minH) = WidgetData.widgetSize(ctx, appWidgetId)
        val isCompact = minW in 1..155 || minH in 1..85
        v.setInt(R.id.w_root, "setBackgroundResource", cardRes(ctx))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val basePadDp = when (WidgetData.cardDensity(ctx)) {
                "compact" -> 8
                "large" -> 18
                else -> 14
            }
            val padPx = dp(ctx, if (isCompact) basePadDp.coerceAtMost(8) else basePadDp)
            v.setViewPadding(R.id.w_root, padPx, padPx, padPx, padPx)
        }

        val title = WidgetData.currentAffairsTitle(ctx)
        val url = WidgetData.currentAffairsUrl(ctx)
        v.setTextViewText(R.id.w_ca_title, title)
        v.setTextViewText(
            R.id.w_ca_hint,
            if (url.isNotEmpty()) "Today's Current Affairs · Tap to open ↗" else "Link not set · Update via AI / MCP"
        )
        v.setTextColor(R.id.w_ca_hint, if (url.isNotEmpty()) HIGHLIGHT else 0xFFCBD5E1.toInt())

        size(v, R.id.w_ca_date, ctx, if (isCompact) 9.5f else 11f, kind)
        size(v, R.id.w_ca_title, ctx, if (isCompact) 16f else 20f, kind)
        size(v, R.id.w_ca_hint, ctx, if (isCompact) 9f else 10f, kind)
        size(v, R.id.w_credit, ctx, 7f, kind)
        v.setViewVisibility(R.id.w_credit, if (isCompact) View.GONE else View.VISIBLE)

        val openPi = if (url.isNotEmpty()) {
            WidgetData.openUrlPendingIntent(ctx, url)
        } else {
            WidgetData.openAppPendingIntent(ctx, "home")
        }
        openPi?.let { v.setOnClickPendingIntent(R.id.w_root, it) }
        return v
    }
}
