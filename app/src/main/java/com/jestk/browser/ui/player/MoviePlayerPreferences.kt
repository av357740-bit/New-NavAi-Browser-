// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.TextureView
import java.io.File
import java.io.FileOutputStream

private const val TAG = "MoviePlayerPrefs"
private const val PREFS_NAME = "navai_movie_player_prefs"

/** Persists movie player preferences and per-video auto-resume positions. */
class MoviePlayerPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var playbackSpeed: Float
        get() = prefs.getFloat("speed", 1.0f).coerceIn(0.25f, 4.0f)
        set(value) = prefs.edit().putFloat("speed", value.coerceIn(0.25f, 4.0f)).apply()

    var longPressSpeed: Float
        get() = prefs.getFloat("long_press_speed", 2.0f).coerceIn(1.5f, 3.0f)
        set(value) = prefs.edit().putFloat("long_press_speed", value.coerceIn(1.5f, 3.0f)).apply()

    var skipSeconds: Int
        get() = prefs.getInt("skip_seconds", 10).takeIf { it in MoviePlayerConstants.SKIP_SECOND_OPTIONS } ?: 10
        set(value) = prefs.edit().putInt("skip_seconds", value).apply()

    var resizeMode: MovieResizeMode
        get() = MovieResizeMode.entries.getOrElse(prefs.getInt("resize_mode", 0)) { MovieResizeMode.FIT }
        set(value) = prefs.edit().putInt("resize_mode", value.ordinal).apply()

    var autoPlayNext: Boolean
        get() = prefs.getBoolean("auto_play_next", true)
        set(value) = prefs.edit().putBoolean("auto_play_next", value).apply()

    var skipSilence: Boolean
        get() = prefs.getBoolean("skip_silence", false)
        set(value) = prefs.edit().putBoolean("skip_silence", value).apply()

    var nightFilter: Boolean
        get() = prefs.getBoolean("night_filter", false)
        set(value) = prefs.edit().putBoolean("night_filter", value).apply()

    var volumeBoostPercent: Int
        get() = prefs.getInt("volume_boost", 100).coerceIn(100, MoviePlayerConstants.MAX_VOLUME_BOOST_PERCENT)
        set(value) = prefs.edit().putInt("volume_boost", value.coerceIn(100, MoviePlayerConstants.MAX_VOLUME_BOOST_PERCENT)).apply()

    var bassBoostStrength: Int
        get() = prefs.getInt("bass_boost", 0).coerceIn(0, 1000)
        set(value) = prefs.edit().putInt("bass_boost", value.coerceIn(0, 1000)).apply()

    var eqPreset: MovieEqPreset
        get() = MovieEqPreset.entries.getOrElse(prefs.getInt("eq_preset", 0)) { MovieEqPreset.NORMAL }
        set(value) = prefs.edit().putInt("eq_preset", value.ordinal).apply()

    var monoAudio: Boolean
        get() = prefs.getBoolean("mono_audio", false)
        set(value) = prefs.edit().putBoolean("mono_audio", value).apply()

    var subtitleStyle: MovieSubtitleStyle
        get() = MovieSubtitleStyle(
            textSizeSp = prefs.getFloat("sub_size", 20f).coerceIn(14f, 32f),
            textColorArgb = prefs.getInt("sub_color", 0xFFFFFFFF.toInt()),
            backgroundOpacity = prefs.getFloat("sub_bg", 0.45f).coerceIn(0f, 0.85f),
            bottomPaddingFraction = prefs.getFloat("sub_pad", 0.08f).coerceIn(0.04f, 0.28f),
        )
        set(value) = prefs.edit()
            .putFloat("sub_size", value.textSizeSp)
            .putInt("sub_color", value.textColorArgb)
            .putFloat("sub_bg", value.backgroundOpacity)
            .putFloat("sub_pad", value.bottomPaddingFraction)
            .apply()

    fun getResumePosition(videoKey: String): Long = prefs.getLong("resume_$videoKey", 0L)

    fun saveResumePosition(videoKey: String, positionMs: Long, durationMs: Long) {
        val toSave = MoviePlayerUtils.resumePositionToSave(positionMs, durationMs)
        val editor = prefs.edit()
        if (toSave == null) editor.remove("resume_$videoKey")
        else editor.putLong("resume_$videoKey", toSave)
        editor.apply()
    }
}

/** Manages real Android AudioFX: LoudnessEnhancer (up to 200% boost), BassBoost & Equalizer. */
class MovieAudioEffectsController {
    private var attachedSessionId: Int = 0
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var bassBoost: BassBoost? = null
    private var equalizer: Equalizer? = null

    fun attach(sessionId: Int) {
        if (sessionId <= 0 || sessionId == attachedSessionId) return
        release()
        attachedSessionId = sessionId
        loudnessEnhancer = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, sessionId) }.getOrNull()
        equalizer = runCatching { Equalizer(0, sessionId) }.getOrNull()
    }

    fun applyVolumeBoost(percent: Int) {
        val gainMb = MoviePlayerUtils.volumeBoostMillibels(percent)
        runCatching {
            loudnessEnhancer?.apply {
                setTargetGain(gainMb)
                enabled = gainMb > 0
            }
        }
    }

    fun applyBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000).toShort()
        runCatching {
            bassBoost?.apply {
                setStrength(clamped)
                enabled = clamped > 0
            }
        }
    }

    fun applyEqPreset(preset: MovieEqPreset) {
        val eq = equalizer ?: return
        runCatching {
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range.getOrElse(0) { (-1500).toShort() }.toInt()
            val maxMb = range.getOrElse(1) { (1500).toShort() }.toInt()
            val gains = when (preset) {
                MovieEqPreset.NORMAL, MovieEqPreset.FLAT -> listOf(0, 0, 0, 0, 0)
                MovieEqPreset.MOVIE -> listOf(450, 200, 0, 250, 400)
                MovieEqPreset.VOICE -> listOf(-250, 150, 500, 400, -100)
                MovieEqPreset.BASS_BOOST -> listOf(800, 500, 0, 100, 200)
                MovieEqPreset.MUSIC -> listOf(350, 150, 0, 250, 500)
            }
            for (b in 0 until bands) {
                val target = gains.getOrElse(b.coerceAtMost(gains.lastIndex)) { 0 }.coerceIn(minMb, maxMb)
                eq.setBandLevel(b.toShort(), target.toShort())
            }
            eq.enabled = preset != MovieEqPreset.NORMAL
        }
    }

    fun release() {
        runCatching { loudnessEnhancer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { equalizer?.release() }
        loudnessEnhancer = null
        bassBoost = null
        equalizer = null
        attachedSessionId = 0
    }
}

/** Captures a real video frame from a TextureView and saves it into Pictures/NavAI Browser. */
object MovieScreenshotHelper {
    fun captureAndSave(context: Context, textureView: TextureView?, title: String): Boolean {
        val bitmap = runCatching { textureView?.bitmap }.getOrNull() ?: return false
        val safeName = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40).ifBlank { "video" }
        val fileName = "NavAI_${safeName}_${System.currentTimeMillis()}.png"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NavAI Browser")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return false
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "NavAI Browser",
                ).apply { mkdirs() }
                FileOutputStream(File(dir, fileName)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Screenshot save failed", e)
            false
        } finally {
            bitmap.recycle()
        }
    }
}
