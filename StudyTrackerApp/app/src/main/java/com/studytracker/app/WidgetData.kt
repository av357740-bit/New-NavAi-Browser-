package com.studytracker.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** One line inside a widget (with its tick-box state). */
data class RowItem(
    val text: String,
    val done: Boolean,
    val kind: String,      // "other" = otherTasks entry, "today" = today's plan task, "" = info line
    val id: String,        // otherTasks id, or subjectId for today tasks
    val chapterId: String = "",
    val header: Boolean = false,   // a small section heading (no tick-box)
    val marker: String = "",       // "" = default for kind, "bullet" = show a dot, "none" = show nothing
    val big: Boolean = false       // true = drawn LARGER than the body text (exam countdown)
)

/** One day of the last-7-days graph. */
data class DayStat(val label: String, val pct: Int, val done: Int, val total: Int)

/** Parsed exam date supporting exact personal overrides, single dates, and date ranges. */
data class ParsedExamDate(
    val startYmd: String,
    val endYmd: String,
    val rangeLabel: String,
    val isRange: Boolean
)

/** Shared data layer for all widgets: fetches /api/user-data/<syncKey> and caches it. */
object WidgetData {

    private const val PREFS = "st_widget_prefs"
    private const val KEY_URL = "base_url"
    private const val KEY_SYNC = "sync_key"
    private const val KEY_JSON = "cached_json"
    private const val KEY_TS = "cached_ts"
    private const val KEY_OPACITY = "opacity"          // 30..100 (%)
    private const val KEY_TEXTSCALE = "text_scale"     // 60..180 (%)
    private const val KEY_DENSITY = "card_density"     // compact | normal | large
    private const val KEY_BULLET_STYLE = "bullet_style" // circle | square | diamond | arrow
    private const val KEY_BULLET_SIZE = "bullet_size"   // 60..180 (%)
    private const val KEY_BUSY = "refreshing"
    const val ACTION_MIDNIGHT_WIDGET_REFRESH = "com.studytracker.app.ACTION_MIDNIGHT_WIDGET_REFRESH"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Keeps only scheme://host - drops any "#fragment" and trailing slashes. */
    fun cleanBase(raw: String): String {
        var s = raw.trim()
        val hash = s.indexOf('#')
        if (hash >= 0) s = s.substring(0, hash)
        return s.trimEnd('/')
    }

    /**
     * The app URL. Whatever was saved, otherwise the built-in launch_url string
     * resource - so the URL is always filled in automatically and the user never
     * has to type it.
     */
    fun baseUrl(ctx: Context): String {
        val saved = cleanBase(prefs(ctx).getString(KEY_URL, "") ?: "")
        if (saved.isNotEmpty()) return saved
        return try {
            cleanBase(ctx.getString(R.string.launch_url))
        } catch (e: Exception) {
            ""
        }
    }

    fun syncKey(ctx: Context): String = prefs(ctx).getString(KEY_SYNC, "") ?: ""

    /** Saves the sync key that was read automatically from the web page. */
    fun saveSyncKey(ctx: Context, key: String) {
        val k = key.trim()
        if (k.isEmpty()) return
        prefs(ctx).edit().putString(KEY_SYNC, k).apply()
    }
    fun lastSync(ctx: Context): Long = prefs(ctx).getLong(KEY_TS, 0L)
    fun opacity(ctx: Context): Int = prefs(ctx).getInt(KEY_OPACITY, 100).coerceIn(30, 100)
    fun textScale(ctx: Context): Int = prefs(ctx).getInt(KEY_TEXTSCALE, 100).coerceIn(60, 180)

    /** Effective text scale for a specific widget kind (falls back to global scale). */
    fun textScale(ctx: Context, kind: String): Int {
        if (kind.isNotBlank()) {
            val ov = widgetTextScaleOverride(ctx, kind)
            if (ov in 60..180) return ov
        }
        return textScale(ctx)
    }

    /** Per-widget override text scale: 0 = Auto (Global), otherwise 60..180. */
    fun widgetTextScaleOverride(ctx: Context, kind: String): Int {
        if (kind.isBlank()) return 0
        val v = prefs(ctx).getInt("text_scale_$kind", 0)
        return if (v in 60..180) v else 0
    }

    fun saveWidgetTextScaleOverride(ctx: Context, kind: String, value: Int) {
        if (kind.isBlank()) return
        val ed = prefs(ctx).edit()
        if (value <= 0) ed.remove("text_scale_$kind")
        else ed.putInt("text_scale_$kind", value.coerceIn(60, 180))
        ed.apply()
    }

    fun cardDensity(ctx: Context): String {
        val v = prefs(ctx).getString(KEY_DENSITY, "normal") ?: "normal"
        return if (v == "compact" || v == "large") v else "normal"
    }

    fun saveCardDensity(ctx: Context, value: String) {
        val clean = if (value == "compact" || value == "large") value else "normal"
        prefs(ctx).edit().putString(KEY_DENSITY, clean).apply()
    }

    private fun cleanBulletStyle(raw: String?): String = when (raw?.trim()?.lowercase(Locale.US)) {
        "square", "diamond", "arrow" -> raw.trim().lowercase(Locale.US)
        else -> "circle"
    }

    fun bulletStyle(ctx: Context): String =
        cleanBulletStyle(prefs(ctx).getString(KEY_BULLET_STYLE, "circle"))

    fun saveBulletStyle(ctx: Context, style: String) {
        prefs(ctx).edit().putString(KEY_BULLET_STYLE, cleanBulletStyle(style)).apply()
    }

    fun bulletStyle(ctx: Context, kind: String): String {
        if (kind.isNotBlank()) {
            val ov = widgetBulletStyleOverride(ctx, kind)
            if (ov.isNotEmpty()) return ov
        }
        return bulletStyle(ctx)
    }

    fun widgetBulletStyleOverride(ctx: Context, kind: String): String {
        if (kind.isBlank()) return ""
        val v = prefs(ctx).getString("bullet_style_$kind", "") ?: ""
        return if (v == "circle" || v == "square" || v == "diamond" || v == "arrow") v else ""
    }

    fun saveWidgetBulletStyleOverride(ctx: Context, kind: String, style: String) {
        if (kind.isBlank()) return
        val ed = prefs(ctx).edit()
        val s = style.trim().lowercase(Locale.US)
        if (s.isEmpty() || s == "auto") ed.remove("bullet_style_$kind")
        else ed.putString("bullet_style_$kind", cleanBulletStyle(s))
        ed.apply()
    }

    fun bulletSize(ctx: Context): Int = prefs(ctx).getInt(KEY_BULLET_SIZE, 100).coerceIn(60, 180)

    fun saveBulletSize(ctx: Context, pct: Int) {
        prefs(ctx).edit().putInt(KEY_BULLET_SIZE, pct.coerceIn(60, 180)).apply()
    }

    fun bulletSize(ctx: Context, kind: String): Int {
        if (kind.isNotBlank()) {
            val ov = widgetBulletSizeOverride(ctx, kind)
            if (ov in 60..180) return ov
        }
        return bulletSize(ctx)
    }

    fun widgetBulletSizeOverride(ctx: Context, kind: String): Int {
        if (kind.isBlank()) return 0
        val v = prefs(ctx).getInt("bullet_size_$kind", 0)
        return if (v in 60..180) v else 0
    }

    fun saveWidgetBulletSizeOverride(ctx: Context, kind: String, pct: Int) {
        if (kind.isBlank()) return
        val ed = prefs(ctx).edit()
        if (pct <= 0) ed.remove("bullet_size_$kind")
        else ed.putInt("bullet_size_$kind", pct.coerceIn(60, 180))
        ed.apply()
    }

    fun saveWidgetSize(ctx: Context, widgetId: Int, minW: Int, minH: Int) {
        if (widgetId <= 0) return
        prefs(ctx).edit().putString("w_size_$widgetId", "$minW,$minH").apply()
    }

    fun removeWidgetSize(ctx: Context, widgetId: Int) {
        if (widgetId <= 0) return
        prefs(ctx).edit().remove("w_size_$widgetId").apply()
    }

    fun resetAllWidgetTextScales(ctx: Context) {
        val ed = prefs(ctx).edit()
            .putInt(KEY_TEXTSCALE, 100)
            .putString(KEY_BULLET_STYLE, "circle")
            .putInt(KEY_BULLET_SIZE, 100)
        for (k in arrayOf("day", "exam", "recruit", "other", "progress", "today", "todaytask", "clock", "currentaffairs")) {
            ed.remove("text_scale_$k")
            ed.remove("bullet_style_$k")
            ed.remove("bullet_size_$k")
        }
        ed.apply()
    }

    fun widgetSize(ctx: Context, widgetId: Int): Pair<Int, Int> {
        if (widgetId <= 0) return 0 to 0
        val raw = prefs(ctx).getString("w_size_$widgetId", "") ?: ""
        val parts = raw.split(",")
        if (parts.size == 2) {
            val w = parts[0].toIntOrNull() ?: 0
            val h = parts[1].toIntOrNull() ?: 0
            if (w > 0 || h > 0) return w to h
        }
        return try {
            val opts = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
            val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            w to h
        } catch (_: Exception) {
            0 to 0
        }
    }

    /** True while a refresh is running, so the widget can show the spinner. */
    fun isRefreshing(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_BUSY, false)
    fun setRefreshing(ctx: Context, busy: Boolean) { prefs(ctx).edit().putBoolean(KEY_BUSY, busy).apply() }

