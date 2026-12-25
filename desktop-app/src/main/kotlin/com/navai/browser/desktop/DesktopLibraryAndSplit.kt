package com.navai.browser.desktop

import com.jestk.browser.domain.model.SplitPane
import com.jestk.browser.domain.model.SplitScreenState
import java.net.URI

/** Desktop split layout modes: single pane, 2-pane (reusing shared [SplitScreenState]), or 3-pane. */
enum class DesktopSplitMode {
    SINGLE,
    DUAL,
    TRIPLE,
}

/**
 * Pure-Kotlin split-screen coordinator for Windows desktop supporting 2 and 3 side-by-side panes.
 * Dual-pane logic delegates directly to shared [SplitScreenState] in `:core-shared`.
 */
data class DesktopSplitLayout(
    val mode: DesktopSplitMode = DesktopSplitMode.SINGLE,
    val dualState: SplitScreenState = SplitScreenState(),
    val thirdTabId: String? = null,
    val activePaneIndex: Int = 0,
    val tripleRatios: Triple<Float, Float, Float> = Triple(1f / 3f, 1f / 3f, 1f / 3f),
) {
    /** Ordered distinct tab IDs currently visible in the split viewport. */
    fun visibleTabIds(): List<String> = when (mode) {
        DesktopSplitMode.SINGLE -> listOfNotNull(dualState.primaryTabId)
        DesktopSplitMode.DUAL -> listOfNotNull(dualState.primaryTabId, dualState.secondaryTabId).distinct()
        DesktopSplitMode.TRIPLE -> listOfNotNull(dualState.primaryTabId, dualState.secondaryTabId, thirdTabId).distinct()
    }

    /** Returns the tab ID currently holding keyboard and address-bar focus. */
    fun focusedTabId(): String? = visibleTabIds().getOrNull(activePaneIndex) ?: visibleTabIds().firstOrNull()

    fun focusPane(index: Int): DesktopSplitLayout {
        val count = visibleTabIds().size
        if (count == 0) return this
        val clamped = index.coerceIn(0, count - 1)
        val dualPane = if (clamped == 1) SplitPane.SECONDARY else SplitPane.PRIMARY
        return copy(activePaneIndex = clamped, dualState = dualState.focusPane(dualPane))
    }

    fun openDual(primaryTabId: String, secondaryTabId: String, widthDp: Int = 1280): DesktopSplitLayout {
        val dual = SplitScreenState.openSplit(primaryTabId, secondaryTabId, availableWidthDp = widthDp, isLandscape = true)
        return if (dual.isEnabled) {
            copy(mode = DesktopSplitMode.DUAL, dualState = dual, thirdTabId = null, activePaneIndex = 1)
        } else {
            copy(mode = DesktopSplitMode.SINGLE, dualState = dual, thirdTabId = null, activePaneIndex = 0)
        }
    }

    fun openTriple(
        firstTabId: String,
        secondTabId: String,
        thirdTabId: String,
        widthDp: Int = 1280,
    ): DesktopSplitLayout {
        val distinct = listOf(firstTabId, secondTabId, thirdTabId).distinct()
        if (widthDp < MIN_TRIPLE_WIDTH_DP || distinct.size < 3) {
            return if (distinct.size >= 2) openDual(distinct[0], distinct[1], widthDp)
            else copy(mode = DesktopSplitMode.SINGLE, dualState = SplitScreenState(primaryTabId = distinct.firstOrNull()), thirdTabId = null, activePaneIndex = 0)
        }
        val dual = SplitScreenState.openSplit(distinct[0], distinct[1], availableWidthDp = widthDp, isLandscape = true)
        return copy(mode = DesktopSplitMode.TRIPLE, dualState = dual, thirdTabId = distinct[2], activePaneIndex = 2)
    }

    fun withDualRatio(rawRatio: Float): DesktopSplitLayout =
        copy(dualState = dualState.withRatio(rawRatio))

    fun withTripleRatios(first: Float, second: Float, third: Float): DesktopSplitLayout {
        val safe = listOf(first, second, third).map { if (it.isFinite() && it > 0f) it else 1f }
        val sum = safe.sum()
        val normalized = safe.map { (it / sum).coerceIn(MIN_TRIPLE_RATIO, MAX_TRIPLE_RATIO) }
        val reSum = normalized.sum()
        return copy(tripleRatios = Triple(normalized[0] / reSum, normalized[1] / reSum, normalized[2] / reSum))
    }

    fun closeToSingle(): DesktopSplitLayout = DesktopSplitLayout(
        mode = DesktopSplitMode.SINGLE,
        dualState = SplitScreenState(primaryTabId = focusedTabId()),
        thirdTabId = null,
        activePaneIndex = 0,
    )

    companion object {
        const val MIN_TRIPLE_WIDTH_DP = 960
        const val MIN_TRIPLE_RATIO = 0.20f
        const val MAX_TRIPLE_RATIO = 0.60f
    }
}

