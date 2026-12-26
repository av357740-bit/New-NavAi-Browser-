// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Serializable video queue entry passed to the standalone NavAI movie player. */
data class MovieQueueEntry(
    val downloadId: Long,
    val filePath: String,
    val title: String,
    val mimeType: String? = null,
)

/** 6 fullscreen fit / aspect modes (counted as 1 combined feature). */
enum class MovieResizeMode {
    FIT,
    FILL,
    ZOOM,
    STRETCH,
    RATIO_16_9,
    RATIO_4_3;

    fun next(): MovieResizeMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

enum class MovieRepeatMode {
    OFF,
    ONE,
    ALL;

    fun next(): MovieRepeatMode = when (this) {
        OFF -> ONE
        ONE -> ALL
        ALL -> OFF
    }
}

enum class MovieRotationMode {
    AUTO,
    LANDSCAPE,
    PORTRAIT,
    LOCKED,
}

enum class MovieEqPreset {
    NORMAL,
    MOVIE,
    VOICE,
    BASS_BOOST,
    MUSIC,
    FLAT,
}

enum class MovieSleepTimer(val minutes: Int?) {
    OFF(null),
    MIN_15(15),
    MIN_30(30),
    MIN_45(45),
    MIN_60(60),
    END_OF_VIDEO(-1),
}

enum class MovieSheetType {
    NONE,
    SPEED,
    AUDIO_EQ,
    SUBTITLES,
    MORE_TOOLS,
    VIDEO_INFO,
}

enum class MovieGestureHudKind {
    NONE,
    VOLUME,
    BRIGHTNESS,
    SEEK,
    SPEED_HOLD,
    SKIP_BACK,
    SKIP_FORWARD,
    ZOOM,
}

data class MovieGestureHud(
    val kind: MovieGestureHudKind = MovieGestureHudKind.NONE,
    val valueFraction: Float = 0f,
    val label: String = "",
)

data class MovieTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean,
)

data class MovieSubtitleStyle(
    val textSizeSp: Float = 20f,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val backgroundOpacity: Float = 0.45f,
    val bottomPaddingFraction: Float = 0.08f,
)

data class MovieVideoInfo(
    val title: String = "",
    val filePath: String = "",
    val resolution: String = "",
    val videoCodec: String = "",
    val frameRate: String = "",
    val bitrate: String = "",
    val audioSummary: String = "",
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val downloadPercent: Int = 100,
    val isComplete: Boolean = true,
)

