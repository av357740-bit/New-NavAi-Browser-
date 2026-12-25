package com.navai.browser.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopLibraryAndSplitTest {

    @Test
    fun `split layout supports dual and triple panes and clamps ratios`() {
        val dual = DesktopSplitLayout().openDual("t1", "t2", widthDp = 1280)
        assertEquals(DesktopSplitMode.DUAL, dual.mode)
        assertEquals(listOf("t1", "t2"), dual.visibleTabIds())
        assertEquals("t2", dual.focusedTabId())

        val triple = dual.openTriple("t1", "t2", "t3", widthDp = 1280)
            .withTripleRatios(10f, 1f, 1f)
        assertEquals(DesktopSplitMode.TRIPLE, triple.mode)
        assertEquals(listOf("t1", "t2", "t3"), triple.visibleTabIds())
        val total = triple.tripleRatios.first + triple.tripleRatios.second + triple.tripleRatios.third
        assertEquals(1f, total, 0.001f)
        assertTrue(triple.tripleRatios.first <= DesktopSplitLayout.MAX_TRIPLE_RATIO + 0.01f)

        val fallback = DesktopSplitLayout().openTriple("t1", "t2", "t3", widthDp = 800)
        assertEquals(DesktopSplitMode.DUAL, fallback.mode)
        assertEquals("t2", fallback.closeToSingle().focusedTabId())
    }

    @Test
    fun `download queue validates schemes and transitions cleanly`() {
        val queue = DesktopDownloadQueue { 100L }
        assertNull(queue.enqueue("javascript:alert(1)", "bad.js"))
        val item = queue.enqueue("https://example.com/file.xpi", "addon:1.xpi", totalBytes = 200L)
        assertNotNull(item)
        assertEquals("addon_1.xpi", item!!.fileName)
        assertEquals(DesktopDownloadStatus.DOWNLOADING, queue.updateProgress(item.id, 100L)!!.status)
        assertEquals(0.5f, queue.updateProgress(item.id, 100L)!!.progressFraction!!, 0.001f)
        assertEquals(DesktopDownloadStatus.PAUSED, queue.pause(item.id)!!.status)
        assertEquals(DesktopDownloadStatus.DOWNLOADING, queue.resume(item.id)!!.status)
        assertEquals(DesktopDownloadStatus.COMPLETED, queue.updateProgress(item.id, 200L)!!.status)
        assertEquals(DesktopDownloadStatus.COMPLETED, queue.cancel(item.id)!!.status)
    }

    @Test
    fun `history ignores incognito and bookmarks deduplicate`() {
        var now = 10L
        val history = DesktopHistoryStore { now++ }
        assertNull(history.recordVisit("https://secret.example", "Secret", isIncognito = true))
        assertNotNull(history.recordVisit("https://navai.example/docs", "NavAI Docs", isIncognito = false))
        assertEquals(1, history.search("docs").size)
        assertEquals(1, history.clearSince(10L))
        assertTrue(history.all().isEmpty())

        val bookmarks = DesktopBookmarkStore { 50L }
        val first = bookmarks.add("https://addons.mozilla.org", "AMO")!!
        val duplicate = bookmarks.add("https://addons.mozilla.org", "AMO Copy")!!
        assertEquals(first.id, duplicate.id)
        assertEquals("Extensions", bookmarks.moveToFolder(first.id, "Extensions")!!.folder)
        assertEquals(1, bookmarks.byFolder("Extensions").size)
    }

    @Test
    fun `workspaces isolate tabs and block incognito assignment`() {
        val store = DesktopWorkspaceStore()
        store.create("work", "Work")
        assertTrue(store.switchTo("work"))
        assertFalse(store.assignTab("work", "inc-1", isIncognito = true))
        assertTrue(store.assignTab("work", "tab-1", isIncognito = false))
        assertEquals("Work Projects", store.rename("work", "Work Projects")!!.name)
        assertFalse(store.delete(DesktopWorkspaceStore.DEFAULT_ID))
        assertTrue(store.delete("work"))
        assertEquals(DesktopWorkspaceStore.DEFAULT_ID, store.activeWorkspaceId)
        assertEquals(4, DesktopLibrarySqlSchema.CREATE_TABLES.size)
    }
}
