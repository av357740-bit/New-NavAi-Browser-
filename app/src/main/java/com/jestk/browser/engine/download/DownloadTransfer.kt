package com.jestk.browser.engine.download

import android.media.MediaScannerConnection
import android.util.Log
import com.jestk.browser.R
import com.jestk.browser.domain.model.DownloadItem
import com.jestk.browser.domain.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

private const val TAG = "HoriDownloadManager"
private const val BUFFER_SIZE = SegmentedDownloadPolicy.IO_BUFFER_BYTES
private const val PROGRESS_EMIT_INTERVAL_MS = 200L
private const val DB_UPDATE_INTERVAL_MS = 1000L

/**
 * The body of one download job. HoriDownloadManager.performDownload starts and registers the job.
 * Automatically upgrades eligible Range-capable downloads (`>= 2 MB`) to parallel segmented
 * transfers (`4–12` connections) and transparently resumes or falls back to single-stream I/O.
 */
internal suspend fun HoriDownloadManager.runDownloadTransfer(
    id: Long,
    onProgress: (DownloadProgressInfo) -> Unit,
    onComplete: (DownloadItem) -> Unit,
    onError: (Long, String) -> Unit
) {
    var item = downloadRepository.getDownloadById(id)
    if (item == null) {
        Log.e(TAG, "Download $id has no database record, cannot start")
        onError(id, context.getString(R.string.downloads_failed))
        return
    }

    var targetDestinationFile = File(item.filePath)
    var partFile = File("${item.filePath}.crdownload")
    val savedSegMeta = SegmentStateStore.load(partFile)
    var downloadedBytes = savedSegMeta?.totalDownloaded ?: if (partFile.exists()) partFile.length() else 0L

    downloadRepository.updateStatus(id, DownloadStatus.DOWNLOADING)

    var progressInfo = DownloadProgressInfo(
        id = id,
        fileName = item.fileName,
        filePath = item.filePath,
        mimeType = item.mimeType,
        status = DownloadStatus.DOWNLOADING,
        bytesDownloaded = downloadedBytes,
        totalBytes = savedSegMeta?.totalBytes ?: item.totalBytes
    )
    _activeDownloads.update { it + (id to progressInfo) }
    onProgress(progressInfo)

    val job = currentCoroutineContext().job
    val defaultUserAgent = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
    val effectiveUserAgent = item.userAgent?.takeIf { it.isNotBlank() } ?: defaultUserAgent
    val cookieStore = cookieStoreFor(item.profileName)

    var openResponse: Response? = null
    var restartFromScratch = false
    var newEtag = item.etag
    var finalTotalBytes = savedSegMeta?.totalBytes ?: item.totalBytes
    var completedAlready = false

    try {
        // Fast path: resume an existing multi-segment download directly from its sidecar offsets.
        if (savedSegMeta != null && savedSegMeta.segments.size > 1 && !savedSegMeta.allComplete) {
            try {
                finalTotalBytes = executeSegmentedDownload(
                    SegmentedDownloadRequest(
                        id = id,
                        item = item,
                        effectiveUrl = item.url,
                        userAgent = effectiveUserAgent,
                        cookieStore = cookieStore,
                        partFile = partFile,
                        meta = savedSegMeta,
                        initialResponse = null,
                        progressSeed = progressInfo,
                        onProgress = onProgress,
                    )
                )
                downloadedBytes = finalTotalBytes
                completedAlready = true
            } catch (rc: ResourceChangedException) {
                Log.w(TAG, "Resource changed during segmented resume for download $id; restarting", rc)
                SegmentStateStore.delete(partFile)
                partFile.delete()
                restartFromScratch = true
                return
            } catch (pf: ParallelFallbackException) {
                Log.w(TAG, "Parallel resume refused for download $id; falling back to single-stream", pf)
                SegmentStateStore.delete(partFile)
                partFile.delete()
                downloadedBytes = 0L
            }
        } else if (savedSegMeta != null && savedSegMeta.allComplete) {
            finalTotalBytes = savedSegMeta.totalBytes
            downloadedBytes = finalTotalBytes
            completedAlready = true
        }

        if (!completedAlready) {
            val requestBuilder = Request.Builder().url(item.url)
                .tag(DownloadCookies::class.java, DownloadCookies(cookieStore))
                .header("User-Agent", effectiveUserAgent)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .header("Accept-Language", Locale.getDefault().toLanguageTag().ifEmpty { "en-US,en;q=0.9" })
                .header("Connection", "keep-alive")
            item.referer?.takeIf { it.isNotBlank() }?.let { requestBuilder.header("Referer", it) }

            var isResume = false
            if (downloadedBytes > 0L) {
                requestBuilder.header("Range", "bytes=$downloadedBytes-")
                if (!item.etag.isNullOrBlank()) {
                    requestBuilder.header("If-Range", item.etag)
                }
                isResume = true
            }

            val call = client.newCall(requestBuilder.build())
            activeCalls[job] = call
            // Paused before the call was registered: nothing else would cancel it.
            job.ensureActive()
            val response = call.execute()
            openResponse = response
            val responseCode = response.code

            if (responseCode == 416 && isResume) {
                // Range not satisfiable -> restart from the beginning once this job has ended.
                SegmentStateStore.delete(partFile)
                partFile.delete()
                restartFromScratch = true
                return
            }

            if (!response.isSuccessful && responseCode != 206) {
                throw IOException("HTTP error code: $responseCode")
            }

            val responseBody = response.body ?: throw IOException("Empty response body")
            val responseContentLength = responseBody.contentLength()
            val isPartial = responseCode == 206

            var totalBytes = if (isPartial) {
                downloadedBytes + (if (responseContentLength > 0L) responseContentLength else 0L)
            } else {
                // A full (200) response replaces the part file, so counting restarts at zero.
                downloadedBytes = 0L
                if (responseContentLength > 0L) responseContentLength else item.totalBytes
            }

            newEtag = response.header("ETag") ?: item.etag
            val respDisposition = response.header("Content-Disposition")
            val respMime = response.header("Content-Type")?.substringBefore(';')?.trim()
            val initialResolvedMime = DownloadFileNameResolver.resolveMimeType(item.fileName, respMime ?: item.mimeType)
            if (initialResolvedMime != item.mimeType) {
                item = item.copy(mimeType = initialResolvedMime)
            }

            // If server redirected to a better filename via Content-Disposition, refine filename
            if (!respDisposition.isNullOrBlank()) {
                val serverSuggestedName = DownloadFileNameResolver.resolveFileName(response.request.url.toString(), respDisposition, respMime)
                if (serverSuggestedName.isNotBlank() && serverSuggestedName != item.fileName) {
                    val targetDir = targetDestinationFile.parentFile ?: partFile.parentFile!!
                    val newFinalFile = DownloadFileNameResolver.resolveUniqueFile(targetDir, serverSuggestedName)
                    targetDestinationFile = newFinalFile
                    val renamedPart = File("${newFinalFile.absolutePath}.crdownload")
                    SegmentStateStore.rename(partFile, renamedPart)
                    if (partFile.exists()) partFile.renameTo(renamedPart)
                    partFile = renamedPart
                    val updatedMime = DownloadFileNameResolver.resolveMimeType(newFinalFile.name, respMime ?: item.mimeType)
                    item = item.copy(
                        fileName = newFinalFile.name,
                        filePath = newFinalFile.absolutePath,
                        mimeType = updatedMime
                    )
                    downloadRepository.updateFilePath(id, newFinalFile.name, newFinalFile.absolutePath)
                }
            }

            val supportsRanges = SegmentedDownloadPolicy.serverSupportsByteRanges(response.header("Accept-Ranges"))
            val isEncoded = SegmentedDownloadPolicy.isContentEncoded(response.header("Content-Encoding"))
            val segmentCount = if (!isPartial && responseCode == 200) {
                SegmentedDownloadPolicy.chooseSegmentCount(
                    totalBytes = totalBytes,
                    supportsRange = supportsRanges,
                    isEncoded = isEncoded,
                )
            } else {
                1
            }

            if (segmentCount > 1) {
                val validator = SegmentedDownloadPolicy.pickIfRangeValidator(
                    etag = response.header("ETag"),
                    lastModified = response.header("Last-Modified"),
                )
                val segMeta = SegmentedDownloadMeta(
                    totalBytes = totalBytes,
                    validator = validator,
                    segments = SegmentedDownloadPolicy.planSegments(totalBytes, segmentCount),
                )
                val handedOffResponse = response
                openResponse = null
                try {
                    finalTotalBytes = executeSegmentedDownload(
                        SegmentedDownloadRequest(
                            id = id,
                            item = item,
                            effectiveUrl = response.request.url.toString(),
                            userAgent = effectiveUserAgent,
                            cookieStore = cookieStore,
                            partFile = partFile,
                            meta = segMeta,
                            initialResponse = handedOffResponse,
                            progressSeed = progressInfo,
                            onProgress = onProgress,
                        )
                    )
                    downloadedBytes = finalTotalBytes
                    completedAlready = true
                } catch (rc: ResourceChangedException) {
                    Log.w(TAG, "Server resource changed during parallel start for download $id; falling back to single-stream", rc)
                    SegmentStateStore.delete(partFile)
                    partFile.delete()
                    val (bytes, total) = runSingleStreamTransfer(
                        id = id,
                        item = item,
                        url = response.request.url.toString(),
                        userAgent = effectiveUserAgent,
                        cookieStore = cookieStore,
                        partFile = partFile,
                        initialResponse = null,
                        initialBytes = 0L,
                        knownTotalBytes = totalBytes,
                        progressSeed = progressInfo,
                        onProgress = onProgress,
                    )
                    downloadedBytes = bytes
                    finalTotalBytes = total
                    completedAlready = true
                } catch (pf: ParallelFallbackException) {
                    Log.w(TAG, "Parallel download rejected for download $id; restarting single-stream", pf)
                    SegmentStateStore.delete(partFile)
                    partFile.delete()
                    downloadedBytes = 0L
                    finalTotalBytes = totalBytes
                    runSingleStreamTransfer(
                        id = id,
                        item = item,
                        url = response.request.url.toString(),
                        userAgent = effectiveUserAgent,
                        cookieStore = cookieStore,
                        partFile = partFile,
                        initialResponse = null,
                        initialBytes = 0L,
                        knownTotalBytes = totalBytes,
                        progressSeed = progressInfo,
                        onProgress = onProgress,
                    ).also { (bytes, total) ->
                        downloadedBytes = bytes
                        finalTotalBytes = total
                    }
                    completedAlready = true
                }
            } else {
                SegmentStateStore.delete(partFile)
                val handedOff = response
                openResponse = null
                val (bytes, total) = runSingleStreamTransfer(
                    id = id,
                    item = item,
                    url = response.request.url.toString(),
                    userAgent = effectiveUserAgent,
                    cookieStore = cookieStore,
                    partFile = partFile,
                    initialResponse = handedOff,
                    initialBytes = downloadedBytes,
                    knownTotalBytes = totalBytes,
                    append = isPartial && downloadedBytes > 0L,
                    progressSeed = progressInfo,
                    onProgress = onProgress,
                )
                downloadedBytes = bytes
                finalTotalBytes = total
                completedAlready = true
            }
        }

        // Remove sidecar before finalizing so no stale metadata remains.
        SegmentStateStore.delete(partFile)
        if (targetDestinationFile.exists()) {
            targetDestinationFile.delete()
        }
        val renameSuccess = partFile.renameTo(targetDestinationFile)
        if (!renameSuccess) {
            partFile.copyTo(targetDestinationFile, overwrite = true, bufferSize = SegmentedDownloadPolicy.DELIVER_COPY_BUFFER_BYTES)
            partFile.delete()
        }

        val completedTotal = if (finalTotalBytes > 0L) finalTotalBytes else downloadedBytes
        // A pause or cancel must not stop between moving the file and recording where it went.
        val completedItem = withContext(NonCancellable) {
            if (DownloadLocations.isStaged(context, targetDestinationFile)) {
                val delivered = DownloadLocations.deliver(context, targetDestinationFile, item.mimeType)
                item = item.copy(fileName = delivered.fileName, filePath = delivered.path)
                downloadRepository.updateFilePath(id, delivered.fileName, delivered.path)
            }
            downloadRepository.updateProgress(id, completedTotal, completedTotal, DownloadStatus.COMPLETED)
            item.copy(
                status = DownloadStatus.COMPLETED,
                bytesDownloaded = completedTotal,
                totalBytes = completedTotal,
                etag = newEtag
            )
        }

        _activeDownloads.update { it - id }
        if (SegmentedDownloadPolicy.isVideoFile(completedItem.fileName, completedItem.mimeType)) {
            DownloadRangeTracker.markCompleted(id, completedItem.filePath, completedTotal)
        }
        _completedDownloads.emit(completedItem)
        Log.d(TAG, "Completed download $id ($completedTotal bytes)")

        if (!DownloadLocations.isDocument(completedItem.filePath)) {
            try {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(completedItem.filePath),
                    if (completedItem.mimeType != null) arrayOf(completedItem.mimeType) else null,
                    null
                )
            } catch (t: Throwable) {
                Log.w(TAG, "MediaScanner indexing failed", t)
            }
        }

        onComplete(completedItem)
    } catch (e: CancellationException) {
        Log.d(TAG, "Download $id was cancelled or paused")
    } catch (t: Throwable) {
        if (!job.isActive) return
        Log.e(TAG, "Download $id failed", t)
        val errorMsg = t.message ?: context.getString(R.string.downloads_failed)
        DownloadRangeTracker.markFailed(id, errorMsg)
        downloadRepository.updateStatus(id, DownloadStatus.FAILED, errorMsg)

        _activeDownloads.update { current ->
            val prev = current[id]
            if (prev != null) {
                current + (id to prev.copy(status = DownloadStatus.FAILED, errorMessage = errorMsg))
            } else {
                current
            }
        }
        onError(id, errorMsg)
    } finally {
        openResponse?.let { runCatching { it.close() } }
        activeCalls.remove(job)
        cancelExtraCalls(job)
        if (restartFromScratch && job.isActive) {
            activeJobs.remove(id, job)
            performDownload(id, onProgress, onComplete, onError)
        }
    }
}

