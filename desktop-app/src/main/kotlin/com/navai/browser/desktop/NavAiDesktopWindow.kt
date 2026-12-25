package com.navai.browser.desktop

import com.jestk.browser.engine.core.BrowserEngineType
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Toolkit
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import javax.swing.AbstractAction
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JEditorPane
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTextField
import javax.swing.KeyStroke
import javax.swing.SwingUtilities
import javax.swing.WindowConstants
import javax.swing.event.HyperlinkEvent

/**
 * Lightweight pure-JDK 17 desktop browser window (`javax.swing`, 0 MB extra dependencies).
 * Connects directly to [DesktopShellState], [DesktopEnginePool], [DesktopSplitLayout],
 * [DesktopBookmarkStore], [DesktopHistoryStore], [DesktopDownloadQueue], [DesktopWorkspaceStore],
 * [DesktopLibraryPersistence], and [DesktopChromiumLauncher].
 */
class NavAiDesktopWindow(
    private val engineProfile: DesktopEngineProfile = DesktopEngineProfile.WEBVIEW2_LIGHTWEIGHT,
    private val persistence: DesktopLibraryPersistence = DesktopLibraryPersistence(),
) : JFrame("NavAI Browser Desktop") {

    private val enginePool = DesktopEnginePool(profile = engineProfile)
    private val bookmarks = DesktopBookmarkStore()
    private val history = DesktopHistoryStore()
    private val downloads = DesktopDownloadQueue()
    private val workspaces = DesktopWorkspaceStore()
    private var shellState = DesktopShellState()
    private var splitLayout = DesktopSplitLayout()
    private var darkMode = false

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(12))
        .build()

    private val topChrome = JPanel(BorderLayout())
    private val toolbarRow = JPanel(BorderLayout(6, 0))
    private val statusBar = JPanel(BorderLayout())
    private val tabBar = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4))
    private val addressField = JTextField()
    private val viewportHost = JPanel(BorderLayout())
    private val primaryPane = createViewerPane()
    private val secondaryPane = createViewerPane()
    private val statusLabel = JLabel()
    private var tabCounter = 0

    init {
        defaultCloseOperation = WindowConstants.EXIT_ON_CLOSE
        minimumSize = Dimension(900, 600)
        size = Dimension(1280, 800)
        setLocationRelativeTo(null)

        restorePersistedLibrary()

        topChrome.apply {
            add(tabBar, BorderLayout.NORTH)
            add(buildToolbar(), BorderLayout.SOUTH)
        }

        statusBar.apply {
            statusLabel.font = Font(Font.SANS_SERIF, Font.PLAIN, 11)
            add(statusLabel, BorderLayout.WEST)
        }

        layout = BorderLayout()
        add(topChrome, BorderLayout.NORTH)
        add(viewportHost, BorderLayout.CENTER)
        add(statusBar, BorderLayout.SOUTH)

        addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent?) {
                persistLibrary()
            }
        })

        applyThemeColors()
        installShortcuts()
        openNewTab(DesktopUrlResolver.HOME_URI)
    }

    private fun restorePersistedLibrary() {
        val snapshot = persistence.load()
        darkMode = snapshot.darkMode
        snapshot.bookmarks.forEach { bookmarks.add(it.url, it.title, it.folder) }
        snapshot.history.asReversed().forEach {
            history.recordVisit(it.url, it.title, isIncognito = false)
        }
    }

    private fun persistLibrary() {
        persistence.save(
            bookmarks = bookmarks.search(""),
            history = history.all(),
            darkMode = darkMode,
        )
    }

    private fun applyThemeColors() {
        val chromeBg = if (darkMode) Color(0x0F, 0x17, 0x2A) else Color(0xF1, 0xF5, 0xF9)
        val barBg = if (darkMode) Color(0x1E, 0x29, 0x3B) else Color.WHITE
        val statusBg = if (darkMode) Color(0x0F, 0x17, 0x2A) else Color(0xF8, 0xFA, 0xFC)
        val borderCol = if (darkMode) Color(0x33, 0x41, 0x55) else Color(0xCB, 0xD5, 0xE1)
        val fg = if (darkMode) Color(0xE2, 0xE8, 0xF0) else Color(0x47, 0x55, 0x69)

        topChrome.background = chromeBg
        topChrome.border = BorderFactory.createMatteBorder(0, 0, 1, 0, borderCol)
        tabBar.background = chromeBg
        toolbarRow.background = barBg
        statusBar.background = statusBg
        statusBar.border = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, borderCol),
            BorderFactory.createEmptyBorder(4, 10, 4, 10),
        )
        statusLabel.foreground = fg
        addressField.background = if (darkMode) Color(0x0F, 0x17, 0x2A) else Color.WHITE
        addressField.foreground = if (darkMode) Color(0xF8, 0xFA, 0xFC) else Color(0x0F, 0x17, 0x2A)
        addressField.caretColor = addressField.foreground
        addressField.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(borderCol, 1, true),
            BorderFactory.createEmptyBorder(5, 10, 5, 10),
        )
    }

    private fun buildToolbar(): JPanel {
        val row = toolbarRow.apply {
            border = BorderFactory.createEmptyBorder(6, 8, 6, 8)
        }
        val navButtons = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
            isOpaque = false
            add(compactButton("←", "Back") {
                val ctrl = activeController() ?: return@compactButton
                if (ctrl.goBack()) ctrl.currentUrl.value?.let { loadResolvedInActive(it) }
            })
            add(compactButton("→", "Forward") {
                val ctrl = activeController() ?: return@compactButton
                if (ctrl.goForward()) ctrl.currentUrl.value?.let { loadResolvedInActive(it) }
            })
            add(compactButton("↻", "Reload") { reloadActiveTab() })
            add(compactButton("⌂", "Home") { navigateActiveTab(DesktopUrlResolver.HOME_URI) })
        }
        addressField.apply {
            font = Font(Font.SANS_SERIF, Font.PLAIN, 13)
            addActionListener { navigateActiveTab(text) }
        }
        val rightButtons = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
            isOpaque = false
            add(compactButton("★", "Bookmark current page (Ctrl+D)") { bookmarkActiveTab() })
            add(compactButton("App", "Open current site in native Edge/Chrome App Mode") { openInNativeChromium() })
            add(compactButton("Split", "Toggle 2-pane split view") { toggleSplitView() })
            add(compactButton("Library", "Bookmarks, History & Downloads (Ctrl+H)") { showLibraryDialog() })
            add(compactButton("Theme", "Toggle Dark / Light theme") { toggleTheme() })
            add(compactButton("Ext", "Extensions info") { showExtensionsDialog() })
        }
        row.add(navButtons, BorderLayout.WEST)
        row.add(addressField, BorderLayout.CENTER)
        row.add(rightButtons, BorderLayout.EAST)
        return row
    }

    private fun compactButton(label: String, tooltip: String, onClick: () -> Unit): JButton =
        JButton(label).apply {
            toolTipText = tooltip
            isFocusPainted = false
            font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
            addActionListener { onClick() }
        }

    private fun createViewerPane(): JEditorPane = JEditorPane().apply {
        contentType = "text/html"
        isEditable = false
        addHyperlinkListener { event ->
            if (event.eventType == HyperlinkEvent.EventType.ACTIVATED) {
                event.url?.toString()?.let { navigateActiveTab(it) }
            }
        }
    }

    private fun installShortcuts() {
        val mod = Toolkit.getDefaultToolkit().menuShortcutKeyMaskEx
        val root = rootPane
        bindShortcut(root, KeyStroke.getKeyStroke(KeyEvent.VK_T, mod), "newTab") {
            openNewTab(DesktopUrlResolver.HOME_URI)
        }
        bindShortcut(root, KeyStroke.getKeyStroke(KeyEvent.VK_W, mod), "closeTab") {
            closeTab(shellState.activeTabId)
        }
        bindShortcut(root, KeyStroke.getKeyStroke(KeyEvent.VK_L, mod), "focusAddress") {
            addressField.requestFocusInWindow()
            addressField.selectAll()
        }
        bindShortcut(root, KeyStroke.getKeyStroke(KeyEvent.VK_R, mod), "reloadTab") {
            reloadActiveTab()
        }
        bindShortcut(root, KeyStroke.getKeyStroke(KeyEvent.VK_D, mod), "bookmarkTab") {
            bookmarkActiveTab()
        }
        bindShortcut(root, KeyStroke.getKeyStroke(KeyEvent.VK_H, mod), "openLibrary") {
            showLibraryDialog()
        }
        bindShortcut(root, KeyStroke.getKeyStroke(KeyEvent.VK_TAB, mod), "nextTab") {
            shellState = shellState.applyShortcut(DesktopShortcut.NEXT_TAB)
            addressField.text = shellState.activeTab?.url?.takeUnless { it == DesktopUrlResolver.HOME_URI }.orEmpty()
            syncUi()
        }
    }

    private fun bindShortcut(root: JComponent, stroke: KeyStroke, name: String, action: () -> Unit) {
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(stroke, name)
        root.actionMap.put(name, object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) = action()
        })
    }

    private fun openNewTab(initialUrl: String) {
        val id = "tab-${++tabCounter}"
        val newTab = DesktopTab(
            id = id,
            url = initialUrl,
            title = if (initialUrl == DesktopUrlResolver.HOME_URI) "New Tab" else initialUrl,
        )
        shellState = shellState.copy(tabs = shellState.tabs + newTab, activeTabId = id)
        enginePool.getOrCreate(id, workspaceId = workspaces.activeWorkspaceId, isIncognito = false)
        workspaces.assignTab(workspaces.activeWorkspaceId, id, isIncognito = false)
        if (splitLayout.mode == DesktopSplitMode.DUAL) {
            splitLayout = splitLayout.copy(dualState = splitLayout.dualState.copy(secondaryTabId = id))
        }
        navigateActiveTab(initialUrl)
    }

    private fun closeTab(id: String) {
        enginePool.remove(id, keepState = false)
        shellState = if (shellState.activeTabId == id) {
            shellState.applyShortcut(DesktopShortcut.CLOSE_ACTIVE_TAB)
        } else {
            shellState.copy(tabs = shellState.tabs.filterNot { it.id == id })
        }
        if (shellState.tabs.isEmpty()) {
            openNewTab(DesktopUrlResolver.HOME_URI)
            return
        }
        if (splitLayout.mode == DesktopSplitMode.DUAL && id !in shellState.tabs.map { it.id }) {
            splitLayout = splitLayout.closeToSingle()
        }
        syncUi()
    }

    private fun activeController(): DesktopTabController? =
        enginePool.get(shellState.activeTabId) as? DesktopTabController

    private fun navigateActiveTab(rawInput: String) {
        val tabId = shellState.activeTabId
        when (val target = DesktopUrlResolver.resolve(rawInput)) {
            DesktopNavTarget.Home -> {
                shellState = shellState.copy(
                    tabs = shellState.tabs.map { if (it.id == tabId) it.copy(url = DesktopUrlResolver.HOME_URI, title = "New Tab") else it },
                )
                addressField.text = ""
                primaryPane.text = DesktopUrlResolver.buildHomeHtml(engineProfile.name, shellState.tabs.size)
                syncUi()
            }
            is DesktopNavTarget.Blocked -> {
                JOptionPane.showMessageDialog(this, target.reason, "NavAI Security", JOptionPane.WARNING_MESSAGE)
            }
            is DesktopNavTarget.Url -> {
                activeController()?.loadUrl(target.url)
                loadResolvedInActive(target.url)
            }
        }
    }

    private fun loadResolvedInActive(url: String) {
        val tabId = shellState.activeTabId
        if (url == DesktopUrlResolver.HOME_URI) {
            primaryPane.text = DesktopUrlResolver.buildHomeHtml(engineProfile.name, shellState.tabs.size)
            syncUi()
            return
        }
        addressField.text = url
        val host = runCatching { URI(url).host ?: url }.getOrDefault(url)
        shellState = shellState.copy(
            tabs = shellState.tabs.map { if (it.id == tabId) it.copy(url = url, title = host) else it },
        )
        history.recordVisit(url, host, isIncognito = false)
        primaryPane.text = "<html><body style='font-family:sans-serif;padding:24px;'>Loading <b>${DesktopUrlResolver.escapeHtml(url)}</b>...</body></html>"
        syncUi()

        Thread {
            val html = fetchPageHtml(url)
            SwingUtilities.invokeLater {
                if (shellState.activeTabId == tabId) {
                    primaryPane.text = html
                    primaryPane.caretPosition = 0
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun fetchPageHtml(url: String): String = runCatching {
        val request = HttpRequest.newBuilder(URI(url))
            .timeout(Duration.ofSeconds(15))
            .header("User-Agent", "NavAiBrowser/1.0 (Windows Desktop)")
            .GET()
            .build()
        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        val contentType = response.headers().firstValue("content-type").orElse("text/html")
        val body = response.body().take(120_000)
        if (contentType.contains("html", ignoreCase = true)) {
            body
        } else {
            "<html><body style='font-family:monospace;padding:16px;'><pre>${DesktopUrlResolver.escapeHtml(body)}</pre></body></html>"
        }
    }.getOrElse { error ->
        "<html><body style='font-family:sans-serif;padding:24px;color:#b91c1c;'>" +
            "<h3>Could not open page</h3><p>${DesktopUrlResolver.escapeHtml(error.message ?: "Network error")}</p></body></html>"
    }

    private fun reloadActiveTab() {
        val active = shellState.activeTab ?: return
        navigateActiveTab(active.url)
    }

    private fun bookmarkActiveTab() {
        val active = shellState.activeTab ?: return
        if (active.url == DesktopUrlResolver.HOME_URI) return
        val saved = bookmarks.add(active.url, active.title)
        if (saved != null) {
            persistLibrary()
            statusLabel.text = "Bookmarked: ${saved.title}"
        }
    }

    private fun openInNativeChromium() {
        val active = shellState.activeTab ?: return
        val targetUrl = if (active.url == DesktopUrlResolver.HOME_URI) "https://duckduckgo.com" else active.url
        val launched = DesktopChromiumLauncher.launch(targetUrl)
        if (!launched) {
            JOptionPane.showMessageDialog(
                this,
                "Could not find Microsoft Edge or Google Chrome on this PC.\nInstall Edge or Chrome to open heavy JS sites in full App Mode.",
                "Native App Mode",
                JOptionPane.INFORMATION_MESSAGE,
            )
        } else {
            statusLabel.text = "Opened in native Chromium App Mode: $targetUrl"
        }
    }

    private fun toggleTheme() {
        darkMode = !darkMode
        applyThemeColors()
        persistLibrary()
        syncUi()
    }

    private fun toggleSplitView() {
        splitLayout = if (splitLayout.mode == DesktopSplitMode.DUAL) {
            splitLayout.closeToSingle()
        } else {
            val first = shellState.activeTabId
            if (shellState.tabs.size < 2) {
                openNewTab(DesktopUrlResolver.HOME_URI)
            }
            val second = shellState.tabs.firstOrNull { it.id != first }?.id ?: first
            secondaryPane.text = DesktopUrlResolver.buildHomeHtml(engineProfile.name, shellState.tabs.size)
            splitLayout.openDual(first, second, widthDp = width)
        }
        syncUi()
    }

    private fun showLibraryDialog() {
        val bmText = bookmarks.search("").joinToString("\n") { "• ${it.title} — ${it.url}" }.ifEmpty { "(no bookmarks)" }
        val histText = history.all().take(10).joinToString("\n") { "• ${it.title} — ${it.url}" }.ifEmpty { "(no history)" }
        val dlText = downloads.all().joinToString("\n") { "• ${it.fileName} (${it.status})" }.ifEmpty { "(no downloads)" }
        val message = "BOOKMARKS\n$bmText\n\nHISTORY\n$histText\n\nDOWNLOADS\n$dlText"
        JOptionPane.showMessageDialog(this, message, "NavAI Library", JOptionPane.INFORMATION_MESSAGE)
    }

    private fun showExtensionsDialog() {
        val message = "NavAI Desktop Extensions (.xpi)\n\n" +
            "Shared bridge: assets/extensions/navai-bridge (platform: \"windows\")\n" +
            "Profile: ${engineProfile.name}\n\n" +
            "Full interactive .xpi installation in Windows uses the native Gecko desktop runtime."
        JOptionPane.showMessageDialog(this, message, "Extensions", JOptionPane.INFORMATION_MESSAGE)
    }

    private fun syncUi() {
        tabBar.removeAll()
        shellState.tabs.forEach { tab ->
            val isActive = tab.id == shellState.activeTabId
            val chip = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
                background = if (isActive) Color.WHITE else Color(0xE2, 0xE8, 0xF0)
                border = BorderFactory.createLineBorder(Color(0xCB, 0xD5, 0xE1), 1, true)
                val titleBtn = JButton(tab.title.take(20)).apply {
                    isBorderPainted = false
                    isContentAreaFilled = false
                    font = Font(Font.SANS_SERIF, if (isActive) Font.BOLD else Font.PLAIN, 12)
                    addActionListener {
                        shellState = shellState.copy(activeTabId = tab.id)
                        addressField.text = if (tab.url == DesktopUrlResolver.HOME_URI) "" else tab.url
                        syncUi()
                    }
                }
                val closeBtn = JButton("×").apply {
                    isBorderPainted = false
                    isContentAreaFilled = false
                    font = Font(Font.SANS_SERIF, Font.BOLD, 12)
                    addActionListener { closeTab(tab.id) }
                }
                add(titleBtn)
                add(closeBtn)
            }
            tabBar.add(chip)
        }
        tabBar.add(compactButton("+", "New tab (Ctrl+T)") { openNewTab(DesktopUrlResolver.HOME_URI) })
        tabBar.revalidate()
        tabBar.repaint()

        viewportHost.removeAll()
        val mainView: Component = if (splitLayout.mode == DesktopSplitMode.DUAL) {
            JSplitPane(JSplitPane.HORIZONTAL_SPLIT, JScrollPane(primaryPane), JScrollPane(secondaryPane)).apply {
                resizeWeight = 0.5
            }
        } else {
            JScrollPane(primaryPane)
        }
        viewportHost.add(mainView, BorderLayout.CENTER)
        viewportHost.revalidate()
        viewportHost.repaint()

        val activeWorkspace = workspaces.all().firstOrNull { it.id == workspaces.activeWorkspaceId }?.name ?: "Default"
        val splitTag = if (splitLayout.mode == DesktopSplitMode.DUAL) "Split 2-pane" else "Single pane"
        statusLabel.text = "Engine: ${engineProfile.name} (${BrowserEngineType.WEBVIEW.name})  |  Workspace: $activeWorkspace  |  $splitTag  |  Tabs: ${shellState.tabs.size}  |  ₹0 Free"
    }
}
