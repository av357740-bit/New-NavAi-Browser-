package com.navai.browser.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopPersistenceAndLauncherTest {

    @Test
    fun `persists and restores bookmarks history and dark mode across restarts`() {
        val tempDir = Files.createTempDirectory("navai-desktop-store-").toFile()
        try {
            val storeFile = File(tempDir, "library.tsv")
            val store = DesktopLibraryPersistence(storeFile)
            val saved = store.save(
                bookmarks = listOf(
                    DesktopBookmark("b1", "https://addons.mozilla.org/en-US/android/", "AMO\tStore", "Ext", 10L),
                    DesktopBookmark("b2", "https://example.com/?a=1&b=2", "Example", "General", 20L),
                ),
                history = listOf(
                    DesktopHistoryEntry("h1", "https://duckduckgo.com/?q=navai", "Search NavAI", "duckduckgo.com", 30L),
                ),
                darkMode = true,
            )
            assertTrue(saved)

            val loaded = store.load()
            assertTrue(loaded.darkMode)
            assertEquals(2, loaded.bookmarks.size)
            assertEquals("AMO\tStore", loaded.bookmarks[0].title)
            assertEquals("https://example.com/?a=1&b=2", loaded.bookmarks[1].url)
            assertEquals(1, loaded.history.size)
            assertEquals("duckduckgo.com", loaded.history[0].host)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `missing file returns empty light-mode snapshot`() {
        val missing = File(System.getProperty("java.io.tmpdir"), "does-not-exist-navai-${System.nanoTime()}.tsv")
        val loaded = DesktopLibraryPersistence(missing).load()
        assertFalse(loaded.darkMode)
        assertTrue(loaded.bookmarks.isEmpty())
        assertTrue(loaded.history.isEmpty())
    }

    @Test
    fun `detects Windows and Unix Chromium executables and validates app-mode URLs`() {
        val winExe = DesktopChromiumLauncher.findExecutable(
            osName = "Windows 11",
            exists = { it.endsWith("msedge.exe") && it.contains("(x86)") },
        )
        assertEquals("C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe", winExe)

        val linuxExe = DesktopChromiumLauncher.findExecutable(
            osName = "Linux",
            exists = { it == "/usr/bin/chromium" },
        )
        assertEquals("/usr/bin/chromium", linuxExe)

        assertNull(DesktopChromiumLauncher.buildAppModeCommand(winExe!!, "javascript:alert(1)"))
        assertNull(DesktopChromiumLauncher.buildAppModeCommand(winExe, "file:///C:/secret.txt"))

        val cmd = DesktopChromiumLauncher.buildAppModeCommand(
            executablePath = winExe,
            url = "https://youtube.com",
            proxyServerFlag = "--proxy-server=socks5://127.0.0.1:9050",
        )
        assertEquals(
            listOf(
                winExe,
                "--app=https://youtube.com",
                "--new-window",
                "--proxy-server=socks5://127.0.0.1:9050",
            ),
            cmd,
        )
    }
}
