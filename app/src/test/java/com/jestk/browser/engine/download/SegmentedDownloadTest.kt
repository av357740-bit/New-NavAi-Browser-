// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine.download

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.jestk.browser.domain.model.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class SegmentedDownloadTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun chooseSegmentCount_scalesBySizeAndRespectsRangeAndEncoding() {
        assertThat(SegmentedDownloadPolicy.chooseSegmentCount(512_000L, supportsRange = true)).isEqualTo(1)
        assertThat(SegmentedDownloadPolicy.chooseSegmentCount(20L * 1024L * 1024L, supportsRange = false)).isEqualTo(1)
        assertThat(SegmentedDownloadPolicy.chooseSegmentCount(20L * 1024L * 1024L, supportsRange = true, isEncoded = true)).isEqualTo(1)
        assertThat(SegmentedDownloadPolicy.chooseSegmentCount(3L * 1024L * 1024L, supportsRange = true)).isEqualTo(3)
        assertThat(SegmentedDownloadPolicy.chooseSegmentCount(6L * 1024L * 1024L, supportsRange = true)).isEqualTo(4)
        assertThat(SegmentedDownloadPolicy.chooseSegmentCount(40L * 1024L * 1024L, supportsRange = true)).isEqualTo(8)
        assertThat(SegmentedDownloadPolicy.chooseSegmentCount(250L * 1024L * 1024L, supportsRange = true)).isEqualTo(16)
    }

    @Test
    fun planSegments_coversEveryByteWithoutGapOrOverlap() {
        val total = 10_000_003L
        val segments = SegmentedDownloadPolicy.planSegments(total, 8)
        assertThat(segments).hasSize(8)
        assertThat(segments.first().start).isEqualTo(0L)
        assertThat(segments.last().end).isEqualTo(total - 1L)
        var cursor = 0L
        for (seg in segments) {
            assertThat(seg.start).isEqualTo(cursor)
            assertThat(seg.end).isAtLeast(seg.start)
            cursor = seg.end + 1L
        }
        assertThat(cursor).isEqualTo(total)
    }

    @Test
    fun validatorAndPartialRangeValidation_rejectWeakEtagsAndWrongOffsets() {
        assertThat(SegmentedDownloadPolicy.isStrongEtag("\"abc123\"")).isTrue()
        assertThat(SegmentedDownloadPolicy.isStrongEtag("W/\"abc123\"")).isFalse()
        assertThat(SegmentedDownloadPolicy.pickIfRangeValidator("W/\"weak\"", "Wed, 21 Oct 2026 07:28:00 GMT"))
            .isEqualTo("Wed, 21 Oct 2026 07:28:00 GMT")
        assertThat(SegmentedDownloadPolicy.pickIfRangeValidator("\"strong\"", "Wed, 21 Oct 2026 07:28:00 GMT"))
            .isEqualTo("\"strong\"")

        assertThat(SegmentedDownloadPolicy.isValidPartialResponse(206, "bytes 100-199/500", 100, 199, 500)).isTrue()
        assertThat(SegmentedDownloadPolicy.isValidPartialResponse(200, "bytes 100-199/500", 100, 199, 500)).isFalse()
        assertThat(SegmentedDownloadPolicy.isValidPartialResponse(206, "bytes 0-199/500", 100, 199, 500)).isFalse()
        assertThat(SegmentedDownloadPolicy.isValidPartialResponse(206, "bytes 100-199/999", 100, 199, 500)).isFalse()
        assertThat(SegmentedDownloadPolicy.isValidPartialResponse(206, null, 100, 199, 500)).isFalse()
    }

    @Test
    fun retryDelay_respectsRetryAfterAndBoundsExponentialBackoff() {
        assertThat(SegmentedDownloadPolicy.retryDelayMs(0, retryAfterHeader = "2")).isEqualTo(2_000L)
        assertThat(SegmentedDownloadPolicy.retryDelayMs(0, retryAfterHeader = "99")).isEqualTo(5_000L)
        assertThat(SegmentedDownloadPolicy.retryDelayMs(0, jitterMs = 50L)).isEqualTo(350L)
        assertThat(SegmentedDownloadPolicy.retryDelayMs(1, jitterMs = 0L)).isEqualTo(600L)
        assertThat(SegmentedDownloadPolicy.retryDelayMs(10, jitterMs = 500L)).isEqualTo(5_000L)
    }

    @Test
    fun segmentStateStore_roundTripsAtomicallyAndCleansUp() {
        val part = File(tempFolder.root, "movie.mp4.crdownload")
        part.writeBytes(ByteArray(1024))
        val meta = SegmentedDownloadMeta(
            totalBytes = 1024L,
            validator = "\"etag-v1\"",
            segments = listOf(
                DownloadSegmentState(0, 0L, 511L, 512L),
                DownloadSegmentState(1, 512L, 1023L, 128L),
            ),
        )
        SegmentStateStore.save(part, meta)
        val loaded = SegmentStateStore.load(part)
        assertThat(loaded).isEqualTo(meta)
        assertThat(loaded?.totalDownloaded).isEqualTo(640L)

        val renamed = File(tempFolder.root, "renamed.mp4.crdownload")
        part.renameTo(renamed)
        SegmentStateStore.rename(part, renamed)
        assertThat(SegmentStateStore.metaFileFor(part).exists()).isFalse()
        assertThat(SegmentStateStore.load(renamed)).isEqualTo(meta)

        SegmentStateStore.delete(renamed)
        assertThat(SegmentStateStore.metaFileFor(renamed).exists()).isFalse()
    }

    @Test
    fun downloadHttpClient_enablesHighPerHostConcurrency() {
        val client = createDownloadHttpClient()
        assertThat(client.dispatcher.maxRequestsPerHost).isAtLeast(16)
        assertThat(client.dispatcher.maxRequests).isAtLeast(64)
        assertThat(client.retryOnConnectionFailure).isTrue()
    }

    @Test
    fun performDownload_usesParallelRangeRequestsAndAssemblesExactBytes() = runBlocking {
        val size = 3 * 1024 * 1024
        val payload = ByteArray(size) { ((it * 31) xor (it ushr 8)).toByte() }
        val rangeCalls = AtomicInteger(0)
        val ifRangeMatches = AtomicInteger(0)
        val etag = "\"movie-v1\""

        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val range = request.getHeader("Range")
                    if (range == null) {
                        return MockResponse()
                            .setResponseCode(200)
                            .addHeader("Accept-Ranges", "bytes")
                            .addHeader("ETag", etag)
                            .addHeader("Content-Length", size.toString())
                            .setBody(Buffer().write(payload))
                    }
                    rangeCalls.incrementAndGet()
                    if (request.getHeader("If-Range") == etag) ifRangeMatches.incrementAndGet()
                    val m = Regex("bytes=(\\d+)-(\\d+)").matchEntire(range)!!
                    val start = m.groupValues[1].toInt()
                    val end = m.groupValues[2].toInt()
                    return MockResponse()
                        .setResponseCode(206)
                        .addHeader("Content-Range", "bytes $start-$end/$size")
                        .addHeader("Content-Length", (end - start + 1).toString())
                        .setBody(Buffer().write(payload, start, end - start + 1))
                }
            }
            server.start()

            val repo = FakeDownloadRepository()
            val manager = HoriDownloadManager(context, repo, Dispatchers.IO)
            val target = File(tempFolder.root, "large.bin")
            val id = repo.recordDownload(
                url = server.url("/large.bin").toString(),
                fileName = target.name,
                filePath = target.absolutePath,
                mimeType = "application/octet-stream",
                contentLength = size.toLong(),
            )
            manager.performDownload(id, onProgress = {}, onComplete = {}, onError = { _, _ -> })
            val deadline = System.currentTimeMillis() + 10_000
            while (repo.getDownloadById(id)!!.status != DownloadStatus.COMPLETED) {
                check(System.currentTimeMillis() < deadline) { "Timed out waiting for parallel download" }
                Thread.sleep(15)
            }

            assertThat(rangeCalls.get()).isGreaterThan(0)
            assertThat(ifRangeMatches.get()).isEqualTo(rangeCalls.get())
            assertThat(target.readBytes()).isEqualTo(payload)
            assertThat(SegmentStateStore.metaFileFor(File("${target.absolutePath}.crdownload")).exists()).isFalse()
        }
    }

    @Test
    fun performDownload_fallsBackToSingleStreamWhenSecondaryRangeIsRejected() = runBlocking {
        val size = 3 * 1024 * 1024
        val payload = ByteArray(size) { (it % 251).toByte() }

        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    return if (request.getHeader("Range") != null) {
                        MockResponse().setResponseCode(403).setBody("forbidden range")
                    } else {
                        MockResponse()
                            .setResponseCode(200)
                            .addHeader("Accept-Ranges", "bytes")
                            .addHeader("Content-Length", size.toString())
                            .setBody(Buffer().write(payload))
                    }
                }
            }
            server.start()

            val repo = FakeDownloadRepository()
            val manager = HoriDownloadManager(context, repo, Dispatchers.IO)
            val target = File(tempFolder.root, "fallback.bin")
            val id = repo.recordDownload(
                url = server.url("/fallback.bin").toString(),
                fileName = target.name,
                filePath = target.absolutePath,
                mimeType = "application/octet-stream",
                contentLength = size.toLong(),
            )
            manager.performDownload(id, onProgress = {}, onComplete = {}, onError = { _, _ -> })
            val deadline = System.currentTimeMillis() + 10_000
            while (repo.getDownloadById(id)!!.status != DownloadStatus.COMPLETED) {
                check(System.currentTimeMillis() < deadline) { "Timed out waiting for fallback download" }
                Thread.sleep(15)
            }

            assertThat(target.readBytes()).isEqualTo(payload)
        }
    }
}