private suspend fun HoriDownloadManager.runSingleStreamTransfer(
    id: Long,
    item: DownloadItem,
    url: String,
    userAgent: String,
    cookieStore: DownloadCookieStore?,
    partFile: File,
    initialResponse: Response?,
    initialBytes: Long,
    knownTotalBytes: Long,
    append: Boolean = false,
    progressSeed: DownloadProgressInfo,
    onProgress: (DownloadProgressInfo) -> Unit,
): Pair<Long, Long> {
    val job = currentCoroutineContext().job
    var response = initialResponse
    if (response == null) {
        val rb = Request.Builder().url(url)
            .tag(DownloadCookies::class.java, DownloadCookies(cookieStore))
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .header("Accept-Language", Locale.getDefault().toLanguageTag().ifEmpty { "en-US,en;q=0.9" })
            .header("Connection", "keep-alive")
        item.referer?.takeIf { it.isNotBlank() }?.let { rb.header("Referer", it) }
        val call = client.newCall(rb.build())
        activeCalls[job] = call
        job.ensureActive()
        response = call.execute()
        if (!response.isSuccessful) {
            val code = response.code
            runCatching { response.close() }
            throw IOException("HTTP error code: $code")
        }
    }

    val body = response.body ?: run {
        runCatching { response.close() }
        throw IOException("Empty response body")
    }
    val totalBytes = if (knownTotalBytes > 0L) knownTotalBytes else body.contentLength().coerceAtLeast(0L)
    var downloadedBytes = initialBytes
    var progressInfo = progressSeed.copy(
        fileName = item.fileName,
        filePath = item.filePath,
        mimeType = item.mimeType,
        status = DownloadStatus.DOWNLOADING,
        bytesDownloaded = downloadedBytes,
        totalBytes = totalBytes,
    )

    val inputStream = body.byteStream()
    val outputStream = FileOutputStream(partFile, append)
    val trackVideo = SegmentedDownloadPolicy.isVideoFile(item.fileName, item.mimeType)
    if (trackVideo) {
        DownloadRangeTracker.register(id, partFile.absolutePath, totalBytes)
        if (downloadedBytes > 0L) DownloadRangeTracker.markWritten(id, 0L, downloadedBytes)
    }
    val buffer = ByteArray(BUFFER_SIZE)
    var bytesRead: Int
    var lastProgressEmitTime = System.currentTimeMillis()
    var lastDbUpdateTime = System.currentTimeMillis()
    var speedBytesAccumulator = 0L
    var lastSpeedCalcTime = System.currentTimeMillis()
    var currentSpeed = 0L

    try {
        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
            job.ensureActive()
            val chunkOffset = downloadedBytes
            outputStream.write(buffer, 0, bytesRead)
            if (trackVideo) DownloadRangeTracker.markWritten(id, chunkOffset, bytesRead.toLong())
            downloadedBytes += bytesRead
            speedBytesAccumulator += bytesRead

            val now = System.currentTimeMillis()
            val speedDelta = now - lastSpeedCalcTime
            if (speedDelta >= 500L) {
                val instant = (speedBytesAccumulator * 1000L) / speedDelta
                currentSpeed = if (currentSpeed <= 0L) instant else ((currentSpeed * 3L + instant * 7L) / 10L)
                speedBytesAccumulator = 0L
                lastSpeedCalcTime = now
            }

            if (now - lastProgressEmitTime >= PROGRESS_EMIT_INTERVAL_MS) {
                progressInfo = progressInfo.copy(
                    bytesDownloaded = downloadedBytes,
                    totalBytes = totalBytes,
                    speedBytesPerSec = currentSpeed,
                )
                _activeDownloads.update { it + (id to progressInfo) }
                onProgress(progressInfo)
                lastProgressEmitTime = now
            }

            if (now - lastDbUpdateTime >= DB_UPDATE_INTERVAL_MS) {
                downloadRepository.updateProgress(id, downloadedBytes, totalBytes, DownloadStatus.DOWNLOADING)
                lastDbUpdateTime = now
            }
        }
        outputStream.flush()
    } finally {
        try { outputStream.close() } catch (e: Throwable) {
            Log.d(TAG, "Best-effort close of output stream failed for download $id", e)
        }
        try { inputStream.close() } catch (e: Throwable) {
            Log.d(TAG, "Best-effort close of input stream failed for download $id", e)
        }
        try { response.close() } catch (e: Throwable) {
            Log.d(TAG, "Best-effort close of response failed for download $id", e)
        }
    }
    return downloadedBytes to totalBytes
}
