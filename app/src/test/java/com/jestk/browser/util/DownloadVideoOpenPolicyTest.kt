// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.util

import com.jestk.browser.domain.model.DownloadItem
import com.jestk.browser.domain.model.DownloadStatus
import com.jestk.browser.engine.download.DownloadPlaybackSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadVideoOpenPolicyTest {

    @Test
    fun `isVideoDownload identifies video files and ignores non-videos`() {
        assertTrue(DownloadFileOpener.isVideoDownload(DownloadItem(id = 1, fileName = "movie.mp4")))
        assertTrue(DownloadFileOpener.isVideoDownload(DownloadItem(id = 2, fileName = "clip.mkv")))
        assertTrue(DownloadFileOpener.isVideoDownload(DownloadItem(id = 3, fileName = "stream", mimeType = "video/webm")))
        assertFalse(DownloadFileOpener.isVideoDownload(DownloadItem(id = 4, fileName = "report.pdf", mimeType = "application/pdf")))
        assertFalse(DownloadFileOpener.isVideoDownload(DownloadItem(id = 5, fileName = "navai.apk", mimeType = "application/vnd.android.package-archive")))
    }

    @Test
    fun `isPartialVideoPlayable allows completed or at least 5pct or 2MB videos`() {
        val movie = DownloadItem(id = 10, fileName = "big.mp4", status = DownloadStatus.DOWNLOADING)
        val done = movie.copy(status = DownloadStatus.COMPLETED)
        val pdf = DownloadItem(id = 11, fileName = "doc.pdf", status = DownloadStatus.COMPLETED)

        assertTrue(DownloadFileOpener.isPartialVideoPlayable(done, null, 0L, 100_000_000L))
        assertFalse(DownloadFileOpener.isPartialVideoPlayable(pdf, null, 100_000_000L, 100_000_000L))
        assertFalse(DownloadFileOpener.isPartialVideoPlayable(movie, null, 500_000L, 100_000_000L))
        assertTrue(DownloadFileOpener.isPartialVideoPlayable(movie, null, 5_000_000L, 100_000_000L))

        val snapReady = DownloadPlaybackSnapshot(
            downloadId = 10,
            activeFilePath = "/tmp/big.mp4.crdownload",
            totalBytes = 100_000_000L,
            bytesWritten = 6_000_000L,
            contiguousFromStart = 6_000_000L,
            isComplete = false,
            isFailed = false,
            isPlayableReady = true,
        )
        assertTrue(DownloadFileOpener.isPartialVideoPlayable(movie, snapReady, 0L, 100_000_000L))
    }

    @Test
    fun `buildVideoQueue filters non-videos and resolves active path and startIndex`() {
        val v1 = DownloadItem(id = 1, fileName = "a.mp4", filePath = "/dl/a.mp4")
        val doc = DownloadItem(id = 2, fileName = "notes.txt", filePath = "/dl/notes.txt")
        val v2 = DownloadItem(id = 3, fileName = "b.mkv", filePath = "/dl/b.mkv")

        val (queue, startIndex) = DownloadFileOpener.buildVideoQueue(
            target = v2,
            allItems = listOf(v1, doc, v2),
            activePathResolver = { id -> if (id == 3L) "/dl/b.mkv.crdownload" else null },
        )

        assertEquals(2, queue.size)
        assertEquals(1, startIndex)
        assertEquals("/dl/a.mp4", queue[0].filePath)
        assertEquals("/dl/b.mkv.crdownload", queue[1].filePath)
    }
}
