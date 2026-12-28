package com.studytracker.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Widget settings.
 *
 * The app URL and the sync key are filled in AUTOMATICALLY and shown READ-ONLY -
 * the user never types them. The URL comes from the built-in launch_url string
 * resource; the sync key is read from the web page's own storage by
 * WebAppActivity and saved into the widget preferences. If the key is not
 * available yet, a clear message ("Open the app and sign in once") is shown and
 * the screen refreshes it automatically.
 *
 * The screen also lists all seven widgets, each with an "Add to home screen"
 * button (AppWidgetManager.requestPinAppWidget, with a clear fallback). The
 * existing Save / Refresh / Refresh widgets now controls and the two sliders are
 * kept.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var urlValue: TextView
    private lateinit var keyValue: TextView
    private lateinit var status: TextView

    // Polls for the sync key while this screen is visible: it may arrive from the
    // web page a moment after the screen opens.
    private val ui = Handler(Looper.getMainLooper())
    private var keyPollTries = 0
    private val keyPoll = object : Runnable {
        override fun run() {
            try {
                refreshReadOnlyValues()
                if (WidgetData.syncKey(this@SettingsActivity).isNotEmpty() || keyPollTries++ > 20) return
                ui.postDelayed(this, 1500)
            } catch (e: Exception) {
                // ignore - the screen simply keeps what it has
            }
        }
    }

    private data class WidgetEntry(val labelRes: Int, val kind: String, val provider: Class<*>)

    /** The nine widgets, each with its label, kind key (for per-widget text size) and provider. */
    private val widgets = listOf(
        WidgetEntry(R.string.w_day, "day", DayWidgetProvider::class.java),
        WidgetEntry(R.string.w_exam, "exam", ExamWidgetProvider::class.java),
        WidgetEntry(R.string.w_recruit, "recruit", RecruitWidgetProvider::class.java),
        WidgetEntry(R.string.w_other, "other", OtherTasksWidgetProvider::class.java),
        WidgetEntry(R.string.w_progress, "progress", ProgressWidgetProvider::class.java),
        WidgetEntry(R.string.w_today, "today", TodayWidgetProvider::class.java),
        WidgetEntry(R.string.w_todaytask, "todaytask", TodayTaskWidgetProvider::class.java),
        WidgetEntry(R.string.w_clock, "clock", ClockWidgetProvider::class.java),
        WidgetEntry(R.string.w_current_affairs, "currentaffairs", CurrentAffairsWidgetProvider::class.java)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        urlValue = findViewById(R.id.lbl_url_value)
        keyValue = findViewById(R.id.lbl_key_value)
        status = findViewById(R.id.lbl_status)
        val bar = findViewById<SeekBar>(R.id.in_opacity)
        val tsBar = findViewById<SeekBar>(R.id.in_textsize)
        val tsLabel = findViewById<TextView>(R.id.lbl_textsize)
        val tsPrevTitle = findViewById<TextView>(R.id.lbl_textsize_preview_title)
        val tsPrevBody = findViewById<TextView>(R.id.lbl_textsize_preview_body)
        val bulletPrevImg = findViewById<ImageView>(R.id.img_bullet_preview)
        val bulletSizeBar = findViewById<SeekBar>(R.id.in_bulletsize)
        val bulletSizeLabel = findViewById<TextView>(R.id.lbl_bulletsize)
        val btnBulletCircle = findViewById<Button>(R.id.btn_bullet_circle)
        val btnBulletSquare = findViewById<Button>(R.id.btn_bullet_square)
        val btnBulletDiamond = findViewById<Button>(R.id.btn_bullet_diamond)
        val btnBulletArrow = findViewById<Button>(R.id.btn_bullet_arrow)
        val label = findViewById<TextView>(R.id.lbl_opacity)

        // The URL is automatic: take it from the built-in launch_url resource and
        // store it, so the widgets always have the right address and the user never
        // types anything.
        try {
            WidgetData.save(this, getString(R.string.launch_url), WidgetData.syncKey(this))
        } catch (e: Exception) {
        }
        refreshReadOnlyValues()

        fun updateTextPreview(scalePct: Int) {
            val s = scalePct.coerceIn(60, 180)
            tsLabel.text = "Global widget text size: ${s}% (60% – 180%)"
            tsPrevTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10f * s / 100f)
            tsPrevBody.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f * s / 100f)
        }

        fun updateBulletPreview() {
            val st = WidgetData.bulletStyle(this)
            val bPct = WidgetData.bulletSize(this)
            bulletSizeLabel.text = "Global bullet size: ${bPct}% (60% – 180%)"
            val resId = when (st) {
                "square" -> R.drawable.ic_bullet_square_green
                "diamond" -> R.drawable.ic_bullet_diamond_green
                "arrow" -> R.drawable.ic_bullet_arrow_green
                else -> R.drawable.ic_bullet_green
            }
            bulletPrevImg.setImageResource(resId)
            val px = dp((20f * bPct / 100f).toInt().coerceIn(12, 38))
            val lp = bulletPrevImg.layoutParams
            lp.width = px
            lp.height = px
            bulletPrevImg.layoutParams = lp
            btnBulletCircle.text = if (st == "circle") "✓ ● Circle" else "● Circle"
            btnBulletSquare.text = if (st == "square") "✓ ■ Square" else "■ Square"
            btnBulletDiamond.text = if (st == "diamond") "✓ ◆ Diamond" else "◆ Diamond"
            btnBulletArrow.text = if (st == "arrow") "✓ ▸ Arrow" else "▸ Arrow"
        }

        bar.progress = (WidgetData.opacity(this) - 30).coerceIn(0, 70)
        label.text = "Widget transparency: ${WidgetData.opacity(this)}%"
        val curScale = WidgetData.textScale(this)
        tsBar.progress = (curScale - 60).coerceIn(0, 120)
        updateTextPreview(curScale)
        bulletSizeBar.progress = (WidgetData.bulletSize(this) - 60).coerceIn(0, 120)
        updateBulletPreview()
        status.text = WidgetData.statusLine(this)

        fun setGlobalBulletShape(shape: String) {
            WidgetData.saveBulletStyle(this, shape)
            updateBulletPreview()
            buildWidgetButtons()
            WidgetData.updateAllWidgets(this)
            Toast.makeText(this, "Bullet shape: $shape", Toast.LENGTH_SHORT).show()
        }
        btnBulletCircle.setOnClickListener { setGlobalBulletShape("circle") }
        btnBulletSquare.setOnClickListener { setGlobalBulletShape("square") }
        btnBulletDiamond.setOnClickListener { setGlobalBulletShape("diamond") }
        btnBulletArrow.setOnClickListener { setGlobalBulletShape("arrow") }

        bulletSizeBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val pct = (p + 60).coerceIn(60, 180)
                bulletSizeLabel.text = "Global bullet size: ${pct}% (60% – 180%)"
                val px = dp((20f * pct / 100f).toInt().coerceIn(12, 38))
                val lp = bulletPrevImg.layoutParams
                lp.width = px
                lp.height = px
                bulletPrevImg.layoutParams = lp
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                val v = ((sb?.progress ?: 40) + 60).coerceIn(60, 180)
                WidgetData.saveBulletSize(this@SettingsActivity, v)
                updateBulletPreview()
                buildWidgetButtons()
                WidgetData.updateAllWidgets(this@SettingsActivity)
            }
        })

        tsBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                updateTextPreview(p + 60)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                val v = (sb?.progress ?: 40) + 60
                WidgetData.saveTextScale(this@SettingsActivity, v)
                buildWidgetButtons()
                WidgetData.updateAllWidgets(this@SettingsActivity)
            }
        })

        // Quick 1-tap text size presets (75% / 100% / 130% / 160%) + Reset All
        fun applyGlobalTextPreset(pct: Int) {
            val clamped = pct.coerceIn(60, 180)
            tsBar.progress = clamped - 60
            updateTextPreview(clamped)
            WidgetData.saveTextScale(this, clamped)
            buildWidgetButtons()
            WidgetData.updateAllWidgets(this)
            Toast.makeText(this, "Widget text size: ${clamped}%", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btn_ts_75).setOnClickListener { applyGlobalTextPreset(75) }
        findViewById<Button>(R.id.btn_ts_100).setOnClickListener { applyGlobalTextPreset(100) }
        findViewById<Button>(R.id.btn_ts_130).setOnClickListener { applyGlobalTextPreset(130) }
        findViewById<Button>(R.id.btn_ts_160).setOnClickListener { applyGlobalTextPreset(160) }
        findViewById<Button>(R.id.btn_ts_reset_all).setOnClickListener {
            WidgetData.resetAllWidgetTextScales(this)
            tsBar.progress = 40
            bulletSizeBar.progress = 40
            updateTextPreview(100)
            updateBulletPreview()
            buildWidgetButtons()
            WidgetData.updateAllWidgets(this)
            Toast.makeText(this, "All 9 widgets reset to 100% text & Circle bullets", Toast.LENGTH_SHORT).show()
        }

        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                label.text = "Widget transparency: ${p + 30}%"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                val v = (sb?.progress ?: 70) + 30
                WidgetData.saveOpacity(this@SettingsActivity, v)
                WidgetData.updateAllWidgets(this@SettingsActivity)
            }
        })

        // Card density preset buttons (Compact / Normal / Large)
        val btnCompact = findViewById<Button>(R.id.btn_density_compact)
        val btnNormal = findViewById<Button>(R.id.btn_density_normal)
        val btnLarge = findViewById<Button>(R.id.btn_density_large)
        fun refreshDensityUi() {
            val d = WidgetData.cardDensity(this)
            btnCompact.text = if (d == "compact") "✓ Compact" else "Compact"
            btnNormal.text = if (d == "normal") "✓ Normal" else "Normal"
            btnLarge.text = if (d == "large") "✓ Large" else "Large"
        }
        fun setDensity(d: String) {
            WidgetData.saveCardDensity(this, d)
            refreshDensityUi()
            WidgetData.updateAllWidgets(this)
            Toast.makeText(this, "Widget spacing: $d", Toast.LENGTH_SHORT).show()
        }
        btnCompact.setOnClickListener { setDensity("compact") }
        btnNormal.setOnClickListener { setDensity("normal") }
        btnLarge.setOnClickListener { setDensity("large") }
        refreshDensityUi()

        findViewById<Button>(R.id.btn_save).setOnClickListener {
            saveAll(bar, tsBar)
            Toast.makeText(this, "Saved & applied to all 9 widgets", Toast.LENGTH_SHORT).show()
            WidgetData.updateAllWidgets(this)
            status.text = WidgetData.statusLine(this)
        }

        // "Save & refresh now": keep the existing behaviour, and refresh the status line.
        findViewById<Button>(R.id.btn_refresh).setOnClickListener {
            saveAll(bar, tsBar)
            status.text = "Refreshing..."
            Thread {
                val ok = WidgetData.refresh(this)
                WidgetData.updateAllWidgets(this)
                try {
                    ReminderScheduler.reschedule(this)   // TASK 3: new data -> new alarms
                } catch (e: Exception) {
                }
                val n = WidgetData.todayTaskCount(this)
                runOnUiThread {
                    status.text = WidgetData.statusLine(this)
                    Toast.makeText(
                        this,
                        if (ok) "Data refreshed - today's tasks found: $n" else "Could not reach server",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }.start()
        }

        // Separate, clearly-labelled Refresh control: fetch -> cache -> redraw ALL widgets.
        findViewById<Button>(R.id.btn_refresh_only).setOnClickListener {
            saveAll(bar, tsBar)
            status.text = "Refreshing..."
            Thread {
                val ok = WidgetData.refresh(this)        // fetch -> cache
                WidgetData.updateAllWidgets(this)         // redraw every widget
                try {
                    ReminderScheduler.reschedule(this)   // TASK 3: new data -> new alarms
                } catch (e: Exception) {
                }
                val n = WidgetData.todayTaskCount(this)
                runOnUiThread {
                    status.text = WidgetData.statusLine(this)
                    Toast.makeText(
                        this,
                        if (ok) "Refreshed - today's tasks found: $n" else "Could not reach server",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }.start()
        }

        // Repair / self-heal: fixes the common broken states in one tap.
        findViewById<Button>(R.id.btn_repair).setOnClickListener { repair() }

        buildWidgetButtons()
        buildAlarmSection()
    }

    // ------------------------------------------------------- ClassMate alarms
    //
    // TASK 3, inside the app: the honest alarm status plus one button for each
    // of the three things only the user can allow. Android does not let an app
    // grant these for itself, so each button opens the exact settings screen and
    // the guide below spells out the menu path for a Vivo / Android 15 phone.

    private fun buildAlarmSection() {
        try {
            findViewById<Button>(R.id.btn_alarm_notif).setOnClickListener {
                try {
                    AlarmGuidance.requestNotifications(this)
                } catch (e: Exception) {
                }
                try {
                    AlarmGuidance.openNotificationSettings(this)
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }
        try {
            findViewById<Button>(R.id.btn_alarm_exact).setOnClickListener {
                try {
                    AlarmGuidance.openExactAlarmSettings(this)
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }
        try {
            findViewById<Button>(R.id.btn_alarm_battery).setOnClickListener {
                try {
                    AlarmGuidance.openBatterySettings(this)
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }
        try {
            findViewById<Button>(R.id.btn_alarm_test).setOnClickListener {
                try {
                    AlarmNotifier.ensureChannel(this)
                    val ok = ReminderScheduler.testAlarm(this)
                    Toast.makeText(
                        this,
                        if (ok) getString(R.string.toast_test_alarm_set)
                        else getString(R.string.toast_test_alarm_failed),
                        Toast.LENGTH_LONG
                    ).show()
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }
        try {
            findViewById<Button>(R.id.btn_alarm_refresh).setOnClickListener {
                try {
                    // re-read the reminders and re-schedule every native alarm
                    Thread {
                        try {
                            ReminderScheduler.reschedule(applicationContext)
                        } catch (e: Exception) {
                        }
                        runOnUiThread {
                            try {
                                updateAlarmStatus()
                                Toast.makeText(
                                    this,
                                    getString(R.string.toast_alarm_status_updated),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } catch (e: Exception) {
                            }
                        }
                    }.start()
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }
        updateAlarmStatus()
    }

    /** Shows whether each of the three permissions is done, plus the alarm count. */
    private fun updateAlarmStatus() {
        try {
            val v = findViewById<TextView>(R.id.lbl_alarm_status)
            v.text = AlarmGuidance.statusSummary(this)
        } catch (e: Exception) {
        }
    }

    /** Saves the automatic URL/key plus the opacity, text size & bullet size slider values. */
    private fun saveAll(bar: SeekBar, tsBar: SeekBar) {
        try {
            WidgetData.save(this, getString(R.string.launch_url), WidgetData.syncKey(this))
            WidgetData.saveOpacity(this, bar.progress + 30)
            WidgetData.saveTextScale(this, tsBar.progress + 60)
            val bSizeBar = findViewById<SeekBar?>(R.id.in_bulletsize)
            if (bSizeBar != null) {
                WidgetData.saveBulletSize(this, bSizeBar.progress + 60)
            }
        } catch (e: Exception) {
        }
    }

    /** Shows the read-only URL and sync key (or a clear "sign in once" message). */
    private fun refreshReadOnlyValues() {
        try {
            urlValue.text = WidgetData.baseUrl(this)
        } catch (e: Exception) {
            urlValue.text = ""
        }
        try {
            val key = WidgetData.syncKey(this)
            keyValue.text = if (key.isBlank()) getString(R.string.sync_key_missing) else key
        } catch (e: Exception) {
            keyValue.text = getString(R.string.sync_key_missing)
        }
    }

    /** One card per widget: Add to home screen + Per-Widget Text Size (− / Auto / +). */
    private fun buildWidgetButtons() {
        val container = findViewById<LinearLayout>(R.id.widget_list)
        container.removeAllViews()
        for (entry in widgets) {
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(0, dp(8), 0, dp(8))

            // Top row: Widget name + Add button
            val rowTop = LinearLayout(this)
            rowTop.orientation = LinearLayout.HORIZONTAL
            rowTop.gravity = Gravity.CENTER_VERTICAL

            val name = TextView(this)
            name.text = getString(entry.labelRes)
            name.textSize = 15f
            name.setTypeface(null, android.graphics.Typeface.BOLD)
            name.layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            rowTop.addView(name)

            val add = Button(this)
            add.text = getString(R.string.btn_add_widget)
            add.setOnClickListener { pinWidget(entry.provider) }
            rowTop.addView(add)
            box.addView(rowTop)

            // Bottom row: Per-widget text size stepper (− / Auto or % / +)
            val rowSize = LinearLayout(this)
            rowSize.orientation = LinearLayout.HORIZONTAL
            rowSize.gravity = Gravity.CENTER_VERTICAL
            rowSize.setPadding(0, dp(2), 0, 0)

            val sizeLabel = TextView(this)
            sizeLabel.text = "Text size:"
            sizeLabel.textSize = 12f
            sizeLabel.layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            rowSize.addView(sizeLabel)

            val badge = Button(this)
            fun refreshBadge() {
                val ov = WidgetData.widgetTextScaleOverride(this, entry.kind)
                badge.text = if (ov == 0) "Auto (${WidgetData.textScale(this)}%)" else "${ov}%"
            }
            refreshBadge()

            val btnMinus = Button(this)
            btnMinus.text = "−"
            btnMinus.minWidth = dp(44)
            btnMinus.minimumWidth = dp(44)
            btnMinus.setOnClickListener {
                val cur = WidgetData.textScale(this, entry.kind)
                val next = (cur - 10).coerceIn(60, 180)
                WidgetData.saveWidgetTextScaleOverride(this, entry.kind, next)
                refreshBadge()
                WidgetData.updateAllWidgets(this)
            }

            badge.setOnClickListener {
                WidgetData.saveWidgetTextScaleOverride(this, entry.kind, 0)
                refreshBadge()
                WidgetData.updateAllWidgets(this)
                Toast.makeText(this, "${getString(entry.labelRes)}: using global text size", Toast.LENGTH_SHORT).show()
            }

            val btnPlus = Button(this)
            btnPlus.text = "+"
            btnPlus.minWidth = dp(44)
            btnPlus.minimumWidth = dp(44)
            btnPlus.setOnClickListener {
                val cur = WidgetData.textScale(this, entry.kind)
                val next = (cur + 10).coerceIn(60, 180)
                WidgetData.saveWidgetTextScaleOverride(this, entry.kind, next)
                refreshBadge()
                WidgetData.updateAllWidgets(this)
            }

            rowSize.addView(btnMinus)
            rowSize.addView(badge)
            rowSize.addView(btnPlus)
            box.addView(rowSize)

            // Per-widget Bullet Shape & Bullet Size controls for ALL 6 list widgets
            if (entry.kind in setOf("day", "exam", "recruit", "other", "today", "todaytask")) {
                val rowBullet = LinearLayout(this)
                rowBullet.orientation = LinearLayout.HORIZONTAL
                rowBullet.gravity = Gravity.CENTER_VERTICAL
                rowBullet.setPadding(0, dp(2), 0, 0)

                val bLabel = TextView(this)
                bLabel.text = "Bullet:"
                bLabel.textSize = 12f
                bLabel.layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
                rowBullet.addView(bLabel)

                fun shapeIcon(s: String): String = when (s) {
                    "square" -> "■ Square"
                    "diamond" -> "◆ Diamond"
                    "arrow" -> "▸ Arrow"
                    else -> "● Circle"
                }
                val btnShape = Button(this)
                fun refreshShapeBtn() {
                    val ov = WidgetData.widgetBulletStyleOverride(this, entry.kind)
                    btnShape.text = if (ov.isEmpty()) "Auto (${shapeIcon(WidgetData.bulletStyle(this))})" else shapeIcon(ov)
                }
                refreshShapeBtn()
                btnShape.textSize = 11f
                btnShape.setOnClickListener {
                    val order = listOf("", "circle", "square", "diamond", "arrow")
                    val cur = WidgetData.widgetBulletStyleOverride(this, entry.kind)
                    val next = order[(order.indexOf(cur) + 1) % order.size]
                    WidgetData.saveWidgetBulletStyleOverride(this, entry.kind, next)
                    refreshShapeBtn()
                    WidgetData.updateAllWidgets(this)
                }

                val bSizeBadge = Button(this)
                fun refreshBSizeBadge() {
                    val ov = WidgetData.widgetBulletSizeOverride(this, entry.kind)
                    bSizeBadge.text = if (ov == 0) "Auto (${WidgetData.bulletSize(this)}%)" else "${ov}%"
                }
                refreshBSizeBadge()
                bSizeBadge.textSize = 11f

                val btnBMinus = Button(this)
                btnBMinus.text = "−"
                btnBMinus.minWidth = dp(40)
                btnBMinus.minimumWidth = dp(40)
                btnBMinus.setOnClickListener {
                    val cur = WidgetData.bulletSize(this, entry.kind)
                    WidgetData.saveWidgetBulletSizeOverride(this, entry.kind, (cur - 15).coerceIn(60, 180))
                    refreshBSizeBadge()
                    WidgetData.updateAllWidgets(this)
                }

                bSizeBadge.setOnClickListener {
                    WidgetData.saveWidgetBulletSizeOverride(this, entry.kind, 0)
                    refreshBSizeBadge()
                    WidgetData.updateAllWidgets(this)
                    Toast.makeText(this, "${getString(entry.labelRes)}: using global bullet size", Toast.LENGTH_SHORT).show()
                }

                val btnBPlus = Button(this)
                btnBPlus.text = "+"
                btnBPlus.minWidth = dp(40)
                btnBPlus.minimumWidth = dp(40)
                btnBPlus.setOnClickListener {
                    val cur = WidgetData.bulletSize(this, entry.kind)
                    WidgetData.saveWidgetBulletSizeOverride(this, entry.kind, (cur + 15).coerceIn(60, 180))
                    refreshBSizeBadge()
                    WidgetData.updateAllWidgets(this)
                }

                rowBullet.addView(btnShape)
                rowBullet.addView(btnBMinus)
                rowBullet.addView(bSizeBadge)
                rowBullet.addView(btnBPlus)
                box.addView(rowBullet)
            }

            container.addView(box)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /**
     * Asks the system to place this widget on the home screen. Falls back to a
     * clear instruction when the launcher does not support pinning.
     */
    private fun pinWidget(provider: Class<*>) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = AppWidgetManager.getInstance(this)
                if (mgr != null && mgr.isRequestPinAppWidgetSupported) {
                    val cn = ComponentName(this, provider)
                    if (mgr.requestPinAppWidget(cn, null, null)) return
                }
            }
        } catch (e: Exception) {
        }
        Toast.makeText(this, getString(R.string.pin_unsupported), Toast.LENGTH_LONG).show()
    }

    // ------------------------------------------------------------ repair / self-heal

    private var repairWeb: WebView? = null
    private var repairing = false

    /**
     * Repair / self-heal. One tap fixes the common broken states, without the user
     * needing to understand anything:
     *   1. clears any bad cached data (and a stuck "refreshing" flag);
     *   2. redraws every widget immediately;
     *   3. re-reads the sync key from the app page (a tiny hidden WebView loads the
     *      same page and reads the key from its storage, exactly like the app does);
     *   4. re-fetches the data from the server and redraws again.
     * Every step is wrapped in try/catch, so nothing here can crash the app.
     */
    private fun repair() {
        if (repairing) return
        repairing = true
        try { status.text = getString(R.string.repair_running) } catch (e: Exception) {}

        // 1. clear bad cached data (the saved URL and sync key are kept)
        try { WidgetData.clearCache(this) } catch (e: Exception) {}
        // 2. redraw every widget with what we have
        try { WidgetData.updateAllWidgets(this) } catch (e: Exception) {}

        // 3. re-read the sync key from the app page
        val wv = try { buildKeyReader() } catch (e: Exception) { null }
        if (wv == null) {
            finishRepair()
        } else {
            // let the page hand us the key, then finish either way
            ui.postDelayed({ finishRepair() }, 9000)
        }
    }

    /** A tiny (1x1) hidden WebView that reads the sync key from the app page. */
    private fun buildKeyReader(): WebView {
        val wv = WebView(this)
        repairWeb = wv
        try {
            wv.settings.javaScriptEnabled = true
            wv.settings.domStorageEnabled = true
            wv.addJavascriptInterface(object {
                @JavascriptInterface
                fun setKey(key: String?) {
                    try {
                        val k = key?.trim().orEmpty()
                        if (k.isEmpty()) return
                        WidgetData.saveSyncKey(this@SettingsActivity, k)
                    } catch (e: Exception) {
                    }
                }
            }, "AndroidSync")
            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    try { view?.evaluateJavascript(KEY_READER_JS, null) } catch (e: Exception) {}
                    ui.postDelayed({
                        try { view?.evaluateJavascript(KEY_READER_JS, null) } catch (e: Exception) {}
                    }, 2500)
                }
            }
        } catch (e: Exception) {
        }
        // attach it (1x1) so it actually loads, without disturbing the layout
        try {
            val content = findViewById<ViewGroup>(android.R.id.content)
            content?.addView(wv, ViewGroup.LayoutParams(dp(1), dp(1)))
        } catch (e: Exception) {
        }
        try {
            wv.loadUrl(WidgetData.baseUrl(this).ifBlank { getString(R.string.launch_url) })
        } catch (e: Exception) {
        }
        return wv
    }

    /** Ends the repair: tear down the reader, re-fetch, redraw, report. */
    private fun finishRepair() {
        try { repairWeb?.stopLoading() } catch (e: Exception) {}
        try { repairWeb?.destroy() } catch (e: Exception) {}
        repairWeb = null
        Thread {
            try {
                WidgetData.refresh(this)              // repopulate the cache
                WidgetData.updateAllWidgets(this)
            } catch (e: Exception) {
            }
            // TASK 3: fresh reminder data means fresh native alarms
            try {
                ReminderScheduler.reschedule(this)
            } catch (e: Exception) {
            }
            runOnUiThread {
                try {
                    refreshReadOnlyValues()
                    status.text = WidgetData.statusLine(this)
                    val msg = if (WidgetData.syncKey(this).isBlank())
                        getString(R.string.repair_no_key) else getString(R.string.repair_done)
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                }
                repairing = false
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        // keep the read-only values and the "Last sync: ..." line current
        try {
            refreshReadOnlyValues()
            status.text = WidgetData.statusLine(this)
        } catch (e: Exception) {
        }
        // the user may just have changed one of the three Android settings
        updateAlarmStatus()
        // TASK 3: re-schedule the native alarms whenever this screen is opened
        try {
            Thread {
                try {
                    ReminderScheduler.reschedule(applicationContext)
                } catch (e: Exception) {
                }
                runOnUiThread {
                    try {
                        updateAlarmStatus()
                    } catch (e: Exception) {
                    }
                }
            }.start()
        } catch (e: Exception) {
        }
        keyPollTries = 0
        ui.removeCallbacks(keyPoll)
        ui.postDelayed(keyPoll, 1500)
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacks(keyPoll)
    }

    companion object {
        /**
         * Reads the user's sync id from the page's own web storage and hands it to
         * Android. Scans localStorage and sessionStorage (by value AND by key name),
         * the same rule WebAppActivity uses, so the exact storage-key name does not
         * matter.
         */
        private val KEY_READER_JS = """
        (function(){
          try {
            function emit(k){ if (window.AndroidSync && k) { try { window.AndroidSync.setKey(String(k)); } catch(e){} } }
            function fromStore(store){
              try {
                if (!store) return null;
                var n = store.length;
                for (var i = 0; i < n; i++) {
                  var name = store.key(i);
                  var val = '';
                  try { val = store.getItem(name) || ''; } catch(e){ val = ''; }
                  var m = String(val).match(/user_[A-Za-z0-9]+/);
                  if (m) return m[0];
                  var m3 = String(name).match(/user_[A-Za-z0-9]+/);
                  if (m3) return m3[0];
                  if (name && /sync/i.test(name)) {
                    var m2 = String(val).match(/[A-Za-z0-9_]{6,}/);
                    if (m2) return m2[0];
                  }
                }
              } catch(e){}
              return null;
            }
            function scan(){
              var k = null;
              try { k = fromStore(window.localStorage); } catch(e){}
              if (!k) { try { k = fromStore(window.sessionStorage); } catch(e){} }
              if (k) emit(k);
            }
            scan();
          } catch(e){}
        })();
        """.trimIndent()
    }
}
