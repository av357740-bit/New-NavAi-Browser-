// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.player

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.util.Locale

/** Helpers for multi-audio tracks, external `.srt/.vtt/.ass` subtitles, delay shifting, and video info. */
@UnstableApi
object MoviePlayerTrackHelper {

    fun extractTracks(tracks: Tracks, trackType: @C.TrackType Int): List<MovieTrackOption> {
        val result = ArrayList<MovieTrackOption>()
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type != trackType) return@forEachIndexed
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val label = buildTrackLabel(format, result.size + 1)
                result.add(
                    MovieTrackOption(
                        groupIndex = groupIdx,
                        trackIndex = i,
                        label = label,
                        language = format.language,
                        isSelected = group.isTrackSelected(i),
                    ),
                )
            }
        }
        return result
    }

    private fun buildTrackLabel(format: Format, fallbackNumber: Int): String {
        val parts = ArrayList<String>()
        format.label?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }?.let { code ->
            val display = runCatching { Locale(code).displayLanguage }.getOrDefault(code)
            if (parts.none { it.contains(display, ignoreCase = true) }) parts.add(display)
        }
        if (format.channelCount > 0) {
            parts.add(if (format.channelCount == 1) "Mono" else if (format.channelCount == 2) "Stereo" else "${format.channelCount}ch")
        }
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else "Track $fallbackNumber"
    }

    fun buildVideoInfo(
        title: String,
        filePath: String,
        tracks: Tracks,
        durationMs: Long,
        downloadWrittenBytes: Long,
        downloadTotalBytes: Long,
        isComplete: Boolean,
    ): MovieVideoInfo {
        var videoFormat: Format? = null
        var audioFormat: Format? = null
        for (group in tracks.groups) {
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val f = group.getTrackFormat(i)
                if (group.type == C.TRACK_TYPE_VIDEO && videoFormat == null) videoFormat = f
                if (group.type == C.TRACK_TYPE_AUDIO && audioFormat == null) audioFormat = f
            }
        }
        val resolution = if (videoFormat != null && videoFormat.width > 0 && videoFormat.height > 0) {
            "${videoFormat.width} × ${videoFormat.height}"
        } else "—"
        val fps = if (videoFormat != null && videoFormat.frameRate > 0f) {
            String.format(Locale.US, "%.2f fps", videoFormat.frameRate)
        } else "—"
        val bitrate = if (videoFormat != null && videoFormat.bitrate > 0) {
            String.format(Locale.US, "%.2f Mbps", videoFormat.bitrate / 1_000_000f)
        } else "—"
        val audioSummary = audioFormat?.let { f ->
            val codec = f.sampleMimeType?.substringAfter('/')?.uppercase(Locale.ROOT) ?: "Audio"
            val ch = when (f.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                in 3..16 -> "${f.channelCount}ch"
                else -> ""
            }
            val khz = if (f.sampleRate > 0) "${f.sampleRate / 1000} kHz" else ""
            listOf(codec, ch, khz).filter { it.isNotBlank() }.joinToString(" • ")
        } ?: "—"
        val diskBytes = runCatching { File(filePath).length() }.getOrDefault(0L)
        val total = maxOf(downloadTotalBytes, diskBytes)
        val pct = if (isComplete || total <= 0L) 100 else ((downloadWrittenBytes * 100L) / total).toInt().coerceIn(0, 100)
        return MovieVideoInfo(
            title = title,
            filePath = filePath,
            resolution = resolution,
            videoCodec = videoFormat?.sampleMimeType?.substringAfter('/')?.uppercase(Locale.ROOT) ?: "—",
            frameRate = fps,
            bitrate = bitrate,
            audioSummary = audioSummary,
            fileSizeBytes = total,
            durationMs = durationMs,
            downloadPercent = pct,
            isComplete = isComplete,
        )
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: "subtitle.srt"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "subtitle.srt"
    }

    /**
     * Copies an external subtitle into app cache (applying [delayMs] timestamp shift when non-zero)
     * and returns a Media3 [MediaItem.SubtitleConfiguration].
     */
    fun buildExternalSubtitleConfig(
        context: Context,
        sourceUri: Uri,
        displayName: String,
        delayMs: Int,
    ): MediaItem.SubtitleConfiguration? {
        return runCatching {
            val mimeStr = MoviePlayerUtils.subtitleMimeTypeForName(displayName)
            val media3Mime = when (mimeStr) {
                "text/vtt" -> MimeTypes.TEXT_VTT
                "text/x-ssa" -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val effectiveUri = if (delayMs == 0) {
                sourceUri
            } else {
                val raw = context.contentResolver.openInputStream(sourceUri)?.bufferedReader()?.use { it.readText() }
                    ?: return null
                val shifted = MoviePlayerUtils.shiftSubtitleTimestamps(raw, delayMs)
                val ext = displayName.substringAfterLast('.', "srt")
                val cacheDir = File(context.cacheDir, "player_subs").apply { mkdirs() }
                val outFile = File(cacheDir, "sub_shifted.$ext")
                outFile.writeText(shifted)
                Uri.fromFile(outFile)
            }
            MediaItem.SubtitleConfiguration.Builder(effectiveUri)
                .setMimeType(media3Mime)
                .setLabel(displayName)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }.getOrNull()
    }
}
