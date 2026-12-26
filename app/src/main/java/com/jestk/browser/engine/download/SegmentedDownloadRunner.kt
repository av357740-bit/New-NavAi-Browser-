// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine.download

import android.util.Log
import com.jestk.browser.domain.model.DownloadItem
import com.jestk.browser.domain.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.Random
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "HoriDownloadManager"
private const val UI_EMIT_INTERVAL_MS = 200L
private const val DB_EMIT_INTERVAL_MS = 1000L

/** Signals that parallel Range requests were rejected by the server and download should use single-stream. */
internal class ParallelFallbackException(message: String) : IOException(message)

/** Signals that the server resource changed (`200` on `If-Range` / `416`) and download must restart cleanly. */
internal class ResourceChangedException(message: String) : IOException(message)

internal data class SegmentedDownloadRequest(
    val id: Long,
    val item: DownloadItem,
    val effectiveUrl: String,
    val userAgent: String,
    val cookieStore: DownloadCookieStore?,
    val partFile: File,
    val meta: SegmentedDownloadMeta,
    val initialResponse: Response?,
    val progressSeed: DownloadProgressInfo,
    val onProgress: (DownloadProgressInfo) -> Unit,
)

/**
 * Executes an adaptive parallel HTTP Range download using a single pre-allocated
 * [RandomAccessFile] backed by [FileChannel] absolute-position writes (thread-safe, zero seek race).
 *
 * - Reuses [SegmentedDownloadRequest.initialResponse] for segment 0 when starting fresh (zero wasted request).
 * - Checks strict `206` + `Content-Range` on every ranged response and sends `If-Range` when a strong validator exists.
 * - Handles `429`/`503` and transient drops with exponential backoff + jitter and cleanly falls back on Range refusal.
 */