    fun saveTextScale(ctx: Context, value: Int) {
        prefs(ctx).edit().putInt(KEY_TEXTSCALE, value.coerceIn(60, 180)).apply()
    }

    fun save(ctx: Context, base: String, key: String) {
        prefs(ctx).edit()
            .putString(KEY_URL, cleanBase(base))
            .putString(KEY_SYNC, key.trim())
            .apply()
    }

    fun saveOpacity(ctx: Context, value: Int) {
        prefs(ctx).edit().putInt(KEY_OPACITY, value.coerceIn(30, 100)).apply()
    }

    private fun endpoint(ctx: Context): String? {
        val base = baseUrl(ctx)
        val key = syncKey(ctx)
        if (base.isEmpty() || key.isEmpty()) return null
        return "$base/api/user-data/" + URLEncoder.encode(key, "UTF-8")
    }

    /** Fetch the latest data from the Study Tracker server. Returns true on success. */
    fun refresh(ctx: Context, forceFresh: Boolean = false): Boolean {
        val urlStr = endpoint(ctx) ?: return false
        return try {
            val reqUrl = if (forceFresh) {
                if (urlStr.contains("?")) "$urlStr&fresh=1" else "$urlStr?fresh=1"
            } else {
                urlStr
            }
            val conn = (URL(reqUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return false
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            JSONObject(body)                       // must be valid JSON
            prefs(ctx).edit().putString(KEY_JSON, body).putLong(KEY_TS, System.currentTimeMillis()).commit()
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * v2.19.0: Instant local snapshot push from WebView saveData() using synchronous commit()
     * so Android widgets (RemoteViewsService IPC), Clock alarms, and Study Alerts reflect
     * task completions in <150ms without stale SharedPreferences race conditions.
     */
    fun saveLocalSnapshotJson(ctx: Context, rawJson: String): Boolean {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return false
        return try {
            val parsed = JSONObject(trimmed)
            val wrapped = if (parsed.has("data") && parsed.optJSONObject("data") != null) {
                parsed.toString()
            } else {
                JSONObject().put("success", true).put("data", parsed).toString()
            }
            prefs(ctx).edit()
                .putString(KEY_JSON, wrapped)
                .putLong(KEY_TS, System.currentTimeMillis())
                .putBoolean(KEY_BUSY, false)
                .commit()
            updateAllWidgets(ctx)
            try {
                SmartNotificationEngine.scheduleClockItems(ctx)
                ReminderScheduler.reschedule(ctx)
            } catch (_: Exception) {
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Cached study data (the inner "data" object). */
    fun study(ctx: Context): JSONObject? {
        val s = prefs(ctx).getString(KEY_JSON, null) ?: return null
        return try {
            val root = JSONObject(s)
            root.optJSONObject("data") ?: root
        } catch (e: Exception) {
            null
        }
    }

    // ---------------------------------------------------------- today's plan

    /**
     * The app stores today's plan in data.dailyPlan["yyyy-MM-dd"].
     *
     * This is deliberately forgiving: it first tries today's exact key, then a
     * key that merely starts with today's date (a timezone/format slip), then
     * yesterday and tomorrow, so a small clock/timezone difference never leaves
     * the two "Today" widgets empty.
     */
    private fun findTodayPlanObj(data: JSONObject?): JSONObject? {
        val plans = data?.optJSONObject("dailyPlan") ?: return null
        val today = todayStr()
        // v2.19.4: NEVER fall back to yesterday's plan (-1) after midnight — that showed yesterday's completedSubjects as today's!
        plans.optJSONObject(today)?.let { return it }
        val keys = plans.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.length >= 10 && k.substring(0, 10) == today) plans.optJSONObject(k)?.let { return it }
        }
        return null
    }

    fun todayPlan(ctx: Context): JSONObject? = findTodayPlanObj(study(ctx))

    /** yesterday, today, tomorrow as "yyyy-MM-dd". */
    private fun neighbourDates(): List<String> {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = ArrayList<String>()
        for (delta in intArrayOf(-1, 0, 1)) {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, delta)
            out.add(f.format(c.time))
        }
        return out
    }

    /** The subject object with this id, or null. Mirrors the web app's getSubjectById(). */
    fun subjectObj(root: JSONObject?, subjectId: String): JSONObject? {
        val subjects = arr(root, "subjects")
        for (i in 0 until subjects.length()) {
            val s = subjects.optJSONObject(i) ?: continue
            if (s.optString("id", "") == subjectId) return s
        }
        return null
    }

    fun subjectName(root: JSONObject?, subjectId: String): String {
        val s = subjectObj(root, subjectId) ?: return subjectId
        return s.optString("name", subjectId)
    }

    /**
     * The chapter objects of one subject, tolerating EVERY shape the web app can
     * realistically store under subject.chapters:
     *   - the normal ARRAY form:            chapters: [ {id, name, ...}, ... ]
     *   - the LEGACY object form:           chapters: { notes: [...], book: [...] }
     *   - a generic object of chapter objs: chapters: { <anyKey>: {id, name}, ... }
     *
     * The web app migrates the legacy object form to the array form on load
     * (sanitizeAndMigrateClientData), but the widget reads the RAW server copy,
     * so if the page has not been opened since the change the raw copy can still
     * be the object form. That is exactly why the chapter could not be found and
     * only the subject showed. Reading all three shapes fixes it.
     */
    fun chaptersOf(subject: JSONObject?): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        if (subject == null) return out
        try {
            val arrForm = subject.optJSONArray("chapters")
            if (arrForm != null) {
                for (i in 0 until arrForm.length()) arrForm.optJSONObject(i)?.let { out.add(it) }
                return out
            }
            val objForm = subject.optJSONObject("chapters") ?: return out
            // legacy { notes:[], book:[] }
            for (bucket in arrayOf("notes", "book")) {
                val a = objForm.optJSONArray(bucket) ?: continue
                for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
            }
            // generic object of chapter objects (skip anything already added)
            val keys = objForm.keys()
            while (keys.hasNext()) {
                val v = objForm.opt(keys.next())
                if (v is JSONObject && (v.has("name") || v.has("id")) && !out.contains(v)) out.add(v)
            }
        } catch (e: Exception) {
            // never throw - return whatever we have
        }
        return out
    }

    /** The chapter object (subjectId, chapterId) as stored, or null. Mirrors getChapterByIds(). */
    fun chapterObj(root: JSONObject?, subjectId: String, chapterId: String): JSONObject? {
        if (chapterId.isBlank()) return null
        for (c in chaptersOf(subjectObj(root, subjectId))) {
            if (c.optString("id", "") == chapterId) return c
        }
        return null
    }

    /**
     * The chapter NAME for (subjectId, chapterId). Returns "" only when the
     * chapter genuinely cannot be found, so callers can fall back to the subject
     * or the raw id rather than showing nothing.
     */
    fun chapterName(root: JSONObject?, subjectId: String, chapterId: String): String {
        val c = chapterObj(root, subjectId, chapterId) ?: return ""
        return c.optString("name", "")
    }

    /** true when the chapter is marked Completed in the subject's own chapter list. */
    private fun chapterCompleted(root: JSONObject?, subjectId: String, chapterId: String): Boolean {
        val c = chapterObj(root, subjectId, chapterId) ?: return false
        return c.optString("status", "") == "Completed" || c.optBoolean("completed", false)
    }

    /**
     * The row label, exactly the way the web app renders it: "Subject - Chapter"
     * (the app's renderTaskItemHTML / completed-tasks dropdown both use
     * `${subject} - ${chapter.name}`). Never collapses to the subject only while
     * a chapter name is available; if the chapter cannot be resolved it still
     * shows whatever IS available (subject, then the raw id).
     */
    fun taskLabel(root: JSONObject?, subjectId: String, chapterId: String, suffix: String = ""): String {
        val subName = subjectName(root, subjectId)
        val chapName = chapterName(root, subjectId, chapterId)
        val base = when {
            subName.isNotBlank() && chapName.isNotBlank() -> "$subName — $chapName"
            chapName.isNotBlank() -> chapName
            subName.isNotBlank() -> subName
            chapterId.isNotBlank() -> chapterId
            else -> "Task"
        }
        return if (suffix.isBlank()) base else "$base $suffix"
    }

    /**
     * Pull (subjectId, chapterId) pairs out of one day's plan object.
     *
     * The plan is documented as { tasks: { <key>: {subjectId, chapterId} },
     * manualTasks: [ {subjectId, chapterId} ] }, but this tolerates the other
     * shapes the web app can realistically send so a shape mismatch can never
     * again leave the "Today" widgets blank:
     *   - tasks as an OBJECT (usual) OR as an ARRAY of {subjectId, chapterId};
     *   - each task value as an object, or a [subjectId, chapterId] array, or a
     *     bare string (then the map key is used as the subject id);
     *   - manualTasks as an array, or (defensively) as an object.
     */
    private fun tasksPairs(plan: JSONObject?): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        if (plan == null) return out

        val tasksObj = plan.optJSONObject("tasks")
        if (tasksObj != null) {
            val keys = tasksObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                when (val t = tasksObj.opt(k)) {
                    is JSONObject -> out.add(t.optString("subjectId", k) to t.optString("chapterId", ""))
                    is JSONArray -> out.add(t.optString(0, k) to t.optString(1, ""))
                    else -> out.add(k to "")
                }
            }
        } else {
            val tasksArr = plan.optJSONArray("tasks")
            if (tasksArr != null) {
                for (i in 0 until tasksArr.length()) {
                    when (val t = tasksArr.opt(i)) {
                        is JSONObject -> out.add(t.optString("subjectId", "") to t.optString("chapterId", ""))
                        is JSONArray -> out.add(t.optString(0, "") to t.optString(1, ""))
                        else -> {}
                    }
                }
            }
        }
        return out
    }

    private fun manualPairs(plan: JSONObject?): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        if (plan == null) return out
        val manualArr = plan.optJSONArray("manualTasks")
        if (manualArr != null) {
            for (i in 0 until manualArr.length()) {
                val t = manualArr.optJSONObject(i) ?: continue
                out.add(t.optString("subjectId", "") to t.optString("chapterId", ""))
            }
        } else {
            val manualObj = plan.optJSONObject("manualTasks")
            if (manualObj != null) {
                val keys = manualObj.keys()
                while (keys.hasNext()) {
                    val t = manualObj.optJSONObject(keys.next()) ?: continue
                    out.add(t.optString("subjectId", "") to t.optString("chapterId", ""))
                }
            }
        }
        return out
    }