enum class DesktopDownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    CANCELLED,
    FAILED,
}

data class DesktopDownloadItem(
    val id: String,
    val url: String,
    val fileName: String,
    val totalBytes: Long = -1L,
    val receivedBytes: Long = 0L,
    val status: DesktopDownloadStatus = DesktopDownloadStatus.QUEUED,
    val createdAtMs: Long = 0L,
) {
    val progressFraction: Float?
        get() = if (totalBytes > 0L) (receivedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else null
}

/** Pure-JVM download queue accepting only safe `https://` / `http://` URLs. */
class DesktopDownloadQueue(private val clockMs: () -> Long = System::currentTimeMillis) {
    private val items = linkedMapOf<String, DesktopDownloadItem>()
    private var counter = 0

    fun all(): List<DesktopDownloadItem> = items.values.toList().reversed()

    fun enqueue(url: String, fileName: String, totalBytes: Long = -1L): DesktopDownloadItem? {
        val scheme = runCatching { URI(url.trim()).scheme?.lowercase() }.getOrNull()
        if (scheme != "https" && scheme != "http") return null
        val safeName = fileName.trim().ifEmpty { "download" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val id = "dl-${++counter}"
        val item = DesktopDownloadItem(id, url.trim(), safeName, totalBytes, 0L, DesktopDownloadStatus.QUEUED, clockMs())
        items[id] = item
        return item
    }

    fun updateProgress(id: String, receivedBytes: Long, totalBytes: Long? = null): DesktopDownloadItem? {
        val existing = items[id] ?: return null
        val nextTotal = totalBytes ?: existing.totalBytes
        val nextStatus = if (nextTotal > 0L && receivedBytes >= nextTotal) DesktopDownloadStatus.COMPLETED else DesktopDownloadStatus.DOWNLOADING
        return existing.copy(
            receivedBytes = receivedBytes.coerceAtLeast(0L),
            totalBytes = nextTotal,
            status = nextStatus,
        ).also { items[id] = it }
    }

    fun pause(id: String): DesktopDownloadItem? = transition(id, DesktopDownloadStatus.PAUSED) {
        it == DesktopDownloadStatus.QUEUED || it == DesktopDownloadStatus.DOWNLOADING
    }

    fun resume(id: String): DesktopDownloadItem? = transition(id, DesktopDownloadStatus.DOWNLOADING) {
        it == DesktopDownloadStatus.PAUSED
    }

    fun cancel(id: String): DesktopDownloadItem? = transition(id, DesktopDownloadStatus.CANCELLED) {
        it != DesktopDownloadStatus.COMPLETED
    }

    fun remove(id: String): Boolean = items.remove(id) != null

    private fun transition(id: String, target: DesktopDownloadStatus, allowed: (DesktopDownloadStatus) -> Boolean): DesktopDownloadItem? {
        val existing = items[id] ?: return null
        if (!allowed(existing.status)) return existing
        return existing.copy(status = target).also { items[id] = it }
    }
}

data class DesktopHistoryEntry(
    val id: String,
    val url: String,
    val title: String,
    val host: String,
    val visitedAtMs: Long,
)

/** Local history store; incognito visits are strictly ignored. */
class DesktopHistoryStore(private val clockMs: () -> Long = System::currentTimeMillis) {
    private val entries = mutableListOf<DesktopHistoryEntry>()
    private var counter = 0

    fun recordVisit(url: String, title: String, isIncognito: Boolean): DesktopHistoryEntry? {
        if (isIncognito) return null
        val trimmed = url.trim()
        val host = runCatching { URI(trimmed).host?.lowercase() }.getOrNull().orEmpty()
        if (host.isEmpty()) return null
        val entry = DesktopHistoryEntry("h-${++counter}", trimmed, title.ifBlank { host }, host, clockMs())
        entries.add(entry)
        return entry
    }

    fun all(): List<DesktopHistoryEntry> = entries.asReversed().toList()

    fun search(query: String): List<DesktopHistoryEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all()
        return entries.asReversed().filter { it.url.lowercase().contains(q) || it.title.lowercase().contains(q) }
    }

    fun clearSince(cutoffMs: Long): Int {
        val before = entries.size
        entries.removeAll { it.visitedAtMs >= cutoffMs }
        return before - entries.size
    }

    fun clearAll() = entries.clear()
}

data class DesktopBookmark(
    val id: String,
    val url: String,
    val title: String,
    val folder: String = DEFAULT_FOLDER,
    val createdAtMs: Long = 0L,
) {
    companion object {
        const val DEFAULT_FOLDER = "Bookmarks"
    }
}

/** Duplicate-safe bookmark store organized by folders. */
class DesktopBookmarkStore(private val clockMs: () -> Long = System::currentTimeMillis) {
    private val bookmarks = linkedMapOf<String, DesktopBookmark>()
    private var counter = 0

    fun add(url: String, title: String, folder: String = DesktopBookmark.DEFAULT_FOLDER): DesktopBookmark? {
        val normalized = url.trim()
        if (normalized.isEmpty()) return null
        val existing = bookmarks.values.firstOrNull { it.url.equals(normalized, ignoreCase = true) }
        if (existing != null) return existing
        val item = DesktopBookmark(
            id = "bm-${++counter}",
            url = normalized,
            title = title.trim().ifEmpty { normalized },
            folder = folder.trim().ifEmpty { DesktopBookmark.DEFAULT_FOLDER },
            createdAtMs = clockMs(),
        )
        bookmarks[item.id] = item
        return item
    }

    fun moveToFolder(id: String, folder: String): DesktopBookmark? {
        val existing = bookmarks[id] ?: return null
        val target = folder.trim().ifEmpty { DesktopBookmark.DEFAULT_FOLDER }
        return existing.copy(folder = target).also { bookmarks[id] = it }
    }

    fun remove(id: String): Boolean = bookmarks.remove(id) != null

    fun byFolder(folder: String): List<DesktopBookmark> =
        bookmarks.values.filter { it.folder.equals(folder, ignoreCase = true) }

    fun search(query: String): List<DesktopBookmark> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return bookmarks.values.toList()
        return bookmarks.values.filter {
            it.title.lowercase().contains(q) || it.url.lowercase().contains(q) || it.folder.lowercase().contains(q)
        }
    }
}