data class MoviePlayerUiState(
    val downloadId: Long = -1L,
    val filePath: String = "",
    val title: String = "",
    val mimeType: String? = null,
    val queue: List<MovieQueueEntry> = emptyList(),
    val queueIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val isEnded: Boolean = false,
    val hasError: Boolean = false,
    val errorMessage: String? = null,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val longPressSpeed: Float = 2.0f,
    val isTempSpeedActive: Boolean = false,
    val skipSeconds: Int = 10,
    val resizeMode: MovieResizeMode = MovieResizeMode.FIT,
    val zoomScale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val rotationMode: MovieRotationMode = MovieRotationMode.AUTO,
    val isControlsLocked: Boolean = false,
    val controlsVisible: Boolean = true,
    val isNightFilterEnabled: Boolean = false,
    val isMirrored: Boolean = false,
    val isBackgroundAudioEnabled: Boolean = false,
    val repeatMode: MovieRepeatMode = MovieRepeatMode.OFF,
    val autoPlayNext: Boolean = true,
    val skipSilence: Boolean = false,
    val loopStartMs: Long? = null,
    val loopEndMs: Long? = null,
    val sleepTimer: MovieSleepTimer = MovieSleepTimer.OFF,
    val sleepRemainingSeconds: Int? = null,
    val volumeBoostPercent: Int = 100,
    val bassBoostStrength: Int = 0,
    val eqPreset: MovieEqPreset = MovieEqPreset.NORMAL,
    val isMonoAudio: Boolean = false,
    val audioDelayMs: Int = 0,
    val subtitleDelayMs: Int = 0,
    val subtitlesEnabled: Boolean = true,
    val externalSubtitleUri: String? = null,
    val externalSubtitleName: String? = null,
    val subtitleStyle: MovieSubtitleStyle = MovieSubtitleStyle(),
    val audioTracks: List<MovieTrackOption> = emptyList(),
    val subtitleTracks: List<MovieTrackOption> = emptyList(),
    val downloadTotalBytes: Long = 0L,
    val downloadWrittenBytes: Long = 0L,
    val downloadContiguousBytes: Long = 0L,
    val downloadComplete: Boolean = true,
    val downloadFailed: Boolean = false,
    val downloadRanges: List<LongRange> = emptyList(),
    val activeSheet: MovieSheetType = MovieSheetType.NONE,
    val gestureHud: MovieGestureHud = MovieGestureHud(),
    val videoInfo: MovieVideoInfo = MovieVideoInfo(),
    val systemVolumeFraction: Float = 0.5f,
    val brightnessFraction: Float = 0.6f,
    val isInPipMode: Boolean = false,
) {
    val downloadFraction: Float
        get() = when {
            downloadComplete -> 1f
            downloadTotalBytes > 0L -> (downloadWrittenBytes.toFloat() / downloadTotalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val contiguousFraction: Float
        get() = when {
            downloadComplete -> 1f
            downloadTotalBytes > 0L -> (downloadContiguousBytes.toFloat() / downloadTotalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val canPlayPrevious: Boolean get() = queueIndex > 0
    val canPlayNext: Boolean get() = queueIndex < queue.lastIndex
    val hasAbLoop: Boolean get() = loopStartMs != null && loopEndMs != null && loopEndMs > loopStartMs
}

object MoviePlayerConstants {
    val SPEED_PRESETS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f, 4.0f)
    val LONG_PRESS_SPEEDS = listOf(2.0f, 3.0f)
    val SKIP_SECOND_OPTIONS = listOf(5, 10, 15, 30)
    val SUBTITLE_COLORS = listOf(
        0xFFFFFFFF.toInt(), // White
        0xFFFFEA00.toInt(), // Yellow
        0xFF80DEEA.toInt(), // Cyan
        0xFFA5D6A7.toInt(), // Mint
    )
    const val MIN_ZOOM = 1.0f
    const val MAX_ZOOM = 4.0f
    const val MAX_VOLUME_BOOST_PERCENT = 200
    const val MAX_SUBTITLE_DELAY_MS = 5_000
    const val MAX_AUDIO_DELAY_MS = 1_000
    const val AUTO_RESUME_MIN_MS = 5_000L
    const val AUTO_RESUME_END_FRACTION = 0.98f
}

/** Pure Kotlin formatting and subtitle/loop utilities covered by unit tests. */
object MoviePlayerUtils {

    fun formatTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatSpeed(speed: Float): String {
        val rounded = ((speed * 100f).roundToLong()) / 100f
        return when {
            rounded % 1f == 0f -> String.format(Locale.US, "%.0fx", rounded)
            (rounded * 10f) % 1f == 0f -> String.format(Locale.US, "%.1fx", rounded)
            else -> String.format(Locale.US, "%.2fx", rounded)
        }
    }

    fun formatSignedMs(ms: Int): String = when {
        ms > 0 -> "+${ms}ms"
        else -> "${ms}ms"
    }

    fun formatSignedSeconds(deltaMs: Long): String {
        val sec = deltaMs / 1000L
        return if (sec >= 0L) "+${sec}s" else "${sec}s"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    /** Returns whether [positionMs] crossed the A-B loop end point and should jump back to A. */
    fun shouldWrapAbLoop(positionMs: Long, loopStartMs: Long?, loopEndMs: Long?): Boolean {
        if (loopStartMs == null || loopEndMs == null) return false
        if (loopEndMs <= loopStartMs + 250L) return false
        return positionMs >= loopEndMs
    }

    /** Returns the resume timestamp to save, or null when too close to start or end. */
    fun resumePositionToSave(positionMs: Long, durationMs: Long): Long? {
        if (positionMs < MoviePlayerConstants.AUTO_RESUME_MIN_MS) return null
        if (durationMs > 0L && positionMs.toFloat() / durationMs.toFloat() >= MoviePlayerConstants.AUTO_RESUME_END_FRACTION) {
            return null
        }
        return positionMs
    }

    /** Shifts SRT (`00:00:01,500`) and VTT (`00:00:01.500`) timestamps by [delayMs]. */
    fun shiftSubtitleTimestamps(content: String, delayMs: Int): String {
        if (delayMs == 0) return content
        val regex = Regex("""(\d{2}):(\d{2}):(\d{2})([,.])(\d{3})""")
        return regex.replace(content) { match ->
            val h = match.groupValues[1].toLong()
            val m = match.groupValues[2].toLong()
            val s = match.groupValues[3].toLong()
            val sep = match.groupValues[4]
            val ms = match.groupValues[5].toLong()
            val original = (((h * 60L + m) * 60L) + s) * 1000L + ms
            val shifted = (original + delayMs.toLong()).coerceAtLeast(0L)
            val nh = shifted / 3_600_000L
            val nm = (shifted % 3_600_000L) / 60_000L
            val ns = (shifted % 60_000L) / 1000L
            val nms = shifted % 1000L
            String.format(Locale.US, "%02d:%02d:%02d%s%03d", nh, nm, ns, sep, nms)
        }
    }

    /** Maps a subtitle filename extension to its standard MIME type. */
    fun subtitleMimeTypeForName(name: String): String {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".vtt") -> "text/vtt"
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> "text/x-ssa"
            else -> "application/x-subrip"
        }
    }

    /** Computes aspect-fit dimensions for the 6 resize modes inside a container. */
    fun computeSurfaceSize(
        containerW: Int,
        containerH: Int,
        videoW: Int,
        videoH: Int,
        mode: MovieResizeMode,
    ): Pair<Float, Float> {
        if (containerW <= 0 || containerH <= 0) return 0f to 0f
        val cw = containerW.toFloat()
        val ch = containerH.toFloat()
        if (videoW <= 0 || videoH <= 0 || mode == MovieResizeMode.STRETCH) {
            return cw to ch
        }
        val targetAspect = when (mode) {
            MovieResizeMode.RATIO_16_9 -> 16f / 9f
            MovieResizeMode.RATIO_4_3 -> 4f / 3f
            else -> videoW.toFloat() / videoH.toFloat()
        }
        val containerAspect = cw / ch
        return when (mode) {
            MovieResizeMode.FILL -> {
                if (targetAspect > containerAspect) (ch * targetAspect) to ch
                else cw to (cw / targetAspect)
            }
            MovieResizeMode.ZOOM -> {
                val baseW = if (targetAspect > containerAspect) ch * targetAspect else cw
                val baseH = if (targetAspect > containerAspect) ch else cw / targetAspect
                (baseW * 1.15f) to (baseH * 1.15f)
            }
            else -> {
                if (targetAspect > containerAspect) cw to (cw / targetAspect)
                else (ch * targetAspect) to ch
            }
        }
    }

    /** Safe clamped gain in millibels for Android `LoudnessEnhancer` (100% -> 0 mB, 200% -> +1200 mB). */
    fun volumeBoostMillibels(percent: Int): Int {
        val clamped = percent.coerceIn(100, MoviePlayerConstants.MAX_VOLUME_BOOST_PERCENT)
        return ((clamped - 100) * 12)
    }

    /** Clamps pan offset so zoomed video cannot drift completely off screen. */
    fun clampPan(offset: Float, containerSize: Float, zoom: Float): Float {
        if (zoom <= 1.01f) return 0f
        val maxPan = abs((containerSize * (zoom - 1f)) / 2f)
        return offset.coerceIn(-maxPan, maxPan)
    }
}
