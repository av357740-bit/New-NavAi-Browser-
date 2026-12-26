// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine.download

import java.io.File

/**
 * Pure planning, validation, and sidecar persistence for adaptive multi-connection HTTP Range
 * downloads. Stores resume offsets in a lightweight `.crdownload.meta` sidecar so
 * `AppDatabase.VERSION` stays completely unchanged.
 */
internal object SegmentedDownloadPolicy {
    const val MIN_PARALLEL_BYTES = 2L * 1024L * 1024L
    const val MIN_SEGMENT_BYTES = 1L * 1024L * 1024L
    const val MEDIUM_FILE_BYTES = 10L * 1024L * 1024L
    const val LARGE_FILE_BYTES = 100L * 1024L * 1024L
    const val MAX_CONNECTIONS_MEDIUM = 8
    const val MAX_CONNECTIONS_LARGE = 16
    const val IO_BUFFER_BYTES = 256 * 1024
    const val DELIVER_COPY_BUFFER_BYTES = 256 * 1024
    const val NOTIFICATION_EMIT_INTERVAL_MS = 650L
    const val SEGMENT_MAX_RETRIES = 4
    const val RETRY_BASE_DELAY_MS = 300L
    const val RETRY_MAX_DELAY_MS = 5_000L

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "wmv", "3gp", "ts", "mts", "m2ts",
    )
    private val MP4_LIKE_EXTENSIONS = setOf("mp4", "m4v", "mov", "3gp")

    /** True when the download looks like a playable video file. */
    fun isVideoFile(fileName: String?, mimeType: String?): Boolean {
        val mime = mimeType?.trim()?.lowercase().orEmpty()
        if (mime.startsWith("video/")) return true
        val ext = fileName?.substringAfterLast('.', "")?.trim()?.lowercase().orEmpty()
        return ext in VIDEO_EXTENSIONS
    }

    /** True when a file is MP4-family where the `moov` atom may sit at the tail of the file. */
    fun isMp4Like(fileName: String?, mimeType: String?): Boolean {
        val mime = mimeType?.trim()?.lowercase().orEmpty()
        if (mime == "video/mp4" || mime == "video/quicktime" || mime == "video/x-m4v") return true
        val ext = fileName?.substringAfterLast('.', "")?.trim()?.lowercase().orEmpty()
        return ext in MP4_LIKE_EXTENSIONS
    }

    /**
     * Orders segment indices so video playback starts at <= 5%:
     * - Segment 0 (file header) is ALWAYS first.
     * - For MP4/MOV/M4V files with >= 3 segments, the final segment (`moov` atom tail) is second.
     * - Remaining segments run sequentially in parallel.
     */
    fun prioritizeSegmentIndices(segmentCount: Int, prioritizeTailForMoov: Boolean): List<Int> {
        if (segmentCount <= 0) return emptyList()
        if (!prioritizeTailForMoov || segmentCount < 3) return (0 until segmentCount).toList()
        return buildList(segmentCount) {
            add(0)
            add(segmentCount - 1)
            for (i in 1 until segmentCount - 1) add(i)
        }
    }

    private val CONTENT_RANGE_REGEX = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""", RegexOption.IGNORE_CASE)

    /** True when the server explicitly advertises byte-range support via `Accept-Ranges: bytes`. */
    fun serverSupportsByteRanges(acceptRangesHeader: String?): Boolean =
        acceptRangesHeader?.split(',')?.any { it.trim().equals("bytes", ignoreCase = true) } == true

    /** True when the response payload is compressed/encoded (unsafe for raw byte-range slicing). */
    fun isContentEncoded(contentEncodingHeader: String?): Boolean {
        val raw = contentEncodingHeader?.trim().orEmpty()
        return raw.isNotEmpty() && !raw.equals("identity", ignoreCase = true)
    }

    /** True when [etag] is a strong validator safe for HTTP `If-Range` checks (RFC 9110 §13.1.5). */
    fun isStrongEtag(etag: String?): Boolean {
        val trimmed = etag?.trim().orEmpty()
        return trimmed.isNotEmpty() && !trimmed.startsWith("W/", ignoreCase = true)
    }

    /** Picks the safest strong validator (`ETag`, else `Last-Modified`) for `If-Range`, or null. */
    fun pickIfRangeValidator(etag: String?, lastModified: String?): String? =
        when {
            isStrongEtag(etag) -> etag!!.trim()
            !lastModified.isNullOrBlank() -> lastModified.trim()
            else -> null
        }

    /**
     * Picks the parallel connection count for a download.
     * - Returns `1` when ranges are unsupported, response is encoded, or file `< 2 MB`.
     * - Scales smoothly: `2–10 MB -> up to 4`, `10–100 MB -> up to 8`, `100 MB+ -> up to 16`.
     */
    fun chooseSegmentCount(
        totalBytes: Long,
        supportsRange: Boolean,
        isEncoded: Boolean = false,
    ): Int {
        if (!supportsRange || isEncoded || totalBytes < MIN_PARALLEL_BYTES) return 1
        val cap = when {
            totalBytes >= LARGE_FILE_BYTES -> MAX_CONNECTIONS_LARGE
            totalBytes >= MEDIUM_FILE_BYTES -> MAX_CONNECTIONS_MEDIUM
            else -> 4
        }
        val byMinChunk = (totalBytes / MIN_SEGMENT_BYTES).toInt().coerceAtLeast(1)
        return minOf(cap, byMinChunk).coerceIn(1, MAX_CONNECTIONS_LARGE)
    }

    /** Splits `[0, totalBytes - 1]` into [segmentCount] contiguous, non-overlapping byte ranges. */
    fun planSegments(totalBytes: Long, segmentCount: Int): List<DownloadSegmentState> {
        if (totalBytes <= 0L || segmentCount <= 0) return emptyList()
        val count = segmentCount.coerceIn(1, MAX_CONNECTIONS_LARGE)
        val base = totalBytes / count
        val remainder = totalBytes % count
        val result = ArrayList<DownloadSegmentState>(count)
        var cursor = 0L
        for (i in 0 until count) {
            val size = base + if (i < remainder) 1L else 0L
            if (size <= 0L) continue
            val end = cursor + size - 1L
            result += DownloadSegmentState(index = i, start = cursor, end = end, downloaded = 0L)
            cursor = end + 1L
        }
        return result
    }

    /**
     * Strictly validates an HTTP `206 Partial Content` response before writing any bytes to disk.
     * Prevents silent `200 OK` full-body overwrites and mismatched-offset corruption.
     */
    fun isValidPartialResponse(
        responseCode: Int,
        contentRangeHeader: String?,
        expectedStart: Long,
        expectedEnd: Long,
        expectedTotalBytes: Long,
    ): Boolean {
        if (responseCode != 206) return false
        val match = CONTENT_RANGE_REGEX.matchEntire(contentRangeHeader?.trim().orEmpty()) ?: return false
        val start = match.groupValues[1].toLongOrNull() ?: return false
        val end = match.groupValues[2].toLongOrNull() ?: return false
        val totalToken = match.groupValues[3]
        if (start != expectedStart || end < start || end > expectedEnd) return false
        if (totalToken != "*") {
            val total = totalToken.toLongOrNull() ?: return false
            if (expectedTotalBytes > 0L && total != expectedTotalBytes) return false
        }
        return true
    }

    /** Parses a numeric `Retry-After` header in seconds, clamped to [RETRY_MAX_DELAY_MS]. */
    fun parseRetryAfterMs(headerValue: String?): Long? {
        val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
        if (seconds <= 0L) return null
        return (seconds * 1000L).coerceAtMost(RETRY_MAX_DELAY_MS)
    }

    /** Exponential backoff with bounded jitter for transient 429/503/network errors. */
    fun retryDelayMs(attempt: Int, retryAfterHeader: String? = null, jitterMs: Long = 0L): Long {
        parseRetryAfterMs(retryAfterHeader)?.let { return it }
        val shift = attempt.coerceIn(0, 6)
        val raw = RETRY_BASE_DELAY_MS shl shift
        return (raw + jitterMs.coerceAtLeast(0L)).coerceAtMost(RETRY_MAX_DELAY_MS)
    }
}

/** Mutable progress of one contiguous byte range inside a segmented download. */
internal data class DownloadSegmentState(
    val index: Int,
    val start: Long,
    val end: Long,
    val downloaded: Long = 0L,
) {
    val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
    val nextOffset: Long get() = start + downloaded
    val isComplete: Boolean get() = downloaded >= length
}

/** Snapshot persisted to `<partFile>.meta` for safe crash/pause resume without changing Room schema. */
internal data class SegmentedDownloadMeta(
    val totalBytes: Long,
    val validator: String?,
    val segments: List<DownloadSegmentState>,
) {
    val totalDownloaded: Long get() = segments.sumOf { it.downloaded.coerceAtMost(it.length) }
    val allComplete: Boolean get() = segments.isNotEmpty() && segments.all { it.isComplete }
}

/** Atomic sidecar store for `<file>.crdownload.meta`. */
internal object SegmentStateStore {
    private const val HEADER_MAGIC = "NAVAI_SEG_V1"

    fun metaFileFor(partFile: File): File = File("${partFile.absolutePath}.meta")

    fun delete(partFile: File) {
        runCatching { metaFileFor(partFile).delete() }
        runCatching { File("${partFile.absolutePath}.meta.tmp").delete() }
    }

    fun rename(oldPart: File, newPart: File) {
        val oldMeta = metaFileFor(oldPart)
        if (oldMeta.exists()) {
            val newMeta = metaFileFor(newPart)
            if (newMeta.exists()) runCatching { newMeta.delete() }
            runCatching { oldMeta.renameTo(newMeta) }
        }
    }

    fun serialize(meta: SegmentedDownloadMeta): String = buildString {
        appendLine(HEADER_MAGIC)
        appendLine(meta.totalBytes)
        appendLine(meta.validator.orEmpty().replace('\n', ' ').replace('\r', ' '))
        for (seg in meta.segments) {
            append(seg.index).append(':')
            append(seg.start).append(':')
            append(seg.end).append(':')
            append(seg.downloaded.coerceIn(0L, seg.length))
            appendLine()
        }
    }

    fun deserialize(raw: String): SegmentedDownloadMeta? {
        val lines = raw.lineSequence().map { it.trimEnd() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 4 || lines[0] != HEADER_MAGIC) return null
        val totalBytes = lines[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
        val validator = lines[2].takeIf { it.isNotBlank() }
        val segments = ArrayList<DownloadSegmentState>(lines.size - 3)
        for (i in 3 until lines.size) {
            val parts = lines[i].split(':')
            if (parts.size != 4) return null
            val idx = parts[0].toIntOrNull() ?: return null
            val start = parts[1].toLongOrNull() ?: return null
            val end = parts[2].toLongOrNull() ?: return null
            val downloaded = parts[3].toLongOrNull() ?: return null
            if (start < 0L || end < start || end >= totalBytes) return null
            val seg = DownloadSegmentState(idx, start, end, downloaded.coerceIn(0L, end - start + 1L))
            segments += seg
        }
        return SegmentedDownloadMeta(totalBytes, validator, segments).takeIf { it.segments.isNotEmpty() }
    }

    fun save(partFile: File, meta: SegmentedDownloadMeta) {
        val target = metaFileFor(partFile)
        val tmp = File("${target.absolutePath}.tmp")
        runCatching {
            tmp.writeText(serialize(meta), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.onFailure {
            runCatching { tmp.delete() }
        }
    }

    fun load(partFile: File): SegmentedDownloadMeta? {
        if (!partFile.exists()) return null
        val target = metaFileFor(partFile)
        if (!target.exists()) return null
        return runCatching { deserialize(target.readText(Charsets.UTF_8)) }
            .getOrNull()
            ?.takeIf { meta -> partFile.length() == meta.totalBytes || partFile.length() >= meta.totalDownloaded }
    }
}