    private fun planTaskPairs(plan: JSONObject?): List<Pair<String, String>> =
        tasksPairs(plan) + manualPairs(plan)

    /** true when the subject id is in the day's completedSubjects list. */
    private fun isSubjectDone(plan: JSONObject?, sub: String): Boolean {
        if (sub.isBlank()) return false
        val done = plan?.optJSONArray("completedSubjects") ?: return false
        for (i in 0 until done.length()) if (done.optString(i) == sub) return true
        return false
    }

    /** P8 (v2.11.0): Check whether a subject is enabled on the Subjects page for Today's Task & 6 Android Widgets. */
    private fun isSubjectActiveOnDashboard(root: JSONObject?, subjectId: String): Boolean {
        if (root == null || subjectId.isBlank()) return false
        val sObj = subjectObj(root, subjectId)
        val toggles = root.optJSONObject("settings")?.optJSONObject("subjectDashboardToggles")
        val tEntry = toggles?.optJSONObject(subjectId)
        if (tEntry != null) {
            val sUp = sObj?.optLong("updatedAt", 0L) ?: 0L
            val tUp = tEntry.optLong("updatedAt", 0L)
            if (tUp >= sUp) {
                val inc = tEntry.optBoolean("includeInDailyTasks", true)
                val src = tEntry.optString("dashboardSource", "chapters")
                return inc && src != "none" && src != "lectures"
            }
        }
        if (sObj == null) return true
        val inc = sObj.optBoolean("includeInDailyTasks", true)
        val src = sObj.optString("dashboardSource", "chapters")
        return inc && src != "none" && src != "lectures"
    }

    /**
     * The STUDY part of the web app's "Today's Task" tab, in the app's own order:
     *   1. upcoming priority tasks (due in 1-3 days)
     *   2. chapters from the plan's `tasks` map (filtered by active subjects, plus P8 active subjects fallback)
     *   3. lectures from the plan's `lectureTasks` map
     *   4. pending chapter revisions for today
     *   5. manual chapter tasks from the plan's `manualTasks`
     */
    fun todayStudyRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        val root = study(ctx) ?: return out
        val plan = todayPlan(ctx) ?: return out
        val seen = HashSet<String>()

