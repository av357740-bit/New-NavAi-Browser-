package com.jestk.browser.ui.viewmodel.tabs

import androidx.annotation.MainThread
import com.jestk.browser.domain.model.OverlayType
import com.jestk.browser.domain.model.ScreenType
import com.jestk.browser.domain.model.Tab
import com.jestk.browser.domain.model.TabFolder
import com.jestk.browser.domain.model.WebPrefs
import com.jestk.browser.domain.model.Workspace
import com.jestk.browser.engine.DesktopModeExemptions
import com.jestk.browser.engine.FaviconManager
import com.jestk.browser.engine.PageDesktopOverrides
import com.jestk.browser.engine.ProfileCleanup
import com.jestk.browser.engine.SnapshotEngine
import com.jestk.browser.engine.WebViewStateStore
import com.jestk.browser.engine.applyTabWebPrefs
import com.jestk.browser.engine.desktopReloadTargetUrl
import com.jestk.browser.engine.webPrefsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

internal class Workspaces(
    private val ctx: TabCoordinatorContext,
    private val activation: TabActivation,
) {
    private val tabRepository = ctx.tabRepository
    private val webViewPool = ctx.webViewPool
    private val tabOperationMutex = ctx.tabOperationMutex
    private val tabThemeColors = ctx.tabThemeColors
    private val getCurrentState = ctx.getCurrentState
    private val updateUiState = ctx.updateUiState
    private val scope = ctx.scope
    private val ioDispatcher = ctx.ioDispatcher
    private val tabLoadingProgress = ctx.tabLoadingProgress
    private val dismissedExternalAppDomains = ctx.dismissedExternalAppDomains
    private val pendingExternalAppPrompts = ctx.pendingExternalAppPrompts
    private val timedOutExternalAppDomains = ctx.timedOutExternalAppDomains
    private val tabBottomThemeColors = ctx.tabBottomThemeColors
    private val tabFolderRepository = ctx.tabFolderRepository
    private val workspaceRepository = ctx.workspaceRepository
    private val recentlyClosedTabsByWorkspace = ctx.recentlyClosedTabsByWorkspace
    private val activeWorkspaceIdFlow = ctx.activeWorkspaceIdFlow
    private var cachedAllTabs: List<Tab>
        get() = ctx.cachedAllTabs
        set(value) {
            ctx.cachedAllTabs = value
        }
    private var cachedAllFolders: List<TabFolder>
        get() = ctx.cachedAllFolders
        set(value) {
            ctx.cachedAllFolders = value
        }

    fun switchWorkspace(targetWorkspaceId: String) {
        if (getCurrentState().activeWorkspaceId == targetWorkspaceId) return
        scope.launch(ioDispatcher) {
            tabOperationMutex.withLock {
                switchWorkspaceInternal(targetWorkspaceId)
            }
        }
    }

    private suspend fun switchWorkspaceInternal(targetWorkspaceId: String, preserveOverview: Boolean = false) {
        val allTabs = if (cachedAllTabs.isNotEmpty()) cachedAllTabs else tabRepository.getInitialTabs()
        val targetTabs = allTabs.filter { it.workspaceId == targetWorkspaceId }
        val allFolders = if (cachedAllFolders.isNotEmpty()) cachedAllFolders else (tabFolderRepository?.getAllFoldersSync() ?: emptyList())
        val targetFolders = allFolders.filter { it.workspaceId == targetWorkspaceId }

        activeWorkspaceIdFlow.value = targetWorkspaceId
        val targetRecentlyClosed = recentlyClosedTabsByWorkspace[targetWorkspaceId]

        val overlay = if (preserveOverview) OverlayType.WORKSPACES else null

        if (targetTabs.isEmpty()) {
            val newTab = tabRepository.createTab(url = "", title = "", workspaceId = targetWorkspaceId)
            tabRepository.setActiveTab(newTab.id)
            webViewPool?.onTabActivated(newTab.id, false)
            tabLoadingProgress[newTab.id] = 100
            val activeTab = newTab.copy(isActive = true)
            updateUiState { state ->
                state.copy(
                    activeWorkspaceId = targetWorkspaceId,
                    tabs = listOf(activeTab),
                    folders = targetFolders,
                    activeTabId = activeTab.id,
                    currentUrl = "",
                    pageTitle = "",
                    isLoading = false,
                    loadingProgress = 0f,
                    canGoBack = false,
                    canGoForward = false,
                    activeThemeColor = null,
                    activeBottomThemeColor = null,
                    activeOverlay = overlay ?: OverlayType.HOME,
                    activeScreen = ScreenType.NONE,
                    recentlyClosedTab = targetRecentlyClosed,
                    showUndoTabCloseSnackbar = targetRecentlyClosed != null,
                )
            }
        } else {
            val targetActive = targetTabs.find { it.isActive }
                ?: targetTabs.maxByOrNull { it.lastActiveTimestamp }
                ?: targetTabs.first()

            tabRepository.setActiveTab(targetActive.id)
            val updatedTargetTabs = targetTabs.map { t ->
                val c = tabThemeColors[t.id] ?: t.themeColor
                val bc = tabBottomThemeColors[t.id] ?: t.bottomThemeColor
                if (t.id == targetActive.id) {
                    t.copy(isActive = true, themeColor = c, bottomThemeColor = bc)
                } else {
                    t.copy(isActive = false, themeColor = c, bottomThemeColor = bc)
                }
            }
            // Activation reads the WebView; one main block also shows no frame with half the switch.
            withContext(Dispatchers.Main.immediate) {
                updateUiState { state ->
                    state.copy(
                        activeWorkspaceId = targetWorkspaceId,
                        activeTabId = targetActive.id,
                        tabs = updatedTargetTabs,
                        folders = targetFolders,
                        activeScreen = ScreenType.NONE,
                        recentlyClosedTab = targetRecentlyClosed,
                        showUndoTabCloseSnackbar = targetRecentlyClosed != null,
                    )
                }
                activation.activateTabInternal(
                    selected = targetActive,
                    keepOverlayIfTabGrid = false,
                )
                if (overlay != null) {
                    updateUiState { it.copy(activeOverlay = overlay) }
                }
            }
        }
    }

    fun createWorkspace(name: String, color: Int, webPrefs: WebPrefs = WebPrefs()) {
        scope.launch(ioDispatcher) {
            val currentWorkspaces = workspaceRepository?.getAllWorkspacesSync() ?: getCurrentState().workspaces
            val id = "ws_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}"
            val position = (currentWorkspaces.maxOfOrNull { it.position } ?: 0) + 1
            val workspace = Workspace(
                id = id,
                name = name.trim(),
                color = color,
                position = position,
                profileName = id,
                createdAt = System.currentTimeMillis(),
                webPrefs = webPrefs,
            )
            workspaceRepository?.insertWorkspace(workspace)
        }
    }

    fun updateWorkspace(workspace: Workspace) {
        scope.launch(ioDispatcher) {
            val previous = getCurrentState().workspaces.find { it.id == workspace.id }
            workspaceRepository?.updateWorkspace(workspace)
            if (previous != null && previous.webPrefs != workspace.webPrefs) followNewWebPrefs(previous.webPrefs, workspace)
        }
    }

    private suspend fun followNewWebPrefs(previous: WebPrefs, workspace: Workspace) {
        // The state first: an attach composed before the repository emits would undo the change.
        val previousWorkspace = workspace.copy(webPrefs = previous)
        updateUiState { state -> state.copy(workspaces = state.workspaces.map { if (it.id == workspace.id) workspace else it }) }
        val allTabs = cachedAllTabs.ifEmpty { tabRepository.getInitialTabs() }
        // Tabs with their own page override or JS/textZoom switch keep their value.
        val updates = LinkedHashMap<String, WebPrefs>()
        val incognitoTabIds = HashSet<String>()
        for (tab in allTabs) {
            if (tab.workspaceId != workspace.id) continue
            val before = webPrefsFor(tab, listOf(previousWorkspace), workspace.id)
            val after = webPrefsFor(tab, listOf(workspace), workspace.id)
            if (before != after) {
                updates[tab.id] = after
                if (tab.isIncognito) incognitoTabIds.add(tab.id)
            }
        }
        if (updates.isNotEmpty()) {
            webViewPool?.applyTabWebPrefs(updates, incognitoTabIds)
        }
    }

    /**
     * Updates one tab's switches: JavaScript and textZoom persist as tab overrides (null when equal
     * to workspace), while Desktop/Mobile page choice stays **in-memory only** in
     * [PageDesktopOverrides] so DB VERSION remains 22 and global `site_desktop_mode` rules are never
     * overwritten by a page toggle.
     */
    fun setTabWebPrefs(tabId: String, prefs: WebPrefs) {
        scope.launch(ioDispatcher) {
            tabOperationMutex.withLock {
                val tab = tabRepository.getTabById(tabId) ?: return@withLock
                val workspaces = getCurrentState().workspaces
                val workspacePrefs = workspaces.find { it.id == tab.workspaceId }?.webPrefs ?: WebPrefs()
                val liveGeckoUrl = com.jestk.browser.ai.AiBrowserBridge.geckoControllerFor(tabId)?.currentUrl?.value
                val liveUrl = (webViewPool?.getWebView(tabId) as? com.jestk.browser.engine.NestedWebView)?.desktopReloadTargetUrl()
                    ?: liveGeckoUrl?.takeIf { it.isNotBlank() && !it.equals("about:blank", ignoreCase = true) }
                    ?: tab.url
                val effectiveTab = if (liveUrl != tab.url && liveUrl.isNotBlank()) tab.copy(url = liveUrl) else tab
                val previousPrefs = webPrefsFor(effectiveTab, workspaces, tab.workspaceId)
                val javaScript = prefs.javaScript.takeIf { it != workspacePrefs.javaScript }
                val textZoom = prefs.textZoom.takeIf { it != workspacePrefs.textZoom }
                val isExempt = DesktopModeExemptions.isExempt(liveUrl)
                val requestedDesktop = if (isExempt) false else prefs.desktopUa
                val desktopChanged = requestedDesktop != previousPrefs.desktopUa
                if (desktopChanged && !isExempt) {
                    PageDesktopOverrides.set(tabId, liveUrl, requestedDesktop)
                }
                tabRepository.updateWebOverrides(tabId, javaScript, null, textZoom)
                fun List<Tab>.switched() =
                    map { if (it.id == tabId) it.copy(javaScriptOverride = javaScript, desktopUaOverride = null, textZoomOverride = textZoom) else it }
                cachedAllTabs = cachedAllTabs.switched()
                // The state first: an attach composed before the repository emits would undo the change.
                updateUiState { it.copy(tabs = it.tabs.switched(), allTabs = it.allTabs.switched()) }
                val resolvedPrefs = prefs.copy(desktopUa = requestedDesktop)
                val needsReload = resolvedPrefs.javaScript != previousPrefs.javaScript || desktopChanged
                val incognitoTabIds = if (tab.isIncognito) setOf(tabId) else emptySet()
                if (needsReload || webViewPool?.getWebView(tabId) != null) {
                    webViewPool?.applyTabWebPrefs(mapOf(tabId to resolvedPrefs), incognitoTabIds)
                }
                val geckoController = com.jestk.browser.ai.AiBrowserBridge.geckoControllerFor(tabId)
                if (geckoController != null && (desktopChanged || needsReload)) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        geckoController.setDesktopMode(requestedDesktop, reloadIfChanged = true)
                    }
                    if (needsReload && !desktopChanged) {
                        ctx.emitNavigation(com.jestk.browser.ui.viewmodel.NavigationCommand.ReloadTab(tabId))
                    }
                }
            }
        }
    }

    fun setDomainDesktopMode(domain: String, desktopMode: Boolean) {
        scope.launch(ioDispatcher) {
            com.jestk.browser.engine.SiteDesktopModeSync.setDomain(domain, desktopMode)
        }
    }

    fun deleteWorkspace(workspaceId: String) {
        scope.launch(ioDispatcher) {
            tabOperationMutex.withLock {
                val currentWorkspaces = workspaceRepository?.getAllWorkspacesSync() ?: getCurrentState().workspaces
                if (currentWorkspaces.size <= 1) return@withLock // Cannot delete the last workspace

                val wasActive = (getCurrentState().activeWorkspaceId == workspaceId)
                val nextWorkspace = currentWorkspaces.firstOrNull { it.id != workspaceId }

                if (wasActive && nextWorkspace != null) {
                    val wasInOverview = (getCurrentState().activeOverlay == OverlayType.WORKSPACES)
                    switchWorkspaceInternal(nextWorkspace.id, preserveOverview = wasInOverview)
                }

                // Close and clean up all tabs in the deleted workspace
                val allTabs = if (cachedAllTabs.isNotEmpty()) cachedAllTabs else tabRepository.getInitialTabs()
                val tabsToDelete = allTabs.filter { it.workspaceId == workspaceId }
                tabsToDelete.forEach { tab ->
                    tabThemeColors.remove(tab.id)
                    tabBottomThemeColors.remove(tab.id)
                    ctx.endTabLoad(tab.id)
                    tabLoadingProgress.remove(tab.id)
                    dismissedExternalAppDomains.remove(tab.id)
                    pendingExternalAppPrompts.remove(tab.id)
                    timedOutExternalAppDomains.remove(tab.id)
                    ctx.forgetTabSafetyState(tab.id)
                    PageDesktopOverrides.clear(tab.id)
                    WebViewStateStore.delete(tab.id)
                    SnapshotEngine.deleteTabSnapshot(tab.id)
                    FaviconManager.deleteTabFavicons(tab.id)
                    tabRepository.deleteTab(tab.id)
                }

                recentlyClosedTabsByWorkspace.remove(workspaceId)

                // Clean up folders in the deleted workspace
                val allFolders = if (cachedAllFolders.isNotEmpty()) cachedAllFolders else (tabFolderRepository?.getAllFoldersSync() ?: emptyList())
                allFolders.filter { it.workspaceId == workspaceId }.forEach { folder ->
                    tabFolderRepository?.deleteFolder(folder.id)
                }

                // Delete profile and workspace itself
                val wsToDelete = currentWorkspaces.find { it.id == workspaceId }
                val profileToDelete = wsToDelete?.profileName ?: workspaceId
                // WebView teardown and profile deletion are @UiThread; this coroutine runs on IO.
                webViewPool?.let { ProfileCleanup.deleteWorkspaceProfile(it, profileToDelete, tabsToDelete.map { tab -> tab.id }) }
                workspaceRepository?.deleteWorkspace(workspaceId)
            }
        }
    }

    fun moveTabToWorkspace(tabId: String, targetWorkspaceId: String) {
        scope.launch(ioDispatcher) {
            tabOperationMutex.withLock {
                val tab = tabRepository.getTabById(tabId) ?: return@withLock
                if (tab.workspaceId == targetWorkspaceId) return@withLock
                val sourceWorkspaceId = tab.workspaceId

                // Move tab in DB: update workspaceId and clear folderId
                tabRepository.updateWorkspaceId(id = tabId, workspaceId = targetWorkspaceId, folderId = null)

                // Prune folder in source workspace if needed
                tab.folderId?.let { oldFolderId ->
                    ctx.checkAndPruneEmptyFolder(oldFolderId, getCurrentState().tabs.filter { it.id != tabId })
                }

                // One main block: no frame may see the moved tab still active without its WebView
                // and create it again.
                val replacement = withContext(Dispatchers.Main.immediate) {
                    webViewPool?.removeWebView(tabId)
                    leaveMovedTab(tabId, sourceWorkspaceId)
                }
                if (replacement != null) {
                    // A Home tab made for an emptied list is not stored yet.
                    if (tabRepository.getTabById(replacement.id) == null) {
                        tabRepository.createTab(url = "", title = "", id = replacement.id, workspaceId = sourceWorkspaceId)
                    }
                    // A pick or close made since the main block is queued behind this lock.
                    tabRepository.setActiveTab(replacement.id)
                }
            }
        }
    }

    /**
     * Takes a moved tab off the shown list and returns the tab that became active instead, if any.
     * Reads the state at this moment: the user may have picked or closed a tab while the database
     * was being written.
     */
    @MainThread
    private fun leaveMovedTab(tabId: String, sourceWorkspaceId: String): Tab? {
        val state = getCurrentState()
        if (state.activeWorkspaceId != sourceWorkspaceId) return null
        if (state.activeTabId != tabId) {
            updateUiState { it.copy(tabs = it.tabs.filterNot { tab -> tab.id == tabId }) }
            return null
        }
        val others = state.tabs.filter { it.id != tabId }
        if (others.isNotEmpty()) {
            val movedIndex = state.tabs.indexOfFirst { it.id == tabId }
            val next = if (movedIndex > 0) state.tabs[movedIndex - 1] else others.first()
            activation.activateTabInternal(selected = next, removedTabId = tabId, keepOverlayIfTabGrid = true)
            return next
        }
        val home = Tab(
            id = UUID.randomUUID().toString(),
            url = "",
            title = "",
            lastActiveTimestamp = System.currentTimeMillis(),
            isActive = true,
            workspaceId = sourceWorkspaceId,
        )
        webViewPool?.onTabActivated(home.id, false)
        tabLoadingProgress[home.id] = 100
        updateUiState {
            it.copy(
                tabs = listOf(home),
                activeTabId = home.id,
                currentUrl = "",
                pageTitle = "",
                isLoading = false,
                loadingProgress = 0f,
                activeThemeColor = null,
                activeBottomThemeColor = null,
                activeOverlay = OverlayType.HOME,
            )
        }
        return home
    }
}
