// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine.gecko

import com.jestk.browser.engine.core.BrowserTabEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeckoDownloadPopupRoutingTest {

    @Test
    fun `enqueuePending preserves order and drainPending clears to avoid duplicate popups`() {
        val tabId = "tab-dl-order"
        GeckoDownloadBridge.clearPending(tabId)
        val first = BrowserTabEvent.DownloadRequested(
            url = "https://cdn.example.com/movie-1.mp4",
            userAgent = null,
            contentDisposition = "attachment; filename=\"movie-1.mp4\"",
            mimeType = "video/mp4",
            contentLength = 50_000_000L,
        )
        val second = BrowserTabEvent.DownloadRequested(
            url = "https://cdn.example.com/movie-2.mkv",
            userAgent = "NavAI",
            contentDisposition = null,
            mimeType = "video/x-matroska",
            contentLength = 120_000_000L,
        )
        GeckoDownloadBridge.enqueuePending(tabId, first)
        GeckoDownloadBridge.enqueuePending(tabId, second)

        val drained = GeckoDownloadBridge.drainPending(tabId)
        assertEquals(listOf(first, second), drained)
        assertTrue(GeckoDownloadBridge.drainPending(tabId).isEmpty())
    }

    @Test
    fun `enqueuePending ignores blank URLs and caps queue safely`() {
        val tabId = "tab-dl-cap"
        GeckoDownloadBridge.clearPending(tabId)
        GeckoDownloadBridge.enqueuePending(
            tabId,
            BrowserTabEvent.DownloadRequested("", null, null, null, -1L),
        )
        assertTrue(GeckoDownloadBridge.drainPending(tabId).isEmpty())

        for (i in 1..15) {
            GeckoDownloadBridge.enqueuePending(
                tabId,
                BrowserTabEvent.DownloadRequested("https://cdn.example.com/part-$i.mp4", null, null, "video/mp4", i.toLong()),
            )
        }
        val drained = GeckoDownloadBridge.drainPending(tabId)
        assertEquals(10, drained.size)
        assertEquals("https://cdn.example.com/part-6.mp4", drained.first().url)
        assertEquals("https://cdn.example.com/part-15.mp4", drained.last().url)
    }
}