data class DesktopWorkspace(
    val id: String,
    val name: String,
    val tabIds: List<String> = emptyList(),
)

/** Workspace store isolating tab groups on desktop. */
class DesktopWorkspaceStore {
    private val workspaces = linkedMapOf<String, DesktopWorkspace>()
    var activeWorkspaceId: String = DEFAULT_ID
        private set

    init {
        workspaces[DEFAULT_ID] = DesktopWorkspace(DEFAULT_ID, "Default")
    }

    fun all(): List<DesktopWorkspace> = workspaces.values.toList()

    fun create(id: String, name: String): DesktopWorkspace {
        val workspace = DesktopWorkspace(id.trim(), name.trim().ifEmpty { "Workspace" })
        workspaces[workspace.id] = workspace
        return workspace
    }

    fun rename(id: String, newName: String): DesktopWorkspace? {
        val existing = workspaces[id] ?: return null
        val cleaned = newName.trim().ifEmpty { return existing }
        return existing.copy(name = cleaned).also { workspaces[id] = it }
    }

    fun switchTo(id: String): Boolean {
        if (!workspaces.containsKey(id)) return false
        activeWorkspaceId = id
        return true
    }

    fun assignTab(workspaceId: String, tabId: String, isIncognito: Boolean): Boolean {
        if (isIncognito) return false
        val ws = workspaces[workspaceId] ?: return false
        if (tabId in ws.tabIds) return true
        workspaces[workspaceId] = ws.copy(tabIds = ws.tabIds + tabId)
        return true
    }

    fun delete(id: String): Boolean {
        if (id == DEFAULT_ID || !workspaces.containsKey(id)) return false
        workspaces.remove(id)
        if (activeWorkspaceId == id) activeWorkspaceId = DEFAULT_ID
        return true
    }

    companion object {
        const val DEFAULT_ID = "default"
    }
}

/** SQLite / JDBC-ready DDL statements for future free local desktop persistence (₹0). */
object DesktopLibrarySqlSchema {
    val CREATE_TABLES: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS downloads (id TEXT PRIMARY KEY, url TEXT NOT NULL, file_name TEXT NOT NULL, total_bytes INTEGER NOT NULL, received_bytes INTEGER NOT NULL, status TEXT NOT NULL, created_at_ms INTEGER NOT NULL);",
        "CREATE TABLE IF NOT EXISTS history (id TEXT PRIMARY KEY, url TEXT NOT NULL, title TEXT NOT NULL, host TEXT NOT NULL, visited_at_ms INTEGER NOT NULL);",
        "CREATE TABLE IF NOT EXISTS bookmarks (id TEXT PRIMARY KEY, url TEXT NOT NULL UNIQUE, title TEXT NOT NULL, folder TEXT NOT NULL, created_at_ms INTEGER NOT NULL);",
        "CREATE TABLE IF NOT EXISTS workspaces (id TEXT PRIMARY KEY, name TEXT NOT NULL, tab_ids_json TEXT NOT NULL);",
    )
}