internal suspend fun HoriDownloadManager.executeSegmentedDownload(
    req: SegmentedDownloadRequest,
): Long {
    val job = currentCoroutineContext().job
    val segmentStates = req.meta.segments.toMutableList()
    val segmentProgress = LongArray(segmentStates.size) { segmentStates[it].downloaded }
    val totalDownloaded = AtomicLong(req.meta.totalDownloaded)
    val lastUiEmit = AtomicLong(System.currentTimeMillis())
    val lastDbEmit = AtomicLong(System.currentTimeMillis())
    val lastSpeedTime = AtomicLong(System.currentTimeMillis())
    val lastSpeedBytes = AtomicLong(req.meta.totalDownloaded)
    val currentSpeed = AtomicLong(0L)
    val saveLock = Any()
    val random = Random()
    val firstFailure = AtomicBoolean(false)

    fun snapshotMeta(): SegmentedDownloadMeta = SegmentedDownloadMeta(
        totalBytes = req.meta.totalBytes,
        validator = req.meta.validator,
        segments = segmentStates.mapIndexed { i, seg -> seg.copy(downloaded = segmentProgress[i]) },
    )

    suspend fun emitProgressIfDue(force: Boolean = false) {
        val now = System.currentTimeMillis()
        val done = totalDownloaded.get().coerceIn(0L, req.meta.totalBytes)
        val prevSpeedTime = lastSpeedTime.get()
        val dt = now - prevSpeedTime
        if (dt >= 500L && lastSpeedTime.compareAndSet(prevSpeedTime, now)) {
            val prevBytes = lastSpeedBytes.getAndSet(done)
            val deltaBytes = (done - prevBytes).coerceAtLeast(0L)
            val instant = (deltaBytes * 1000L) / dt
            val prevSpeed = currentSpeed.get()
            val smoothed = if (prevSpeed <= 0L) instant else ((prevSpeed * 3L + instant * 7L) / 10L)
            currentSpeed.set(smoothed)
        }
        val prevUi = lastUiEmit.get()
        if (force || (now - prevUi >= UI_EMIT_INTERVAL_MS && lastUiEmit.compareAndSet(prevUi, now))) {
            val info = req.progressSeed.copy(
                fileName = req.item.fileName,
                filePath = req.item.filePath,
                mimeType = req.item.mimeType,
                status = DownloadStatus.DOWNLOADING,
                bytesDownloaded = done,
                totalBytes = req.meta.totalBytes,
                speedBytesPerSec = currentSpeed.get(),
            )
            _activeDownloads.update { it + (req.id to info) }
            req.onProgress(info)
        }
        val prevDb = lastDbEmit.get()
        if (force || (now - prevDb >= DB_EMIT_INTERVAL_MS && lastDbEmit.compareAndSet(prevDb, now))) {
            synchronized(saveLock) { SegmentStateStore.save(req.partFile, snapshotMeta()) }
            downloadRepository.updateProgress(req.id, done, req.meta.totalBytes, DownloadStatus.DOWNLOADING)
        }
    }

    val raf = RandomAccessFile(req.partFile, "rw")
    if (raf.length() != req.meta.totalBytes) {
        raf.setLength(req.meta.totalBytes)
    }
    val channel: FileChannel = raf.channel
    SegmentStateStore.save(req.partFile, req.meta)
    val trackForPlayback = SegmentedDownloadPolicy.isVideoFile(req.item.fileName, req.item.mimeType)
    if (trackForPlayback) {
        DownloadRangeTracker.seedFromMeta(req.id, req.partFile.absolutePath, req.meta)
    }
    val priorityOrder = SegmentedDownloadPolicy.prioritizeSegmentIndices(
        segmentCount = segmentStates.size,
        prioritizeTailForMoov = SegmentedDownloadPolicy.isMp4Like(req.item.fileName, req.item.mimeType),
    )
    Log.d(TAG, "Starting segmented download ${req.id} with ${segmentStates.size} connections (${req.meta.totalBytes} bytes)")

    var completedCleanly = false
    try {
        coroutineScope {
            val workers = priorityOrder.mapNotNull { idx ->
                val seg = segmentStates[idx]
                if (seg.isComplete) return@mapNotNull null
                async(Dispatchers.IO) {
                    val reuseInitial = idx == 0 && seg.downloaded == 0L && req.initialResponse != null
                    downloadSegment(
                        job = job,
                        req = req,
                        segmentIndex = idx,
                        segment = seg,
                        channel = channel,
                        reuseInitialResponse = if (reuseInitial) req.initialResponse else null,
                        segmentProgress = segmentProgress,
                        totalDownloaded = totalDownloaded,
                        random = random,
                        firstFailure = firstFailure,
                        trackForPlayback = trackForPlayback,
                        onChunkWritten = { emitProgressIfDue(force = false) },
                    )
                }
            }
            workers.awaitAll()
        }
        completedCleanly = true
        emitProgressIfDue(force = true)
        return totalDownloaded.get().coerceAtLeast(req.meta.totalBytes)
    } finally {
        withContext(NonCancellable) {
            if (!completedCleanly && req.partFile.exists()) {
                synchronized(saveLock) { SegmentStateStore.save(req.partFile, snapshotMeta()) }
            }
            runCatching { channel.close() }
            runCatching { raf.close() }
            cancelExtraCalls(job)
        }
    }
}

