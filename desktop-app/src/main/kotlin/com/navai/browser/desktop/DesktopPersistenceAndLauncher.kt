package com.navai.browser.desktop

import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.net.URLDecoder

/** Snapshot loaded from / saved to the user's local desktop profile folder (`₹0`, zero cloud). */
data class DesktopLibrarySnapshot(
    val bookmarks: List<DesktopBookmark> = emptyList(),
    val history: List<DesktopHistoryEntry> = emptyList(),
    val darkMode: Boolean = false,
)

/**
 * Pure-JDK persistence store for desktop bookmarks, non-incognito history, and theme preference.
 * Uses a simple tab-separated URL-encoded record format so it needs **0 external libraries** and
 * stays resilient against corrupt lines, special characters, and newlines.
 */
class DesktopLibraryPersistence(
    private val file: File = defaultStorageFile(),
) {
    fun save(
        bookmarks: List<DesktopBookmark>,
        history: List<DesktopHistoryEntry>,
        darkMode: Boolean,
    ): Boolean = runCatching {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()

        val sb = StringBuilder()
        sb.append("THEME\t").append(if (darkMode) "dark" else "light").append('\n')
        bookmarks.forEach { bm ->
            sb.append("BM\t")
                .append(enc(bm.url)).append('\t')
                .append(enc(bm.title)).append('\t')
                .append(enc(bm.folder)).append('\t')
                .append(bm.createdAtMs)
                .append('\n')
        }
        // Cap persisted history to the latest 500 entries so startup stays instant.
        history.take(MAX_HISTORY_ENTRIES).forEach { entry ->
            sb.append("HIST\t")
                .append(enc(entry.url)).append('\t')
                .append(enc(entry.title)).append('\t')
                .append(enc(entry.host)).append('\t')
                .append(entry.visitedAtMs)
                .append('\n')
        }

        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(sb.toString(), StandardCharsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(sb.toString(), StandardCharsets.UTF_8)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    fun load(): DesktopLibrarySnapshot {
        if (!file.isFile) return DesktopLibrarySnapshot()
        var darkMode = false
        val bookmarks = mutableListOf<DesktopBookmark>()
        val history = mutableListOf<DesktopHistoryEntry>()

        runCatching {
            file.readLines(StandardCharsets.UTF_8).forEachIndexed { idx, line ->
                if (line.isBlank()) return@forEachIndexed
                val parts = line.split('\t')
                when (parts.firstOrNull()) {
                    "THEME" -> darkMode = parts.getOrNull(1) == "dark"
                    "BM" -> if (parts.size >= 5) {
                        val url = dec(parts[1])
                        val title = dec(parts[2])
                        val folder = dec(parts[3])
                        val ts = parts[4].toLongOrNull() ?: 0L
                        if (url.isNotBlank()) {
                            bookmarks.add(DesktopBookmark("bm-loaded-$idx", url, title, folder, ts))
                        }
                    }
                    "HIST" -> if (parts.size >= 5) {
                        val url = dec(parts[1])
                        val title = dec(parts[2])
                        val host = dec(parts[3])
                        val ts = parts[4].toLongOrNull() ?: 0L
                        if (url.isNotBlank() && host.isNotBlank()) {
                            history.add(DesktopHistoryEntry("h-loaded-$idx", url, title, host, ts))
                        }
                    }
                }
            }
        }
        return DesktopLibrarySnapshot(
            bookmarks = bookmarks,
            history = history,
            darkMode = darkMode,
        )
    }

    private fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    private fun dec(value: String): String = runCatching {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    }.getOrDefault(value)

    companion object {
        const val MAX_HISTORY_ENTRIES = 500

        fun defaultStorageFile(): File {
            val home = System.getProperty("user.home") ?: "."
            return File(home, ".navai-browser/library.tsv")
        }
    }
}

/**
 * Launches heavy JavaScript sites (YouTube, Gmail, etc.) in a **native Chromium App Mode window**
 * using the user's already-installed Edge / Chrome / Brave binary — **0 MB extra download**.
 */
object DesktopChromiumLauncher {
    private val WINDOWS_CANDIDATES = listOf(
        "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
        "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
        "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
        "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
        "C:\\Program Files\\BraveSoftware\\Brave-Browser\\Application\\brave.exe",
    )

    private val UNIX_CANDIDATES = listOf(
        "/usr/bin/microsoft-edge",
        "/usr/bin/google-chrome",
        "/usr/bin/chromium",
        "/usr/bin/chromium-browser",
        "/usr/bin/brave-browser",
    )

    /** Returns the first available Chromium executable path on this machine, or null if none found. */
    fun findExecutable(
        osName: String = System.getProperty("os.name").orEmpty(),
        exists: (String) -> Boolean = { File(it).isFile },
    ): String? {
        val candidates = if (osName.contains("win", ignoreCase = true)) {
            WINDOWS_CANDIDATES
        } else {
            UNIX_CANDIDATES
        }
        return candidates.firstOrNull { exists(it) }
    }

    /**
     * Builds a safe `--app=<url>` command line. Rejects non-HTTP(S) schemes so local files or
     * `javascript:` URLs can never be passed to an external browser process.
     */
    fun buildAppModeCommand(
        executablePath: String,
        url: String,
        proxyServerFlag: String? = null,
    ): List<String>? {
        val trimmedUrl = url.trim()
        val parsed = runCatching { URI(trimmedUrl) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase()
        if ((scheme != "https" && scheme != "http") || parsed.host.isNullOrBlank()) return null

        val cmd = mutableListOf(executablePath, "--app=$trimmedUrl", "--new-window")
        val proxy = proxyServerFlag?.trim().orEmpty()
        if (proxy.startsWith("--proxy-server=") && proxy.length > "--proxy-server=".length) {
            cmd.add(proxy)
        }
        return cmd
    }

    /** Attempts to spawn the native Chromium app-mode window. Returns true on successful launch. */
    fun launch(url: String, proxyServerFlag: String? = null): Boolean {
        val exe = findExecutable() ?: return false
        val cmd = buildAppModeCommand(exe, url, proxyServerFlag) ?: return false
        return runCatching {
            ProcessBuilder(cmd).start()
            true
        }.getOrDefault(false)
    }
}
