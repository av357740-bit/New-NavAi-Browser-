// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine.download

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Media3 ExoPlayer [DataSource] that reads straight from an actively downloading `.crdownload` file
 * (and seamlessly transitions to the final file at 100% completion).
 *
 * Unlike a standard `file://` reader, it NEVER terminates prematurely at the initial 5% buffer:
 * when playback catches up to the writer, [read] waits cleanly via [DownloadRangeTracker.awaitBytes]
 * until new contiguous bytes land on disk, resuming playback smoothly all the way to 100%.
 */
@UnstableApi
class GrowingDownloadDataSource(
    private val downloadId: Long,
    private val fallbackFilePath: String,
    private val waitTimeoutMs: Long = DEFAULT_WAIT_TIMEOUT_MS,
) : BaseDataSource(/* isNetwork = */ false) {

    private var uri: Uri? = null
    private var currentPath: String? = null
    private var raf: RandomAccessFile? = null
    private var channel: FileChannel? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private val closed = AtomicBoolean(false)

    override fun open(dataSpec: DataSpec): Long {
        closed.set(false)
        transferInitializing(dataSpec)
        uri = dataSpec.uri
        position = dataSpec.position.coerceAtLeast(0L)
        DownloadRangeTracker.updateSeekHint(downloadId, position)

        val resolvedPath = DownloadRangeTracker.activeFilePath(downloadId) ?: fallbackFilePath
        openUnderlyingIfNeeded(resolvedPath)

        val total = DownloadRangeTracker.totalBytes(downloadId).takeIf { it > 0L }
            ?: File(resolvedPath).takeIf { it.exists() }?.length()
            ?: -1L

        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            total > 0L -> (total - position).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        if (closed.get()) return C.RESULT_END_OF_INPUT

        val isTracked = DownloadRangeTracker.snapshotFor(downloadId) != null
        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }

        val availableNow = if (isTracked) {
            var avail = DownloadRangeTracker.contiguousAvailableFrom(downloadId, position)
            if (avail <= 0L) {
                val waitResult = DownloadRangeTracker.awaitBytes(
                    downloadId = downloadId,
                    offset = position,
                    minBytes = 1L,
                    timeoutMs = waitTimeoutMs,
                    isClosed = { closed.get() },
                )
                when (waitResult) {
                    RangeWaitResult.COMPLETED_EOF, RangeWaitResult.CLOSED -> return C.RESULT_END_OF_INPUT
                    RangeWaitResult.FAILED -> throw IOException("Download $downloadId failed while streaming")
                    RangeWaitResult.TIMEOUT -> throw IOException("Timed out waiting for download $downloadId bytes at $position")
                    RangeWaitResult.READY -> avail = DownloadRangeTracker.contiguousAvailableFrom(downloadId, position)
                }
            }
            minOf(toRead.toLong(), avail).toInt()
        } else {
            toRead
        }

        if (availableNow <= 0) return C.RESULT_END_OF_INPUT

        // Seamlessly swap file handle if the download finished and renamed `.crdownload` -> final file.
        val latestPath = DownloadRangeTracker.activeFilePath(downloadId) ?: fallbackFilePath
        openUnderlyingIfNeeded(latestPath)
        val ch = channel ?: throw IOException("File channel unavailable for download $downloadId")

        val byteBuf = ByteBuffer.wrap(buffer, offset, availableNow)
        val read = ch.read(byteBuf, position)
        if (read == -1) {
            // Re-check once after EOF in case rename just swapped the file.
            val swappedPath = DownloadRangeTracker.activeFilePath(downloadId)
            if (swappedPath != null && swappedPath != currentPath) {
                openUnderlyingIfNeeded(swappedPath)
                val retryRead = channel?.read(ByteBuffer.wrap(buffer, offset, availableNow), position) ?: -1
                if (retryRead > 0) {
                    return recordRead(retryRead)
                }
            }
            return C.RESULT_END_OF_INPUT
        }
        return recordRead(read)
    }

    private fun recordRead(read: Int): Int {
        position += read
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining = (bytesRemaining - read).coerceAtLeast(0L)
        }
        bytesTransferred(read)
        return read
    }

    private fun openUnderlyingIfNeeded(path: String) {
        if (currentPath == path && channel?.isOpen == true) return
        val file = File(path)
        if (!file.exists()) {
            val waited = DownloadRangeTracker.awaitBytes(
                downloadId = downloadId,
                offset = position,
                minBytes = 1L,
                timeoutMs = minOf(waitTimeoutMs, 3_000L),
                isClosed = { closed.get() },
            )
            if (waited == RangeWaitResult.CLOSED || !file.exists()) {
                throw IOException("Download file does not exist: $path")
            }
        }
        closeHandlesOnly()
        val opened = RandomAccessFile(file, "r")
        raf = opened
        channel = opened.channel
        currentPath = path
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        val wasOpen = !closed.getAndSet(true)
        DownloadRangeTracker.wakeReaders(downloadId)
        closeHandlesOnly()
        uri = null
        if (wasOpen) {
            transferEnded()
        }
    }

    private fun closeHandlesOnly() {
        runCatching { channel?.close() }
        runCatching { raf?.close() }
        channel = null
        raf = null
        currentPath = null
    }

    class Factory(
        private val downloadId: Long,
        private val fallbackFilePath: String,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = GrowingDownloadDataSource(
            downloadId = downloadId,
            fallbackFilePath = fallbackFilePath,
        )
    }

    companion object {
        const val DEFAULT_WAIT_TIMEOUT_MS = 25_000L
        private const val SCHEME = "navai-dl"

        /** Builds a synthetic Media3 URI identifying an active or completed download stream. */
        fun uriFor(downloadId: Long): Uri = Uri.parse("$SCHEME://download/$downloadId")
    }
}
