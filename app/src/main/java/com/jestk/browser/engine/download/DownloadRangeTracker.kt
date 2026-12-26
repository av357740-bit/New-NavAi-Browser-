// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine.download

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Snapshot exposed to the UI so download + video player show exact dual progress. */
data class DownloadPlaybackSnapshot(
    val downloadId: Long,
    val activeFilePath: String,
    val totalBytes: Long,
    val bytesWritten: Long,
    val contiguousFromStart: Long,
    val isComplete: Boolean,
    val isFailed: Boolean,
    val failureReason: String? = null,
    val isPlayableReady: Boolean = false,
    val downloadedRanges: List<LongRange> = emptyList(),
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (bytesWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/** Result returned by [DownloadRangeTracker.awaitBytes] when the player catches up to the writer. */
enum class RangeWaitResult {
    READY,
    COMPLETED_EOF,
    FAILED,
    CLOSED,
    TIMEOUT,
}

/**
 * Thread-safe tracker of exact contiguous byte intervals written to disk during an active download.
 *
 * Powers progressive "Play While Downloading":
 * - Players can start at <= 5% (or >= 2 MB contiguous from byte 0) and keep playing seamlessly to 100%.
 * - When a reader reaches an un-downloaded gap, [awaitBytes] blocks cleanly and wakes up the instant
 *   new bytes land on disk — never terminating prematurely at the initial 5% buffer.
 * - Supports seamless handoff from `<file>.crdownload` to the final completed path at 100%.
 */
object DownloadRangeTracker {

    const val MIN_PLAYABLE_BYTES = 2L * 1024L * 1024L
    const val MIN_PLAYABLE_FRACTION = 0.05f
    private const val SNAPSHOT_EMIT_INTERVAL_MS = 180L

    private class TrackedFile(
        @Volatile var activeFilePath: String,
        @Volatile var totalBytes: Long,
    ) {
        val lock = Object()
        val ranges = ArrayList<LongRange>()
        @Volatile var bytesWritten: Long = 0L
        @Volatile var isComplete: Boolean = false
        @Volatile var isFailed: Boolean = false
        @Volatile var failureReason: String? = null
        @Volatile var requestedSeekOffset: Long = -1L
        val lastSnapshotMs = AtomicLong(0L)

        fun addRangeLocked(start: Long, endInclusive: Long) {
            if (start < 0L || endInclusive < start) return
            val inserted = start..endInclusive
            var mergeStart = inserted.first
            var mergeEnd = inserted.last
            var insertIdx = 0
            val it = ranges.iterator()
            var removedAny = false
            val toKeep = ArrayList<LongRange>(ranges.size + 1)
            while (it.hasNext()) {
                val cur = it.next()
                if (cur.last + 1L < mergeStart) {
                    toKeep.add(cur)
                    insertIdx++
                } else if (cur.first > mergeEnd + 1L) {
                    if (!removedAny) {
                        toKeep.add(mergeStart..mergeEnd)
                        removedAny = true
                    }
                    toKeep.add(cur)
                } else {
                    mergeStart = minOf(mergeStart, cur.first)
                    mergeEnd = maxOf(mergeEnd, cur.last)
                }
            }
            if (!removedAny) {
                toKeep.add(insertIdx, mergeStart..mergeEnd)
            }
            ranges.clear()
            ranges.addAll(toKeep)
            bytesWritten = ranges.sumOf { (it.last - it.first + 1L).coerceAtLeast(0L) }
        }

        fun contiguousAvailableFromLocked(offset: Long): Long {
            if (offset < 0L) return 0L
            for (r in ranges) {
                if (offset in r) return (r.last - offset + 1L).coerceAtLeast(0L)
                if (r.first > offset) break
            }
            return 0L
        }

        fun toSnapshot(downloadId: Long): DownloadPlaybackSnapshot {
            val contiguous = contiguousAvailableFromLocked(0L)
            val playable = isComplete || isPlayableThresholdMet(contiguous, totalBytes)
            return DownloadPlaybackSnapshot(
                downloadId = downloadId,
                activeFilePath = activeFilePath,
                totalBytes = totalBytes,
                bytesWritten = bytesWritten,
                contiguousFromStart = contiguous,
                isComplete = isComplete,
                isFailed = isFailed,
                failureReason = failureReason,
                isPlayableReady = playable,
                downloadedRanges = ranges.toList(),
            )
        }
    }

    private val tracked = ConcurrentHashMap<Long, TrackedFile>()
    private val _snapshots = MutableStateFlow<Map<Long, DownloadPlaybackSnapshot>>(emptyMap())
    val snapshots: StateFlow<Map<Long, DownloadPlaybackSnapshot>> = _snapshots.asStateFlow()

    /** True when enough contiguous header bytes exist to start video playback immediately (<= 5% or >= 2 MB). */
    fun isPlayableThresholdMet(contiguousFromStart: Long, totalBytes: Long): Boolean {
        if (contiguousFromStart <= 0L) return false
        if (totalBytes <= 0L) return contiguousFromStart >= MIN_PLAYABLE_BYTES
        val byFraction = (totalBytes * MIN_PLAYABLE_FRACTION).toLong().coerceAtLeast(256L * 1024L)
        val threshold = minOf(MIN_PLAYABLE_BYTES, byFraction)
        return contiguousFromStart >= threshold || contiguousFromStart >= totalBytes
    }

    fun register(downloadId: Long, activeFilePath: String, totalBytes: Long) {
        val entry = TrackedFile(activeFilePath = activeFilePath, totalBytes = totalBytes.coerceAtLeast(0L))
        tracked[downloadId] = entry
        emitSnapshot(downloadId, entry, force = true)
    }

    internal fun seedFromMeta(downloadId: Long, partFilePath: String, meta: SegmentedDownloadMeta) {
        val entry = tracked.computeIfAbsent(downloadId) { TrackedFile(partFilePath, meta.totalBytes) }
        synchronized(entry.lock) {
            entry.activeFilePath = partFilePath
            entry.totalBytes = meta.totalBytes
            entry.ranges.clear()
            for (seg in meta.segments) {
                if (seg.downloaded > 0L) {
                    val end = (seg.start + seg.downloaded - 1L).coerceAtMost(seg.end)
                    entry.addRangeLocked(seg.start, end)
                }
            }
            entry.lock.notifyAll()
        }
        emitSnapshot(downloadId, entry, force = true)
    }

    fun markWritten(downloadId: Long, startOffset: Long, length: Long) {
        if (length <= 0L) return
        val entry = tracked[downloadId] ?: return
        val endInclusive = startOffset + length - 1L
        synchronized(entry.lock) {
            entry.addRangeLocked(startOffset, endInclusive)
            if (entry.totalBytes > 0L && entry.totalBytes < endInclusive + 1L) {
                entry.totalBytes = endInclusive + 1L
            }
            entry.lock.notifyAll()
        }
        emitSnapshot(downloadId, entry, force = false)
    }

    fun markCompleted(downloadId: Long, finalFilePath: String, finalSize: Long) {
        val entry = tracked.computeIfAbsent(downloadId) { TrackedFile(finalFilePath, finalSize) }
        synchronized(entry.lock) {
            entry.activeFilePath = finalFilePath
            entry.totalBytes = maxOf(finalSize, entry.bytesWritten)
            if (entry.totalBytes > 0L) {
                entry.ranges.clear()
                entry.ranges.add(0L..(entry.totalBytes - 1L))
                entry.bytesWritten = entry.totalBytes
            }
            entry.isComplete = true
            entry.isFailed = false
            entry.lock.notifyAll()
        }
        emitSnapshot(downloadId, entry, force = true)
    }

    fun markFailed(downloadId: Long, reason: String?) {
        val entry = tracked[downloadId] ?: return
        synchronized(entry.lock) {
            entry.isFailed = true
            entry.failureReason = reason
            entry.lock.notifyAll()
        }
        emitSnapshot(downloadId, entry, force = true)
    }

    fun unregister(downloadId: Long) {
        val entry = tracked.remove(downloadId)
        if (entry != null) {
            synchronized(entry.lock) {
                entry.isFailed = true
                entry.failureReason = "removed"
                entry.lock.notifyAll()
            }
        }
        _snapshots.update { it - downloadId }
    }

    fun updateSeekHint(downloadId: Long, offset: Long) {
        tracked[downloadId]?.requestedSeekOffset = offset
    }

    fun activeFilePath(downloadId: Long): String? = tracked[downloadId]?.activeFilePath

    fun totalBytes(downloadId: Long): Long = tracked[downloadId]?.totalBytes ?: -1L

    fun snapshotFor(downloadId: Long): DownloadPlaybackSnapshot? {
        val entry = tracked[downloadId] ?: return null
        return synchronized(entry.lock) { entry.toSnapshot(downloadId) }
    }

    fun contiguousAvailableFrom(downloadId: Long, offset: Long): Long {
        val entry = tracked[downloadId] ?: return 0L
        return synchronized(entry.lock) { entry.contiguousAvailableFromLocked(offset) }
    }

    fun isComplete(downloadId: Long): Boolean = tracked[downloadId]?.isComplete == true

    /**
     * Blocks until at least [minBytes] are contiguously available at [offset], the download finishes,
     * fails, is cancelled via [isClosed], or [timeoutMs] expires.
     */
    fun awaitBytes(
        downloadId: Long,
        offset: Long,
        minBytes: Long = 1L,
        timeoutMs: Long = 15_000L,
        isClosed: () -> Boolean = { false },
    ): RangeWaitResult {
        val entry = tracked[downloadId] ?: return RangeWaitResult.FAILED
        val deadline = System.currentTimeMillis() + timeoutMs
        synchronized(entry.lock) {
            while (true) {
                if (isClosed()) return RangeWaitResult.CLOSED
                val available = entry.contiguousAvailableFromLocked(offset)
                if (available >= minBytes) return RangeWaitResult.READY
                if (entry.isComplete) {
                    return if (entry.totalBytes in 1..offset) RangeWaitResult.COMPLETED_EOF
                    else if (available > 0L) RangeWaitResult.READY
                    else RangeWaitResult.COMPLETED_EOF
                }
                if (entry.isFailed) return RangeWaitResult.FAILED
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) return RangeWaitResult.TIMEOUT
                try {
                    entry.lock.wait(minOf(remaining, 250L))
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return RangeWaitResult.CLOSED
                }
            }
        }
    }

    /** Wakes any reader blocked in [awaitBytes] (used when closing a player DataSource). */
    fun wakeReaders(downloadId: Long) {
        val entry = tracked[downloadId] ?: return
        synchronized(entry.lock) { entry.lock.notifyAll() }
    }

    private fun emitSnapshot(downloadId: Long, entry: TrackedFile, force: Boolean) {
        val now = System.currentTimeMillis()
        val prev = entry.lastSnapshotMs.get()
        if (!force && now - prev < SNAPSHOT_EMIT_INTERVAL_MS) return
        if (!force && !entry.lastSnapshotMs.compareAndSet(prev, now)) return
        entry.lastSnapshotMs.set(now)
        val snap = synchronized(entry.lock) { entry.toSnapshot(downloadId) }
        _snapshots.update { it + (downloadId to snap) }
    }

    internal fun resetForTests() {
        tracked.clear()
        _snapshots.value = emptyMap()
    }
}