private suspend fun HoriDownloadManager.downloadSegment(
    job: Job,
    req: SegmentedDownloadRequest,
    segmentIndex: Int,
    segment: DownloadSegmentState,
    channel: FileChannel,
    reuseInitialResponse: Response?,
    segmentProgress: LongArray,
    totalDownloaded: AtomicLong,
    random: Random,
    firstFailure: AtomicBoolean,
    trackForPlayback: Boolean,
    onChunkWritten: suspend () -> Unit,
) {
    var localDone = segmentProgress[segmentIndex]
    val length = segment.length
    val buffer = ByteArray(SegmentedDownloadPolicy.IO_BUFFER_BYTES)
    val byteBuffer = ByteBuffer.wrap(buffer)
    var attempt = 0
    var activeInitial: Response? = reuseInitialResponse

    while (localDone < length) {
        job.ensureActive()
        val rangeStart = segment.start + localDone
        val rangeEnd = segment.end
        var response: Response? = null
        var call: Call? = null
        var usedInitial = false
        try {
            if (activeInitial != null) {
                response = activeInitial
                activeInitial = null
                usedInitial = true
            } else {
                val rb = Request.Builder()
                    .url(req.effectiveUrl)
                    .tag(DownloadCookies::class.java, DownloadCookies(req.cookieStore))
                    .header("User-Agent", req.userAgent)
                    .header("Accept", "*/*")
                    .header("Accept-Encoding", "identity")
                    .header("Accept-Language", Locale.getDefault().toLanguageTag().ifEmpty { "en-US,en;q=0.9" })
                    .header("Connection", "keep-alive")
                    .header("Range", "bytes=$rangeStart-$rangeEnd")
                req.item.referer?.takeIf { it.isNotBlank() }?.let { rb.header("Referer", it) }
                req.meta.validator?.takeIf { it.isNotBlank() }?.let { rb.header("If-Range", it) }
                call = client.newCall(rb.build())
                registerExtraCall(job, call)
                job.ensureActive()
                response = call.execute()
            }

            val code = response.code
            if (!usedInitial) {
                if (code == 429 || code == 503 || code == 502 || code == 504) {
                    val retryAfter = response.header("Retry-After")
                    response.close()
                    if (attempt >= SegmentedDownloadPolicy.SEGMENT_MAX_RETRIES) {
                        throw ParallelFallbackException("Server throttled parallel request ($code)")
                    }
                    val waitMs = SegmentedDownloadPolicy.retryDelayMs(attempt, retryAfter, random.nextInt(250).toLong())
                    attempt++
                    delay(waitMs)
                    continue
                }
                if (code == 416) {
                    throw ResourceChangedException("HTTP 416 on segment $segmentIndex")
                }
                if (code == 200) {
                    // Server ignored Range or validator changed.
                    if (req.meta.totalDownloaded > 0L) {
                        throw ResourceChangedException("Server returned 200 instead of 206 during resume")
                    }
                    throw ParallelFallbackException("Server returned 200 instead of 206 for parallel range")
                }
                if (code == 403 || code == 401 || code == 405 || code == 501) {
                    throw ParallelFallbackException("Parallel range rejected with HTTP $code")
                }
                if (!SegmentedDownloadPolicy.isValidPartialResponse(
                        responseCode = code,
                        contentRangeHeader = response.header("Content-Range"),
                        expectedStart = rangeStart,
                        expectedEnd = rangeEnd,
                        expectedTotalBytes = req.meta.totalBytes,
                    )
                ) {
                    throw ParallelFallbackException("Invalid Content-Range on segment $segmentIndex (code=$code)")
                }
            }

            val body = response.body ?: throw IOException("Empty response body for segment $segmentIndex")
            val stream = body.byteStream()
            while (localDone < length) {
                job.ensureActive()
                val remaining = (length - localDone).coerceAtMost(buffer.size.toLong()).toInt()
                val read = stream.read(buffer, 0, remaining)
                if (read == -1) break
                if (read == 0) continue
                byteBuffer.position(0).limit(read)
                val chunkStart = segment.start + localDone
                var writeOffset = chunkStart
                while (byteBuffer.hasRemaining()) {
                    writeOffset += channel.write(byteBuffer, writeOffset)
                }
                if (trackForPlayback) {
                    DownloadRangeTracker.markWritten(req.id, chunkStart, read.toLong())
                }
                localDone += read
                segmentProgress[segmentIndex] = localDone
                totalDownloaded.addAndGet(read.toLong())
                attempt = 0
                onChunkWritten()
            }
            if (localDone < length) {
                throw IOException("Segment $segmentIndex ended early at $localDone/$length bytes")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (pf: ParallelFallbackException) {
            firstFailure.compareAndSet(false, true)
            throw pf
        } catch (rc: ResourceChangedException) {
            throw rc
        } catch (t: Throwable) {
            if (!job.isActive) throw CancellationException("Cancelled")
            if (attempt >= SegmentedDownloadPolicy.SEGMENT_MAX_RETRIES) {
                throw t
            }
            val waitMs = SegmentedDownloadPolicy.retryDelayMs(attempt, null, random.nextInt(250).toLong())
            attempt++
            delay(waitMs)
        } finally {
            response?.let { runCatching { it.close() } }
            call?.let { unregisterExtraCall(job, it) }
        }
    }
}
