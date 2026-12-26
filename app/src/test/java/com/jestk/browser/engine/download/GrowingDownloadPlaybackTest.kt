// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine.download

import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class GrowingDownloadPlaybackTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        DownloadRangeTracker.resetForTests()
    }

    @Test
    fun rangeTracker_mergesOutOfOrderAndOverlappingIntervals() {
        DownloadRangeTracker.register(1L, "/tmp/movie.mp4.crdownload", 1000L)
        DownloadRangeTracker.markWritten(1L, 0L, 100L)
        DownloadRangeTracker.markWritten(1L, 500L, 200L)
        assertEquals(100L, DownloadRangeTracker.contiguousAvailableFrom(1L, 0L))
        assertEquals(0L, DownloadRangeTracker.contiguousAvailableFrom(1L, 100L))
        assertEquals(200L, DownloadRangeTracker.contiguousAvailableFrom(1L, 500L))

        DownloadRangeTracker.markWritten(1L, 100L, 400L)
        assertEquals(700L, DownloadRangeTracker.contiguousAvailableFrom(1L, 0L))

        DownloadRangeTracker.markWritten(1L, 650L, 350L)
        assertEquals(1000L, DownloadRangeTracker.contiguousAvailableFrom(1L, 0L))
        assertEquals(1, DownloadRangeTracker.snapshotFor(1L)?.downloadedRanges?.size)
    }

    @Test
    fun playableThreshold_startsAt5PercentOr2Mb() {
        val hundredMb = 100L * 1024L * 1024L
        assertFalse(DownloadRangeTracker.isPlayableThresholdMet(100L * 1024L, hundredMb))
        assertTrue(DownloadRangeTracker.isPlayableThresholdMet(2L * 1024L * 1024L, hundredMb))
        assertTrue(DownloadRangeTracker.isPlayableThresholdMet(5L * 1024L * 1024L, hundredMb))

        val tenMb = 10L * 1024L * 1024L
        assertFalse(DownloadRangeTracker.isPlayableThresholdMet(256L * 1024L, tenMb))
        assertTrue(DownloadRangeTracker.isPlayableThresholdMet(512L * 1024L, tenMb))
    }

    @Test
    fun segmentedPolicy_boostsTo16ConnectionsAndPrioritizesMp4MoovTail() {
        assertEquals(16, SegmentedDownloadPolicy.chooseSegmentCount(200L * 1024L * 1024L, supportsRange = true))
        assertEquals(8, SegmentedDownloadPolicy.chooseSegmentCount(50L * 1024L * 1024L, supportsRange = true))
        assertEquals(1, SegmentedDownloadPolicy.chooseSegmentCount(200L * 1024L * 1024L, supportsRange = false))

        assertTrue(SegmentedDownloadPolicy.isVideoFile("movie.mp4", "application/octet-stream"))
        assertTrue(SegmentedDownloadPolicy.isVideoFile("clip", "video/webm"))
        assertFalse(SegmentedDownloadPolicy.isVideoFile("app.apk", "application/vnd.android.package-archive"))

        assertEquals(listOf(0, 5, 1, 2, 3, 4), SegmentedDownloadPolicy.prioritizeSegmentIndices(6, prioritizeTailForMoov = true))
        assertEquals(listOf(0, 1, 2, 3, 4, 5), SegmentedDownloadPolicy.prioritizeSegmentIndices(6, prioritizeTailForMoov = false))
    }

    @Test
    fun growingDataSource_streamsFrom5PercentTo100PercentWithoutStoppingEarly() {
        val totalSize = 64 * 1024
        val expected = ByteArray(totalSize) { i -> ((i * 31 + 7) and 0xFF).toByte() }
        val partFile = tempFolder.newFile("movie.mp4.crdownload")
        val finalFile = tempFolder.newFile("movie.mp4").apply { delete() }

        RandomAccessFile(partFile, "rw").use { it.setLength(totalSize.toLong()) }
        val id = 42L
        DownloadRangeTracker.register(id, partFile.absolutePath, totalSize.toLong())

        // Write only first 5% (~3.2 KB) before player starts reading.
        val initialChunk = 4096
        RandomAccessFile(partFile, "rw").use { it.write(expected, 0, initialChunk) }
        DownloadRangeTracker.markWritten(id, 0L, initialChunk.toLong())

        val executor = Executors.newSingleThreadExecutor()
        val writerFuture = executor.submit {
            var pos = initialChunk
            RandomAccessFile(partFile, "rw").use { raf ->
                while (pos < totalSize) {
                    Thread.sleep(15)
                    val len = minOf(8192, totalSize - pos)
                    raf.seek(pos.toLong())
                    raf.write(expected, pos, len)
                    DownloadRangeTracker.markWritten(id, pos.toLong(), len.toLong())
                    pos += len
                }
            }
            partFile.renameTo(finalFile)
            DownloadRangeTracker.markCompleted(id, finalFile.absolutePath, totalSize.toLong())
        }

        val dataSource = GrowingDownloadDataSource(id, partFile.absolutePath, waitTimeoutMs = 5_000L)
        val out = ByteArrayOutputStream(totalSize)
        val readBuf = ByteArray(3000)
        try {
            val length = dataSource.open(DataSpec(GrowingDownloadDataSource.uriFor(id)))
            assertEquals(totalSize.toLong(), length)
            while (true) {
                val n = dataSource.read(readBuf, 0, readBuf.size)
                if (n == C.RESULT_END_OF_INPUT) break
                out.write(readBuf, 0, n)
            }
        } finally {
            dataSource.close()
        }

        writerFuture.get(5, TimeUnit.SECONDS)
        executor.shutdownNow()
        assertArrayEquals(expected, out.toByteArray())
        assertTrue(DownloadRangeTracker.isComplete(id))
    }

    @Test
    fun awaitBytes_wakesUpImmediatelyOnFailure() {
        val id = 99L
        DownloadRangeTracker.register(id, "/tmp/fail.mp4.crdownload", 10_000L)
        val executor = Executors.newSingleThreadExecutor()
        executor.submit {
            Thread.sleep(40)
            DownloadRangeTracker.markFailed(id, "network_error")
        }
        val result = DownloadRangeTracker.awaitBytes(id, offset = 0L, minBytes = 100L, timeoutMs = 5_000L)
        executor.shutdownNow()
        assertEquals(RangeWaitResult.FAILED, result)
    }
}