        try {
            // 1. upcoming priority other tasks (tomorrow .. 3 days ahead)
            val others = arr(root, "otherTasks")
            val todayIso = todayStr()
            for (i in 0 until others.length()) {
                val t = others.optJSONObject(i) ?: continue
                if (t.optBoolean("isExamForm", false)) continue
                if (t.optBoolean("deleted", false)) continue
                if (!t.optBoolean("priority", false)) continue
                val st = t.optString("status", "Pending")
                if (st == "Deleted") continue
                val isRepP = t.optBoolean("isRepeating", false)
                val doneP = if (isRepP) {
                    t.optString("lastCompletedDate", "").take(10) == todayIso
                } else {
                    st == "Completed" || t.optBoolean("completed", false) || t.optBoolean("isCompleted", false)
                }
                if (doneP) continue
                val d = t.optString("date", "")
                if (d.length < 10) continue
                val days = daysBetween(todayIso, d.substring(0, 10)) ?: continue
                if (days < 1 || days > 3) continue
                val id = t.optString("id", "")
                if (!seen.add("p|$id")) continue
                val desc = t.optString("description", "Task")
                out.add(RowItem("$desc  ·  In $days days", false, "other", id))
            }

            // 2. chapters from the plan's tasks map (respecting P8 subject toggles)
            val scheduledSubjects = HashSet<String>()
            for ((rawSub, rawCh) in tasksPairs(plan)) {
                val sub = rawSub.trim()
                val ch = rawCh.trim()
                if (sub.isBlank() || sub == "fill-form") continue
                if (!isSubjectActiveOnDashboard(root, sub)) continue
                scheduledSubjects.add(sub)
                val chapter = chapterObj(root, sub, ch)
                if (chapter == null) {
                    if (ch.isNotBlank() && seen.add("c|$sub|$ch")) {
                        out.add(RowItem(taskLabel(root, sub, ch), isSubjectDone(plan, sub), "today", sub, ch))
                    }
                    continue
                }
                if (!seen.add("c|$sub|$ch")) continue
                val completed = chapter.optString("status", "") == "Completed" || isSubjectDone(plan, sub)
                out.add(RowItem(taskLabel(root, sub, ch), completed, "today", sub, ch))
            }

            // P8 Fallback: If user explicitly turned OFF subjects leaving <= 7 active subjects (e.g., Physics, Chemistry, Biology),
            // ensure every active subject has its next pending chapter shown on the widget even before dailyPlan regenerates!
            val subjectsArr = arr(root, "subjects")
            val activeSubjectsList = ArrayList<JSONObject>()
            var disabledCount = 0
            for (i in 0 until subjectsArr.length()) {
                val s = subjectsArr.optJSONObject(i) ?: continue
                val sid = s.optString("id", "")
                if (sid.isBlank()) continue
                if (isSubjectActiveOnDashboard(root, sid)) activeSubjectsList.add(s) else disabledCount++
            }
            if (disabledCount > 0 && activeSubjectsList.isNotEmpty() && activeSubjectsList.size <= 7) {
                for (s in activeSubjectsList) {
                    val sid = s.optString("id", "")
                    if (scheduledSubjects.contains(sid)) continue
                    val chs = s.optJSONArray("chapters") ?: continue
                    var nextCh: JSONObject? = null
                    for (j in 0 until chs.length()) {
                        val c = chs.optJSONObject(j) ?: continue
                        val st = c.optString("status", "Not Started")
                        if (st != "Completed" && st != "Postpone" && st != "Postponed") {
                            nextCh = c
                            break
                        }
                    }
                    if (nextCh != null) {
                        val cid = nextCh.optString("id", "")
                        if (cid.isNotBlank() && seen.add("c|$sid|$cid")) {
                            out.add(RowItem(taskLabel(root, sid, cid), isSubjectDone(plan, sid), "today", sid, cid))
                        }
                    }
                }
            }

            // 3. lectures from the plan's lectureTasks map
            val lectureTasks = plan.optJSONObject("lectureTasks")
            if (lectureTasks != null) {
                val keys = lectureTasks.keys()
                while (keys.hasNext()) {
                    val subjectId = keys.next()
                    val task = lectureTasks.optJSONObject(subjectId) ?: continue
                    val subject = subjectObj(root, subjectId) ?: continue
                    if (subject.optString("dashboardSource", "") != "lectures") continue
                    val lectureId = task.optString("lectureId", "")
                    val lecture = findLecture(subject, lectureId) ?: continue
                    if (lecture.optBoolean("isRevised", false) || lecture.optString("status", "") == "Skipped") continue
                    if (!seen.add("l|$subjectId|$lectureId")) continue
                    val lecName = lecture.optString("name", "Lecture")
                    val subName = subjectName(root, subjectId)
                    val label = if (subName.isNotBlank()) "$subName — $lecName" else lecName
                    out.add(RowItem(label, isSubjectDone(plan, subjectId), "today", subjectId, ""))
                }
            }

            // 4. pending chapter revisions due today
            val settings = root.optJSONObject("settings")
            val revisionsEnabled = settings?.optBoolean("enableRevisions", true) ?: true
            if (revisionsEnabled) {
                val subjects = arr(root, "subjects")
                for (i in 0 until subjects.length()) {
                    val s = subjects.optJSONObject(i) ?: continue
                    val sid = s.optString("id", "")
                    for (c in chaptersOf(s)) {
                        val cid = c.optString("id", "")
                        val revs = c.optJSONArray("revisions") ?: continue
                        for (j in 0 until revs.length()) {
                            val r = revs.optJSONObject(j) ?: continue
                            if (r.optString("status", "") != "Pending") continue
                            if (r.optString("date", "") != todayStr()) continue
                            if (!seen.add("r|$sid|$cid")) continue
                            out.add(RowItem(taskLabel(root, sid, cid, "(Revision)"), isSubjectDone(plan, sid), "today", sid, cid))
                        }
                    }
                }
            }

            // 5. manual chapter tasks
            for ((sub, ch) in manualPairs(plan)) {
                val s = sub.trim()
                val c = ch.trim()
                if (s.isBlank()) continue
                val chapter = chapterObj(root, s, c)
                // A chapter that cannot be resolved is NOT dropped: the row still
                // shows "Subject — Chapter" (or the raw id) so a task never
                // silently disappears from the widget.
                if (chapter != null && chapter.optString("status", "") == "Completed") continue
                if (!seen.add("m|$s|$c")) continue
                out.add(RowItem(taskLabel(root, s, c), isSubjectDone(plan, s), "today", s, c))
            }
        } catch (e: Exception) {
            // never throw - return whatever was collected
        }
        return out
    }

    /** The lecture object with this id inside a subject's savedLectures array. */
    private fun findLecture(subject: JSONObject?, lectureId: String): JSONObject? {
        if (subject == null || lectureId.isBlank()) return null
        val list = subject.optJSONArray("savedLectures") ?: return null
        for (i in 0 until list.length()) {
            val l = list.optJSONObject(i) ?: continue
            if (l.optString("id", "") == lectureId) return l
        }
        return null
    }

    /**
     * The OTHER-TASKS part of the web app's "Today's Task" tab, using the web app's
     * own filter (renderTodaysPlan -> otherTasksForToday + postponedOtherTasks):
     *   - skip exam forms, skip Deleted/Completed, skip deletedInstances[today];
     *   - repeating tasks: only on their repeat days, and not already done today;
     *   - one-off tasks: only when dated today AND still Pending.
     */
    fun otherTasksTodayRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        val root = study(ctx) ?: return out
        val today = todayStr()
        try {
            val tasks = arr(root, "otherTasks")
            val seen = HashSet<String>()
            for (i in 0 until tasks.length()) {
                val t = tasks.optJSONObject(i) ?: continue
                if (t.optBoolean("isExamForm", false)) continue
                if (t.optBoolean("deleted", false)) continue
                val st = t.optString("status", "Pending")
                if (st == "Deleted") continue
                val del = t.optJSONArray("deletedInstances")
                if (del != null) {
                    var gone = false
                    for (k in 0 until del.length()) if (del.optString(k) == today) gone = true
                    if (gone) continue
                }
                val isRep = t.optBoolean("isRepeating", false)
                val showAndDone: Pair<Boolean, Boolean> = if (isRep) {
                    val repeatMode = t.optString("repeatMode", "weekly").lowercase(Locale.US)
                    val cycleDays = t.optJSONArray("cycleDays")
                    val onDay = if (repeatMode == "cycle14" && cycleDays != null && cycleDays.length() > 0) {
                        val cIdx = cycleDayIndexForYmd(today)
                        var hit = false
                        for (k in 0 until cycleDays.length()) if (cycleDays.optInt(k, -1) == cIdx) hit = true
                        hit
                    } else {
                        val days = t.optJSONArray("repeatDays")
                        var hit = days == null || days.length() == 0
                        if (days != null && days.length() > 0) {
                            for (k in 0 until days.length()) if (days.optInt(k, -1) == dayOfWeek(today)) hit = true
                        }
                        hit
                    }
                    val doneToday = t.optString("lastCompletedDate", "").take(10) == today ||
                        (t.optString("completedDate", "").take(10) == today && (st == "Completed" || t.optBoolean("completed", false) || t.optBoolean("isCompleted", false)))
                    onDay to doneToday
                } else {
                    val taskDate = t.optString("date", "").take(10)
                    val completedDate = t.optString("completedDate", "").take(10)
                    val isDone = st == "Completed" || t.optBoolean("completed", false) || t.optBoolean("isCompleted", false)
                    val isForToday = taskDate == today || (isDone && completedDate == today)
                    (isForToday && (st == "Pending" || isDone)) to isDone
                }
                if (!showAndDone.first) continue
                val id = t.optString("id", "")
                if (!seen.add(id)) continue
                out.add(RowItem(t.optString("description", "Task"), showAndDone.second, "other", id))
            }
            // postponed other tasks for today
            val postponed = arr(root, "postponedOtherTasks")
            for (i in 0 until postponed.length()) {
                val t = postponed.optJSONObject(i) ?: continue
                if (t.optBoolean("isExamForm", false)) continue
                if (t.optBoolean("deleted", false)) continue
                if (t.optString("date", "").take(10) != today) continue
                val st = t.optString("status", "Pending")
                if (st == "Deleted") continue
                val isDonePost = st == "Completed" || t.optBoolean("completed", false) || t.optBoolean("isCompleted", false)
                if (st != "Pending" && !isDonePost) continue
                val id = t.optString("id", "")
                if (!seen.add(id)) continue
                out.add(RowItem(t.optString("description", "Task"), isDonePost, "other", id))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun dayOfWeek(ymd: String): Int {
        return try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd) ?: return -1
            val c = Calendar.getInstance(); c.time = d; c.get(Calendar.DAY_OF_WEEK) - 1
        } catch (e: Exception) { -1 }
    }

    /** 14-Day Routine Cycle index (0..6 = Week 1 Sun..Sat, 7..13 = Week 2 Sun..Sat), matching Web JS ISO-week parity. */
    fun cycleDayIndex(cal: Calendar): Int {
        val dow = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sun..6=Sat
        val isoCal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = cal.timeInMillis
        }
        val isoWeek = isoCal.get(Calendar.WEEK_OF_YEAR)
        return dow + if (isoWeek % 2 == 0) 7 else 0
    }

    fun cycleDayIndexForYmd(ymd: String): Int {
        return try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd) ?: return -1
            val c = Calendar.getInstance(); c.time = d
            cycleDayIndex(c)
        } catch (_: Exception) { -1 }
    }

    /**
     * Everything the web app's "Today's Task" tab shows, in the app's exact order
     * (study tasks first, then other tasks). Used by the "Today's Task" widget.
     */
    fun todayRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        try {
            out.addAll(todayStudyRows(ctx))
            out.addAll(otherTasksTodayRows(ctx))
        } catch (e: Exception) {
        }
        return out
    }

    /** How many reading tasks are planned for today (0 when none / no data yet). */
    fun todayTaskCount(ctx: Context): Int = todayRows(ctx).size

    /**
     * One-line sync status for the settings screen, e.g.
     * "Last sync: 2 min ago - today's tasks found: 4".
     */
    fun statusLine(ctx: Context): String {
        val whenTxt = if (lastSync(ctx) <= 0L) "not synced yet" else lastUpdateLabel(ctx)
        return "Last sync: $whenTxt - today's tasks found: ${todayTaskCount(ctx)}"
    }

    // ------------------------------------------------------------ other tasks

    fun otherRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        val tasks = arr(study(ctx), "otherTasks")
        val today = todayStr()
        for (i in 0 until tasks.length()) {
            val t = tasks.optJSONObject(i) ?: continue
            if (t.optBoolean("isExamForm", false)) continue
            if (t.optBoolean("deleted", false)) continue
            val st = t.optString("status", "Pending")
            if (st == "Deleted") continue
            val isRep = t.optBoolean("isRepeating", false)
            // v2.19.4: Repeating daily tasks MUST reset to pending at 12:00 AM unless completed today!
            val isDone = if (isRep) {
                t.optString("lastCompletedDate", "").take(10) == today ||
                    (t.optString("completedDate", "").take(10) == today && (st == "Completed" || t.optBoolean("completed", false) || t.optBoolean("isCompleted", false)))
            } else {
                st == "Completed" || t.optBoolean("completed", false) || t.optBoolean("isCompleted", false)
            }
            out.add(RowItem(t.optString("description", "Task"), isDone, "other", t.optString("id", "")))
        }
        return out
    }

    private val MONTH_MAP = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )
    private val MONTH_SHORT = arrayOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private fun pad2(n: Int): String = if (n < 10) "0$n" else "$n"

    private fun inferYear(month: Int, day: Int): Int {
        val cal = Calendar.getInstance()
        val curY = cal.get(Calendar.YEAR)
        val cand = Calendar.getInstance().apply { set(curY, month - 1, day, 0, 0, 0) }
        val diffDays = TimeUnit.MILLISECONDS.toDays(cand.timeInMillis - cal.timeInMillis)
        return if (diffDays < -30) curY + 1 else curY
    }

    private fun validYmd(y: Int, m: Int, d: Int): String? {
        if (y !in 2000..2100 || m !in 1..12 || d !in 1..31) return null
        return "$y-${pad2(m)}-${pad2(d)}"
    }

    private fun formatRangeLabel(startYmd: String, endYmd: String): String {
        val sp = startYmd.split("-")
        val ep = endYmd.split("-")
        if (sp.size != 3 || ep.size != 3) return startYmd
        val sm = sp[1].toIntOrNull() ?: return startYmd
        val sd = sp[2].toIntOrNull() ?: return startYmd
        val em = ep[1].toIntOrNull() ?: return startYmd
        val ed = ep[2].toIntOrNull() ?: return startYmd
        val smStr = MONTH_SHORT.getOrElse(sm) { "" }
        val emStr = MONTH_SHORT.getOrElse(em) { "" }
        return if (sm == em && sp[0] == ep[0]) "$sd–$ed $smStr" else "$sd $smStr–$ed $emStr"
    }

    /**
     * v2.18.48: Parses an exam's countdown date, honoring:
     * 1) Explicit exact personal date (exactExamDate / personalExamDate / confirmedExamDate / userExamDate / myExamDate)
     * 2) Explicit range fields (examDateStart / examDateEnd)
     * 3) Date range strings in examDate (e.g. "23-29 May 2026", "23–29 May", "May 23-29, 2026", "2026-05-23 to 2026-05-29")
     *    -> counts down to startYmd while preserving rangeLabel!
     * 4) Single ISO or natural date strings.
     */
    fun parseExamDateRange(e: JSONObject?): ParsedExamDate? {
        if (e == null) return null
        try {
            val isoRegex = Regex("^(\\d{4})-(\\d{2})-(\\d{2})")
            // 1. Exact personal override takes top precedence
            for (k in arrayOf("exactExamDate", "personalExamDate", "confirmedExamDate", "userExamDate", "myExamDate")) {
                val v = e.optString(k, "").trim()
                val m = isoRegex.find(v)
                if (m != null) {
                    val ymd = "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}"
                    return ParsedExamDate(ymd, ymd, prettyDate(ymd), false)
                }
            }
            // 2. Explicit start/end fields
            val startField = e.optString("examDateStart", e.optString("startDate", "")).trim()
            val endField = e.optString("examDateEnd", e.optString("endDate", "")).trim()
            val sm = isoRegex.find(startField)
            if (sm != null) {
                val sYmd = "${sm.groupValues[1]}-${sm.groupValues[2]}-${sm.groupValues[3]}"
                val em = isoRegex.find(endField)
                val eYmd = if (em != null) "${em.groupValues[1]}-${em.groupValues[2]}-${em.groupValues[3]}" else sYmd
                val isRng = eYmd != sYmd && eYmd > sYmd
                val lbl = if (isRng) formatRangeLabel(sYmd, eYmd) else prettyDate(sYmd)
                return ParsedExamDate(sYmd, eYmd, lbl, isRng)
            }

            // 3. Parse examDate string
            val raw = e.optString("examDate", "").trim()
            if (raw.isEmpty()) return null
            val norm = raw.replace('–', '-').replace('—', '-').replace(Regex("\\s+"), " ").trim()

            // 3a. ISO range: 2026-05-23 to 2026-05-29
            Regex("(\\d{4}-\\d{2}-\\d{2})\\s*(?:to|-)\\s*(\\d{4}-\\d{2}-\\d{2})", RegexOption.IGNORE_CASE).find(norm)?.let { m ->
                val sYmd = m.groupValues[1]
                val eYmd = m.groupValues[2]
                val isRng = eYmd > sYmd
                return ParsedExamDate(sYmd, eYmd, if (isRng) formatRangeLabel(sYmd, eYmd) else prettyDate(sYmd), isRng)
            }

            // 3b. Plain ISO single date
            isoRegex.find(norm)?.let { m ->
                val ymd = "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}"
                return ParsedExamDate(ymd, ymd, prettyDate(ymd), false)
            }

            // 3c. Same-month range: "23-29 May 2026" or "23 to 29 May"
            Regex("\\b(\\d{1,2})\\s*(?:to|-)\\s*(\\d{1,2})\\s+([A-Za-z]{3,9})(?:,?\\s*(\\d{4}))?", RegexOption.IGNORE_CASE).find(norm)?.let { m ->
                val d1 = m.groupValues[1].toIntOrNull() ?: return@let
                val d2 = m.groupValues[2].toIntOrNull() ?: return@let
                val mon = MONTH_MAP[m.groupValues[3].lowercase(Locale.US)] ?: return@let
                val yr = m.groupValues[4].toIntOrNull() ?: inferYear(mon, d1)
                val sYmd = validYmd(yr, mon, d1) ?: return@let
                val eYmd = validYmd(yr, mon, d2) ?: sYmd
                val isRng = d2 > d1
                return ParsedExamDate(sYmd, eYmd, if (isRng) formatRangeLabel(sYmd, eYmd) else prettyDate(sYmd), isRng)
            }

            // 3d. Month-first range: "May 23-29, 2026" or "May 23 to 29"
            Regex("\\b([A-Za-z]{3,9})\\s+(\\d{1,2})\\s*(?:to|-)\\s*(\\d{1,2})(?:,?\\s*(\\d{4}))?", RegexOption.IGNORE_CASE).find(norm)?.let { m ->
                val mon = MONTH_MAP[m.groupValues[1].lowercase(Locale.US)] ?: return@let
                val d1 = m.groupValues[2].toIntOrNull() ?: return@let
                val d2 = m.groupValues[3].toIntOrNull() ?: return@let
                val yr = m.groupValues[4].toIntOrNull() ?: inferYear(mon, d1)
                val sYmd = validYmd(yr, mon, d1) ?: return@let
                val eYmd = validYmd(yr, mon, d2) ?: sYmd
                val isRng = d2 > d1
                return ParsedExamDate(sYmd, eYmd, if (isRng) formatRangeLabel(sYmd, eYmd) else prettyDate(sYmd), isRng)
            }

            // 3e. Cross-month range: "28 May - 2 Jun 2026"
            Regex("\\b(\\d{1,2})\\s+([A-Za-z]{3,9})\\s*(?:to|-)\\s*(\\d{1,2})\\s+([A-Za-z]{3,9})(?:,?\\s*(\\d{4}))?", RegexOption.IGNORE_CASE).find(norm)?.let { m ->
                val d1 = m.groupValues[1].toIntOrNull() ?: return@let
                val m1 = MONTH_MAP[m.groupValues[2].lowercase(Locale.US)] ?: return@let
                val d2 = m.groupValues[3].toIntOrNull() ?: return@let
                val m2 = MONTH_MAP[m.groupValues[4].lowercase(Locale.US)] ?: return@let
                val yr = m.groupValues[5].toIntOrNull() ?: inferYear(m1, d1)
                val endYr = if (m2 < m1) yr + 1 else yr
                val sYmd = validYmd(yr, m1, d1) ?: return@let
                val eYmd = validYmd(endYr, m2, d2) ?: sYmd
                return ParsedExamDate(sYmd, eYmd, formatRangeLabel(sYmd, eYmd), true)
            }

            // 3f. Single natural date: "23 May 2026" or "23 May"
            Regex("\\b(\\d{1,2})\\s+([A-Za-z]{3,9})(?:,?\\s*(\\d{4}))?", RegexOption.IGNORE_CASE).find(norm)?.let { m ->
                val d1 = m.groupValues[1].toIntOrNull() ?: return@let
                val mon = MONTH_MAP[m.groupValues[2].lowercase(Locale.US)] ?: return@let
                val yr = m.groupValues[3].toIntOrNull() ?: inferYear(mon, d1)
                val sYmd = validYmd(yr, mon, d1) ?: return@let
                return ParsedExamDate(sYmd, sYmd, prettyDate(sYmd), false)
            }

            // 3g. Single natural month-first: "May 23, 2026"
            Regex("\\b([A-Za-z]{3,9})\\s+(\\d{1,2})(?:,?\\s*(\\d{4}))?", RegexOption.IGNORE_CASE).find(norm)?.let { m ->
                val mon = MONTH_MAP[m.groupValues[1].lowercase(Locale.US)] ?: return@let
                val d1 = m.groupValues[2].toIntOrNull() ?: return@let
                val yr = m.groupValues[3].toIntOrNull() ?: inferYear(mon, d1)
                val sYmd = validYmd(yr, mon, d1) ?: return@let
                return ParsedExamDate(sYmd, sYmd, prettyDate(sYmd), false)
            }

            // 3h. DD/MM/YYYY or DD-MM-YYYY
            Regex("\\b(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})\\b").find(norm)?.let { m ->
                val d1 = m.groupValues[1].toIntOrNull() ?: return@let
                val mon = m.groupValues[2].toIntOrNull() ?: return@let
                val yr = m.groupValues[3].toIntOrNull() ?: return@let
                val sYmd = validYmd(yr, mon, d1) ?: return@let
                return ParsedExamDate(sYmd, sYmd, prettyDate(sYmd), false)
            }
        } catch (_: Exception) {
        }
        return null
    }

    /**
     * v2.19.0: Android home-screen Selected Recruitment widget strictly displays ONLY
     * `selectedRecruitments[]` items, cleanly split into two sections:
     *   1. GOVERNMENT SELECTED
     *   2. PRIVATE SELECTED
     */
    fun recruitmentRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        val selected = arr(study(ctx), "selectedRecruitments")
        val today = todayStr()
        val govtDated = ArrayList<Pair<Int, RowItem>>()
        val govtUndated = ArrayList<RowItem>()
        val privDated = ArrayList<Pair<Int, RowItem>>()
        val privUndated = ArrayList<RowItem>()

        for (i in 0 until selected.length()) {
            val r = selected.optJSONObject(i) ?: continue
            if (r.optBoolean("deleted", false)) continue
            val st = r.optString("status", "")
            if (st.equals("Deleted", ignoreCase = true)) continue
            val sector = r.optString("jobSector", r.optString("sector", "govt")).trim().lowercase(Locale.US)
            val isPrivate = sector == "private"
            val company = r.optString("companyName", "").trim()
            val baseLabel = r.optString("title", "")
                .ifBlank { r.optString("name", "") }
                .ifBlank { r.optString("postName", "") }
                .ifBlank { r.optString("description", "Selected Recruitment") }
            val label = if (isPrivate && company.isNotBlank() && !baseLabel.contains(company, ignoreCase = true)) {
                "$company — $baseLabel"
            } else {
                baseLabel
            }
            var d = r.optString("formEndDate", "")
            if (d.length < 10) d = r.optString("lastDate", "")
            if (d.length < 10) d = r.optString("applyEndDate", "")
            if (d.length < 10) d = r.optString("examDate", "")
            val parsedDays = if (d.length >= 10) daysBetween(today, d.substring(0, 10)) else null
            if (parsedDays != null && parsedDays >= 0) {
                val meta = if (parsedDays == 0) "Today" else "$parsedDays d"
                val row = RowItem("$label  ·  $meta", false, "", "", marker = "bullet")
                if (isPrivate) privDated.add(parsedDays to row) else govtDated.add(parsedDays to row)
            } else {
                val badge = if (st.isNotBlank() && !st.equals("Pending", ignoreCase = true)) st else "Selected"
                val row = RowItem("$label  ·  $badge", false, "", "", marker = "bullet")
                if (isPrivate) privUndated.add(row) else govtUndated.add(row)
            }
        }
        govtDated.sortBy { it.first }
        privDated.sortBy { it.first }
        val govtTotal = govtDated.size + govtUndated.size
        val privTotal = privDated.size + privUndated.size
        if (govtTotal > 0 || privTotal > 0) {
            out.add(RowItem("GOVERNMENT ($govtTotal)", false, "", "", header = true))
            if (govtTotal == 0) {
                out.add(RowItem("No selected government jobs", false, "", "", marker = "none"))
            } else {
                govtDated.forEach { out.add(it.second) }
                govtUndated.forEach { out.add(it) }
            }
            out.add(RowItem("PRIVATE ($privTotal)", false, "", "", header = true))
            if (privTotal == 0) {
                out.add(RowItem("No selected private jobs", false, "", "", marker = "none"))
            } else {
                privDated.forEach { out.add(it.second) }
                privUndated.forEach { out.add(it) }
            }
        }
        return out
    }

    fun examRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        val exams = arr(study(ctx), "exams")
        val today = todayStr()
        val list = ArrayList<Pair<Int, RowItem>>()
        val tbaList = ArrayList<RowItem>()
        for (i in 0 until exams.length()) {
            val e = exams.optJSONObject(i) ?: continue
            if (e.optBoolean("deleted", false)) continue
            val st = e.optString("status", "")
            val resSt = e.optString("resultStatus", "")
            if (st == "Recruitment Completed" || st == "Not Qualified" || resSt == "Not Qualified") continue
            val name = e.optString("name", "Exam")
            val parsed = parseExamDateRange(e)
            if (parsed != null) {
                val days = daysBetween(today, parsed.startYmd)
                if (days != null && days >= 0) {
                    val dayTxt = if (days == 0) "Today" else "$days d"
                    val rowTxt = if (parsed.isRange) "$name  ·  $dayTxt (${parsed.rangeLabel})" else "$name  ·  $dayTxt"
                    list.add(days to RowItem(rowTxt, false, "", "", marker = "bullet"))
                    continue
                }
            }
            val stageBadge = if (st.isNotBlank()) st else "Applied"
            tbaList.add(RowItem("$name  ·  $stageBadge", false, "", "", marker = "bullet"))
        }
        list.sortBy { it.first }
        list.forEach { out.add(it.second) }
        tbaList.forEach { out.add(it) }
        return out
    }

    // --------------------------------------------------------- mark complete

    /**
     * Optimistically mark a task complete in the LOCAL cache only - no network.
     * Called the instant the user taps a tick-box, so the widget redraws the row
     * as completed immediately (no spinner, no waiting). Returns true when the
     * cached data actually changed.
     */
    fun markCompleteLocal(ctx: Context, kind: String, id: String, chapterId: String): Boolean {
        if (id.isBlank()) return false
        return try {
            val cached = prefs(ctx).getString(KEY_JSON, null) ?: return false
            val root = JSONObject(cached)
            val data = root.optJSONObject("data") ?: root
            val today = todayStr()
            var changed = false
            if (kind == "other") {
                val tasks = data.optJSONArray("otherTasks")
                if (tasks != null) {
                    for (i in 0 until tasks.length()) {
                        val t = tasks.optJSONObject(i) ?: continue
                        if (t.optString("id", "") == id) {
                            if (t.optBoolean("isRepeating", false)) {
                                t.put("lastCompletedDate", today)
                            } else {
                                t.put("status", "Completed")
                                t.put("completedDate", today)
                            }
                            changed = true
                        }
                    }
                }
                val postponed = data.optJSONArray("postponedOtherTasks")
                if (postponed != null) {
                    for (i in 0 until postponed.length()) {
                        val t = postponed.optJSONObject(i) ?: continue
                        if (t.optString("id", "") == id) {
                            t.put("status", "Completed")
                            t.put("completedDate", today)
                            changed = true
                        }
                    }
                }
            } else {
                val plan = findTodayPlanObj(data)
                if (plan != null) {
                    val done = plan.optJSONArray("completedSubjects") ?: JSONArray()
                    var has = false
                    for (i in 0 until done.length()) if (done.optString(i) == id) has = true
                    if (!has) {
                        done.put(id)
                        plan.put("completedSubjects", done)
                        changed = true
                    }
                    // also record it in the app's "completed tasks" list
                    val ct = plan.optJSONArray("completedTasks") ?: JSONArray()
                    var dup = false
                    for (i in 0 until ct.length()) {
                        val o = ct.optJSONObject(i) ?: continue
                        if (o.optString("subjectId", "") == id && o.optString("chapterId", "") == chapterId) dup = true
                    }
                    if (!dup) {
                        ct.put(JSONObject().put("type", "chapter").put("subjectId", id).put("chapterId", chapterId))
                        plan.put("completedTasks", ct)
                    }
                }
                // Also mark the chapter Completed in subjects[] (supports array & legacy object forms)
                val subjects = data.optJSONArray("subjects")
                if (subjects != null) {
                    for (sIdx in 0 until subjects.length()) {
                        val s = subjects.optJSONObject(sIdx) ?: continue
                        if (s.optString("id", "") == id || s.optString("name", "") == id) {
                            for (ch in chaptersOf(s)) {
                                if (chapterId.isBlank() || ch.optString("id", "") == chapterId) {
                                    ch.put("status", "Completed")
                                    ch.put("completed", true)
                                    ch.put("dateCompleted", today)
                                    changed = true
                                    break
                                }
                            }
                        }
                    }
                }
            }
            if (changed) prefs(ctx).edit().putString(KEY_JSON, root.toString()).putLong(KEY_TS, System.currentTimeMillis()).commit()
            changed
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Removes any cached server data and clears a stuck "refreshing" flag (used by
     * the Repair action). The saved URL and sync key are kept.
     */
    fun clearCache(ctx: Context) {
        try {
            prefs(ctx).edit()
                .remove(KEY_JSON)
                .remove(KEY_TS)
                .putBoolean(KEY_BUSY, false)
                .apply()
        } catch (e: Exception) {
        }
    }

    /**
     * v2.18.24: Full reset wipe for Android Studio app — clears cached study JSON,
     * saved account sync key, and redraws all home-screen widgets to empty immediately.
     */
    fun clearForReset(ctx: Context) {
        try {
            prefs(ctx).edit()
                .remove(KEY_JSON)
                .remove(KEY_TS)
                .remove(KEY_SYNC)
                .putBoolean(KEY_BUSY, false)
                .apply()
            updateAllWidgets(ctx)
            try {
                ReminderScheduler.clearForReset(ctx)
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }
    }

    /** Tick a task from the widget: GET the data, flip it, POST it back. */
    fun markComplete(ctx: Context, kind: String, id: String, chapterId: String): Boolean {
        val urlStr = endpoint(ctx) ?: return false
        if (id.isBlank()) return false
        return try {
            val freshUrl = if (urlStr.contains("?")) "$urlStr&fresh=1" else "$urlStr?fresh=1"
            val conn = (URL(freshUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("Accept", "application/json")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val root = JSONObject(body).optJSONObject("data") ?: JSONObject(body)
            val today = todayStr()

            if (kind == "other") {
                val tasks = root.optJSONArray("otherTasks") ?: JSONArray()
                for (i in 0 until tasks.length()) {
                    val t = tasks.optJSONObject(i) ?: continue
                    if (t.optString("id", "") == id) {
                        if (t.optBoolean("isRepeating", false)) {
                            t.put("lastCompletedDate", today)
                        } else {
                            t.put("status", "Completed")
                            t.put("completedDate", today)
                        }
                    }
                }
                val postponed = root.optJSONArray("postponedOtherTasks")
                if (postponed != null) {
                    for (i in 0 until postponed.length()) {
                        val t = postponed.optJSONObject(i) ?: continue
                        if (t.optString("id", "") == id) {
                            t.put("status", "Completed")
                            t.put("completedDate", today)
                        }
                    }
                }
            } else {
                val plan = findTodayPlanObj(root)
                if (plan != null) {
                    val done = plan.optJSONArray("completedSubjects") ?: JSONArray()
                    var has = false
                    for (i in 0 until done.length()) if (done.optString(i) == id) has = true
                    if (!has) done.put(id)
                    plan.put("completedSubjects", done)
                    val ct = plan.optJSONArray("completedTasks") ?: JSONArray()
                    var dup = false
                    for (i in 0 until ct.length()) {
                        val o = ct.optJSONObject(i) ?: continue
                        if (o.optString("subjectId", "") == id && o.optString("chapterId", "") == chapterId) dup = true
                    }
                    if (!dup) {
                        ct.put(JSONObject().put("type", "chapter").put("subjectId", id).put("chapterId", chapterId))
                        plan.put("completedTasks", ct)
                    }
                }
                val subjects = root.optJSONArray("subjects")
                if (subjects != null) {
                    for (sIdx in 0 until subjects.length()) {
                        val s = subjects.optJSONObject(sIdx) ?: continue
                        val sId = s.optString("id", "")
                        val sName = s.optString("name", "")
                        if (sId == id || sName == id) {
                            for (ch in chaptersOf(s)) {
                                val chId = ch.optString("id", "")
                                if (chapterId.isBlank() || chId == chapterId) {
                                    ch.put("status", "Completed")
                                    ch.put("completed", true)
                                    ch.put("dateCompleted", today)
                                    val ledger = root.optJSONObject("completedChaptersLedger") ?: JSONObject()
                                    val ledgerEntry = JSONObject()
                                        .put("subjectId", sId)
                                        .put("subjectName", sName)
                                        .put("chapterId", chId)
                                        .put("chapterName", ch.optString("name", ""))
                                        .put("dateCompleted", today)
                                        .put("lockedAt", System.currentTimeMillis())
                                    ledger.put("$sId::$chId", ledgerEntry)
                                    root.put("completedChaptersLedger", ledger)
                                    break
                                }
                            }
                        }
                    }
                }
            }

            root.put("updatedAt", System.currentTimeMillis())
            val payload = JSONObject()
                .put("data", root)
                .put("sourceDeviceId", "android_widget")
            val post = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("Content-Type", "application/json")
            }
            post.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = post.responseCode
            post.disconnect()
            val ok = code in 200..299
            if (ok) {
                try {
                    val wrapped = JSONObject().put("success", true).put("data", root)
                    prefs(ctx).edit().putString(KEY_JSON, wrapped.toString()).putLong(KEY_TS, System.currentTimeMillis()).commit()
                } catch (e: Exception) {
                }
            }
            ok
        } catch (e: Exception) {
            false
        }
    }

    // ------------------------------------------------------------- helpers

    fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /**
     * Day N of the user's own routine.
     *
     * A guest / fresh install has no start date at all, so it must show Day 1.
     * A signed-in account counts from ITS OWN start date, which the web app can
     * store under a few different keys depending on its version - so every known
     * key is tried, and if none is present we fall back to the EARLIEST day that
     * exists in the user's own dailyPlan history. That way the number is always
     * the account's real day number and never a wrong 1.
     */
    fun dayOfRoutine(ctx: Context): Int {
        try {
            val s = study(ctx) ?: return 1
            val settings = s.optJSONObject("settings")
            val candidates = ArrayList<String>()
            for (k in arrayOf("startDate", "studyStartDate", "start_date", "routineStartDate")) {
                val v = settings?.optString(k, "") ?: ""
                if (v.length >= 10) candidates.add(v.substring(0, 10))
            }
            val topLevel = s.optString("startDate", "")
            if (topLevel.length >= 10) candidates.add(topLevel.substring(0, 10))
            for (start in candidates) {
                val d = daysBetween(start, todayStr())
                if (d != null) return (d + 1).coerceAtLeast(1)
            }
            // fallback: the first day this account has a plan for
            val plans = s.optJSONObject("dailyPlan")
            if (plans != null) {
                val keys = plans.keys()
                var earliest = ""
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k.length < 10) continue
                    if (earliest.isEmpty() || k.substring(0, 10) < earliest) earliest = k.substring(0, 10)
                }
                if (earliest.isNotEmpty()) {
                    val d = daysBetween(earliest, todayStr())
                    if (d != null) return (d + 1).coerceAtLeast(1)
                }
            }
        } catch (e: Exception) {
        }
        return 1
    }

    fun daysBetween(fromYmd: String, toYmd: String): Int? {
        return try {
            val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val a = f.parse(fromYmd) ?: return null
            val b = f.parse(toYmd) ?: return null
            TimeUnit.MILLISECONDS.toDays(b.time - a.time).toInt()
        } catch (e: Exception) {
            null
        }
    }

    fun prettyDate(ymd: String?): String {
        if (ymd.isNullOrBlank() || ymd.length < 10) return ""
        return try {
            val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val d = f.parse(ymd.substring(0, 10)) ?: return ""
            SimpleDateFormat("d MMM", Locale.US).format(d)
        } catch (e: Exception) { "" }
    }

    fun relTime(ts: Long): String {
        if (ts <= 0L) return "not synced"
        val mins = TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - ts)
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "$mins min ago"
            mins < 1440 -> "${mins / 60} hr ago"
            else -> "${mins / 1440} d ago"
        }
    }

    fun refreshPendingIntent(ctx: Context, requestCode: Int): PendingIntent {
        val i = Intent(ctx, RefreshReceiver::class.java).setAction(RefreshReceiver.ACTION_REFRESH)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        flags = flags or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, requestCode, i, flags)
    }

    /** Tapping a row's tick-box marks that task complete on the server. */
    fun tickPendingIntent(ctx: Context, row: RowItem, requestCode: Int): PendingIntent {
        val i = Intent(ctx, TaskActionReceiver::class.java)
            .setAction(TaskActionReceiver.ACTION_TICK)
            .putExtra(TaskActionReceiver.EXTRA_KIND, row.kind)
            .putExtra(TaskActionReceiver.EXTRA_ID, row.id)
            .putExtra(TaskActionReceiver.EXTRA_CHAPTER, row.chapterId)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        flags = flags or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, requestCode, i, flags)
    }

    /**
     * Opens the app. When [tab] is given the app is opened on THAT page inside the
     * web app (deep link to the right tab) instead of just the home screen.
     */
    fun openAppPendingIntent(ctx: Context, tab: String = ""): PendingIntent? {
        return try {
            val i = Intent(ctx, WebAppActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                if (tab.isNotBlank()) putExtra(WebAppActivity.EXTRA_TAB, tab)
            }
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            flags = flags or PendingIntent.FLAG_IMMUTABLE
            PendingIntent.getActivity(ctx, 9001 + tab.hashCode(), i, flags)
        } catch (e: Exception) {
            // fall back to a plain launch
            try {
                val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                    ?: return null
                var flags = PendingIntent.FLAG_UPDATE_CURRENT
                flags = flags or PendingIntent.FLAG_IMMUTABLE
                PendingIntent.getActivity(ctx, 9001, launch, flags)
            } catch (e2: Exception) {
                null
            }
        }
    }

    /** true when there is real cached data to draw (otherwise the widgets say so). */
    fun hasData(ctx: Context): Boolean = study(ctx) != null

    /**
     * Push fresh RemoteViews straight to every widget instance. We update the
     * widgets DIRECTLY (instead of broadcasting ACTION_APPWIDGET_UPDATE) so the
     * data that was just fetched actually reaches the screen, and so a refresh
     * can never loop back into the update receiver.
     */
    /** Returns the validated http/https URL configured for the Today's Current Affairs widget, or "". */
    fun currentAffairsUrl(ctx: Context): String {
        return try {
            val raw = study(ctx)?.optJSONObject("currentAffairsWidget")?.optString("url", "")?.trim().orEmpty()
            if (raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true)) raw else ""
        } catch (_: Exception) {
            ""
        }
    }

    /** Returns the display title for the Today's Current Affairs widget. */
    fun currentAffairsTitle(ctx: Context): String {
        return try {
            study(ctx)?.optJSONObject("currentAffairsWidget")?.optString("title", "")?.trim()
                ?.ifBlank { "आज का करंट अफेयर" } ?: "आज का करंट अफेयर"
        } catch (_: Exception) {
            "आज का करंट अफेयर"
        }
    }

    /** Safe browser PendingIntent using ACTION_VIEW, FLAG_ACTIVITY_NEW_TASK, FLAG_IMMUTABLE, and unique requestCode. */
    fun openUrlPendingIntent(ctx: Context, url: String): PendingIntent? {
        val clean = url.trim()
        if (!(clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true))) return null
        return try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            PendingIntent.getActivity(
                ctx,
                clean.hashCode(),
                i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Schedules an automatic midnight refresh (00:00:05 local time) so all widgets roll over at 12:00 AM. */
    fun scheduleMidnightWidgetRefresh(ctx: Context) {
        try {
            val app = ctx.applicationContext
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 5)
                set(Calendar.MILLISECOND, 0)
            }
            val i = Intent(app, SmartNotifReceiver::class.java).setAction(ACTION_MIDNIGHT_WIDGET_REFRESH)
            val pi = PendingIntent.getBroadcast(
                app,
                7799,
                i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }
        } catch (_: Exception) {
        }
    }

    fun updateAllWidgets(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val classes = listOf(
            DayWidgetProvider::class.java,
            ExamWidgetProvider::class.java,
            RecruitWidgetProvider::class.java,
            OtherTasksWidgetProvider::class.java,
            ProgressWidgetProvider::class.java,
            TodayWidgetProvider::class.java,
            TodayTaskWidgetProvider::class.java,
            ClockWidgetProvider::class.java,
            CurrentAffairsWidgetProvider::class.java
        )
        val renders: List<(Context, Int) -> RemoteViews> = listOf(
            WidgetRenderer::day,
            WidgetRenderer::exam,
            WidgetRenderer::recruit,
            WidgetRenderer::otherTasks,
            WidgetRenderer::progress,
            WidgetRenderer::today,
            WidgetRenderer::todayTask,
            WidgetRenderer::clock,
            WidgetRenderer::currentAffairs
        )
        for (i in classes.indices) {
            // a failure in one widget class must never stop the others
            try {
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, classes[i]))
                if (ids.isNotEmpty()) {
                    for (id in ids) {
                        try {
                            mgr.updateAppWidget(id, renders[i](ctx, id))
                        } catch (e: Exception) {
                            // one bad widget must not stop the others
                        }
                    }
                    try {
                        mgr.notifyAppWidgetViewDataChanged(ids, R.id.w_list)
                    } catch (e: Exception) {
                    }
                }
            } catch (e: Exception) {
                // ignore - keep updating the remaining widgets
            }
        }
    }

    /**
     * Fetch fresh data from the server and redraw every widget. Shows the
     * in-flight refresh icon only when [showSpinner] is true so automatic background
     * ticks never flicker or cause double redraw races.
     */
    fun refreshAndUpdate(ctx: Context, showSpinner: Boolean = false) {
        if (showSpinner) {
            setRefreshing(ctx, true)
            updateAllWidgets(ctx)
        }
        refresh(ctx, forceFresh = showSpinner)
        if (showSpinner || isRefreshing(ctx)) {
            setRefreshing(ctx, false)
        }
        updateAllWidgets(ctx)
        try {
            scheduleMidnightWidgetRefresh(ctx)
            ReminderScheduler.reschedule(ctx)
            SmartNotificationEngine.scheduleClockItems(ctx)
            SmartNotificationEngine.evaluateBackgroundAlerts(ctx)
        } catch (e: Exception) {
        }
    }

    /** "2 min ago" style text shown next to the refresh icon on every widget. */
    fun lastUpdateLabel(ctx: Context): String {
        val ts = lastSync(ctx)
        if (ts <= 0L) return "not synced"
        val mins = TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - ts)
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "$mins min ago"
            mins < 1440 -> "${mins / 60} hr ago"
            else -> "${mins / 1440} d ago"
        }
    }

    /** Template intent for list rows (the row supplies which task was tapped). */
    fun tickTemplate(ctx: Context): PendingIntent {
        val i = Intent(ctx, TaskActionReceiver::class.java).setAction(TaskActionReceiver.ACTION_TICK)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        flags = flags or PendingIntent.FLAG_MUTABLE
        return PendingIntent.getBroadcast(ctx, 7001, i, flags)
    }

    fun examDays(ctx: Context): Int? {
        val exams = arr(study(ctx), "exams")
        val today = todayStr()
        var best: Int? = null
        for (i in 0 until exams.length()) {
            val e = exams.optJSONObject(i) ?: continue
            if (e.optBoolean("deleted", false)) continue
            val st = e.optString("status", "")
            val resSt = e.optString("resultStatus", "")
            if (st == "Recruitment Completed" || st == "Not Qualified" || resSt == "Not Qualified") continue
            val parsed = parseExamDateRange(e) ?: continue
            val days = daysBetween(today, parsed.startYmd) ?: continue
            if (days >= 0 && (best == null || days < best!!)) best = days
        }
        return best
    }

    fun recruitDays(ctx: Context): Int? {
        val selected = arr(study(ctx), "selectedRecruitments")
        val today = todayStr()
        var best: Int? = null
        for (i in 0 until selected.length()) {
            val r = selected.optJSONObject(i) ?: continue
            if (r.optBoolean("deleted", false)) continue
            if (r.optString("status", "").equals("Deleted", ignoreCase = true)) continue
            var d = r.optString("formEndDate", "")
            if (d.length < 10) d = r.optString("lastDate", "")
            if (d.length < 10) d = r.optString("applyEndDate", "")
            if (d.length < 10) d = r.optString("examDate", "")
            if (d.length < 10) continue
            val days = daysBetween(today, d.substring(0, 10)) ?: continue
            if (days >= 0 && (best == null || days < best!!)) best = days
        }
        return best
    }

    /** Rows for the Day widget. */
    fun dayRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        val s = study(ctx)
        val exams = arr(s, "exams")
        val today = todayStr()
        var name = ""
        var rangeLbl = ""
        var best = Int.MAX_VALUE
        for (i in 0 until exams.length()) {
            val e = exams.optJSONObject(i) ?: continue
            if (e.optBoolean("deleted", false)) continue
            val st = e.optString("status", "")
            val resSt = e.optString("resultStatus", "")
            if (st == "Recruitment Completed" || st == "Not Qualified" || resSt == "Not Qualified") continue
            val parsed = parseExamDateRange(e) ?: continue
            val days = daysBetween(today, parsed.startYmd) ?: continue
            if (days >= 0 && days < best) {
                best = days
                name = e.optString("name", "")
                rangeLbl = if (parsed.isRange) " (${parsed.rangeLabel})" else ""
            }
        }
        if (name.isNotBlank()) {
            out.add(RowItem("TARGET · $name$rangeLbl", false, "", "", marker = "bullet"))
            val cntTxt = if (best == 0) "EXAM TODAY" else "$best DAYS LEFT"
            out.add(RowItem(cntTxt, false, "", "", marker = "bullet", big = true))
        }
        return out
    }

    /** Rows for the Progress widget (today + per-subject chapters). The 7-day bar
     *  graph is a real RemoteViews graph drawn by the renderer, not text here. */
    fun progressRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        val today = todayRows(ctx)
        out.add(RowItem("Today: ${today.count { it.done }} / ${today.size} done", false, "", "", marker = "none"))
        val subjects = arr(study(ctx), "subjects")
        for (i in 0 until subjects.length()) {
            val s = subjects.optJSONObject(i) ?: continue
            val chapters = chaptersOf(s)
            if (chapters.isEmpty()) continue
            var d = 0
            for (c in chapters) {
                if (c.optString("status", "") == "Completed" || c.optBoolean("completed", false)) d++
            }
            out.add(RowItem("${s.optString("name", "Subject")}  ${d}/${chapters.size}", false, "", "", marker = "none"))
        }
        return out
    }

    /**
     * Correct done/total counts for one day's plan. `total` = the number of task
     * items (tasks map + manualTasks); `done` = how many of those belong to a
     * subject that is in `completedSubjects`. This keeps the two sides in the
     * SAME unit, so the percentage can never exceed 100.
     */
    private fun planCounts(plan: JSONObject?): Pair<Int, Int> {
        if (plan == null) return 0 to 0
        val done = plan.optJSONArray("completedSubjects") ?: JSONArray()
        fun subDone(sub: String): Boolean {
            if (sub.isBlank()) return false
            for (i in 0 until done.length()) if (done.optString(i) == sub) return true
            return false
        }
        val pairs = planTaskPairs(plan)
        var d = 0
        for ((sub, _) in pairs) if (subDone(sub)) d++
        return d to pairs.size
    }

    /** The last 7 days (oldest first) as small stats for the real bar graph. */
    fun last7Days(ctx: Context): List<DayStat> {
        val out = ArrayList<DayStat>()
        val plan = study(ctx)?.optJSONObject("dailyPlan")
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val lab = SimpleDateFormat("EEE", Locale.US)
        for (i in 6 downTo 0) {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, -i)
            val p = plan?.optJSONObject(fmt.format(c.time))
            val (d, t) = planCounts(p)
            val pct = if (t > 0) ((d * 100) / t).coerceIn(0, 100) else 0
            out.add(DayStat(lab.format(c.time), pct, d, t))
        }
        return out
    }

    /** Exams happening today, tomorrow or the day after - shown as a countdown. */
    fun imminentExamRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()
        val exams = arr(study(ctx), "exams")
        val today = todayStr()
        val list = ArrayList<Pair<Int, RowItem>>()
        for (i in 0 until exams.length()) {
            val e = exams.optJSONObject(i) ?: continue
            if (e.optBoolean("deleted", false)) continue
            val parsed = parseExamDateRange(e) ?: continue
            val days = daysBetween(today, parsed.startYmd) ?: continue
            if (days < 0 || days > 2) continue
            val name = e.optString("name", "Exam")
            val whenTxt = when (days) {
                0 -> "TODAY"
                1 -> "1 day left"
                else -> "$days days left"
            }
            val rng = if (parsed.isRange) " (${parsed.rangeLabel})" else ""
            list.add(days to RowItem("$name  ·  $whenTxt$rng", false, "", "", marker = "bullet"))
        }
        list.sortBy { it.first }
        list.forEach { out.add(it.second) }
        return out
    }

    /** The combined "Today's Plan" list: three sections in one widget. */
    fun todayPlanRows(ctx: Context): List<RowItem> {
        val out = ArrayList<RowItem>()

        out.add(RowItem("TODAY'S TASK", false, "", "", header = true))
        // The app's own "Today's Task" tab, in its order: the study tasks
        // (priority / chapters / lectures / revisions / manual) followed by the
        // day's other tasks - exactly what renderTodaysPlan() builds.
        val t = try { todayStudyRows(ctx) } catch (e: Exception) { emptyList() }
        if (t.isEmpty()) out.add(RowItem("Nothing planned for today", false, "", "", marker = "none"))
        else out.addAll(t)

        out.add(RowItem("OTHER TASKS", false, "", "", header = true))
        val o = try { otherTasksTodayRows(ctx) } catch (e: Exception) { emptyList() }
        if (o.isEmpty()) out.add(RowItem("No other tasks today", false, "", "", marker = "none"))
        else out.addAll(o)

        out.add(RowItem("EXAMS", false, "", "", header = true))
        val e = imminentExamRows(ctx)
        if (e.isEmpty()) out.add(RowItem("No exams in the next 2 days", false, "", "", marker = "none"))
        else out.addAll(e)

        return out
    }

    fun arr(o: JSONObject?, name: String): JSONArray = o?.optJSONArray(name) ?: JSONArray()
}
