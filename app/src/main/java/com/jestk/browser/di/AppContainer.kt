package com.jestk.browser.di

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jestk.browser.data.backup.BackupRepositoryImpl
import com.jestk.browser.data.local.AppDatabase
import com.jestk.browser.data.repository.DownloadRepositoryImpl
import com.jestk.browser.data.repository.ExtensionRepositoryImpl
import com.jestk.browser.data.repository.FavoriteRepositoryImpl
import com.jestk.browser.data.repository.HistoryRepositoryImpl
import com.jestk.browser.data.repository.IncognitoAwareTabRepository
import com.jestk.browser.data.repository.SearchEngineRepositoryImpl
import com.jestk.browser.data.repository.SettingsBlockedRequestStats
import com.jestk.browser.data.repository.SettingsRepositoryImpl
import com.jestk.browser.data.repository.SharedPrefsDomainGroupDismissalStore
import com.jestk.browser.data.repository.SharedPrefsSitePermissionStore
import com.jestk.browser.data.repository.SiteAllowlistRepositoryImpl
import com.jestk.browser.data.repository.SiteZoomRepositoryImpl
import com.jestk.browser.data.repository.UserScriptRepositoryImpl
import com.jestk.browser.data.repository.TabFolderRepositoryImpl
import com.jestk.browser.data.repository.TabRepositoryImpl
import com.jestk.browser.data.repository.WorkspaceRepositoryImpl
import com.jestk.browser.domain.repository.DownloadRepository
import com.jestk.browser.domain.repository.ExtensionRepository
import com.jestk.browser.domain.repository.FavoriteRepository
import com.jestk.browser.domain.repository.HistoryRepository
import com.jestk.browser.domain.repository.SearchEngineRepository
import com.jestk.browser.domain.repository.SettingsRepository
import com.jestk.browser.domain.repository.SiteAllowlistRepository
import com.jestk.browser.domain.repository.SiteZoomRepository
import com.jestk.browser.engine.adblock.FilterListControls
import com.jestk.browser.domain.repository.TabFolderRepository
import com.jestk.browser.domain.repository.TabRepository
import com.jestk.browser.domain.repository.UserScriptRepository
import com.jestk.browser.domain.repository.WorkspaceRepository
import com.jestk.browser.engine.AdBlockerEngine
import com.jestk.browser.engine.FaviconManager
import com.jestk.browser.engine.SnapshotEngine
import com.jestk.browser.engine.WebViewPool
import com.jestk.browser.engine.core.BrowserEnginePool
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.ExtensionManager
import com.jestk.browser.engine.download.DownloadLocations
import com.jestk.browser.engine.download.HoriDownloadManager
import com.jestk.browser.engine.gecko.GeckoRuntimeHolder
import com.jestk.browser.engine.gecko.GeckoSessionPool
import com.jestk.browser.engine.gecko.extensions.GeckoExtensionInstallCoordinator
import com.jestk.browser.engine.gecko.extensions.GeckoExtensionManager
import com.jestk.browser.engine.webview.WebViewEnginePool
import com.jestk.browser.ui.screens.BrowserEnginePreferenceStore
import com.jestk.browser.ui.viewmodel.BrowserViewModel
import kotlinx.coroutines.launch

interface AppContainer {
    val database: AppDatabase
    val tabRepository: TabRepository
    val tabFolderRepository: TabFolderRepository
    val workspaceRepository: WorkspaceRepository
    val siteAllowlistRepository: SiteAllowlistRepository
    val siteDesktopModeRepository: com.jestk.browser.domain.repository.SiteDesktopModeRepository
    val siteZoomRepository: SiteZoomRepository
    val userScriptRepository: UserScriptRepository
    val extensionRepository: ExtensionRepository
    val extensionManager: ExtensionManager
    val extensionInstallCoordinator: GeckoExtensionInstallCoordinator
    val historyRepository: HistoryRepository
    val favoriteRepository: FavoriteRepository
    val settingsRepository: SettingsRepository
    val downloadRepository: DownloadRepository
    val downloadManager: HoriDownloadManager
    val searchEngineRepository: SearchEngineRepository
    val webViewPool: WebViewPool
    val geckoSessionPool: GeckoSessionPool
    val browserEnginePool: BrowserEnginePool
    val viewModelFactory: ViewModelProvider.Factory

    /**
     * Releases the resources owned by the container: the pooled WebViews are destroyed and the
     * background scopes of the engine singletons are cancelled.
     *
     * The call is idempotent and safe: every engine recreates its scope lazily, so the app keeps
     * working if the container is used again after a shutdown.
     */
    fun shutdown()
}

class DefaultAppContainer(
    private val context: Context,
) : AppContainer {
    init {
        SnapshotEngine.init(context.applicationContext)
        FaviconManager.init(context.applicationContext)
    }

    override val database: AppDatabase by lazy {
        AppDatabase.getInstance(context)
    }

    override val downloadRepository: DownloadRepository by lazy {
        DownloadRepositoryImpl(database.downloadDao(), deleteFileAt = { DownloadLocations.delete(context, it) })
    }

    override val downloadManager: HoriDownloadManager by lazy {
        HoriDownloadManager.getInstance(context, downloadRepository)
    }

    private val webViewPoolDelegate =
        lazy {
            WebViewPool(context.applicationContext, downloadRepository, downloadManager)
        }

    override val webViewPool: WebViewPool by webViewPoolDelegate

    private val geckoZoomScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO,
    )

    private val geckoSessionPoolDelegate =
        lazy {
            GeckoSessionPool(context.applicationContext).apply {
                val pool = this
                onZoomChanged = { tabId, percent ->
                    geckoZoomScope.launch {
                        runCatching {
                            val controller = pool.getGeckoController(tabId)
                            val expectedHost = controller?.currentUrl?.value
                                ?.let { com.jestk.browser.domain.model.SiteZoomPolicy.normalizeHost(it) }
                                .orEmpty()
                            val payload = org.json.JSONObject().put("percent", percent)
                            if (expectedHost.isNotEmpty()) payload.put("expectedHost", expectedHost)
                            val res = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                                tabId = tabId,
                                action = "set_zoom",
                                payload = payload,
                            )
                            if (res.isSuccess) {
                                controller?.markZoomApplied(percent)
                            }
                        }
                    }
                }
            }
        }

    override val geckoSessionPool: GeckoSessionPool by geckoSessionPoolDelegate

    override val browserEnginePool: BrowserEnginePool by lazy {
        if (BrowserEnginePreferenceStore.load(context) == BrowserEngineType.GECKOVIEW) {
            geckoSessionPool
        } else {
            WebViewEnginePool(webViewPool)
        }
    }

    override val tabRepository: TabRepository by lazy {
        IncognitoAwareTabRepository(TabRepositoryImpl(database.tabDao()))
    }

    override val tabFolderRepository: TabFolderRepository by lazy {
        TabFolderRepositoryImpl(database.tabFolderDao())
    }

    override val workspaceRepository: WorkspaceRepository by lazy {
        WorkspaceRepositoryImpl(database.workspaceDao())
    }

    override val siteAllowlistRepository: SiteAllowlistRepository by lazy {
        SiteAllowlistRepositoryImpl(database.siteAllowlistDao())
    }

    override val siteDesktopModeRepository: com.jestk.browser.domain.repository.SiteDesktopModeRepository by lazy {
        com.jestk.browser.data.repository.SiteDesktopModeRepositoryImpl(database.siteDesktopModeDao())
    }

    override val siteZoomRepository: SiteZoomRepository by lazy {
        SiteZoomRepositoryImpl(database.siteZoomDao())
    }

    override val userScriptRepository: UserScriptRepository by lazy {
        UserScriptRepositoryImpl(database.userScriptDao())
    }

    override val extensionRepository: ExtensionRepository by lazy {
        ExtensionRepositoryImpl(database.installedExtensionDao())
    }

    override val extensionManager: ExtensionManager by lazy {
        GeckoExtensionManager(
            repository = extensionRepository,
            controllerProvider = { GeckoRuntimeHolder.getOrCreate(context).webExtensionController },
            iconCacheDir = java.io.File(context.filesDir, "ext_icons"),
        )
    }

    override val extensionInstallCoordinator: GeckoExtensionInstallCoordinator by lazy {
        GeckoExtensionInstallCoordinator(
            extensionManager = extensionManager as GeckoExtensionManager,
        )
    }

    override val historyRepository: HistoryRepository by lazy {
        HistoryRepositoryImpl(database.historyDao())
    }

    override val favoriteRepository: FavoriteRepository by lazy {
        FavoriteRepositoryImpl(database.favoriteDao())
    }

    override val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(database.settingDao()).also {
            AdBlockerEngine.setBlockedRequestStats(SettingsBlockedRequestStats(it))
        }
    }

    override val searchEngineRepository: SearchEngineRepository by lazy {
        SearchEngineRepositoryImpl(database.searchEngineDao(), context = context.applicationContext)
    }

    private val contentBlockingControls by lazy { FilterListControls.create(context) }

    private val backupRepository by lazy {
        BackupRepositoryImpl(context.applicationContext.contentResolver, database, contentBlockingControls)
    }

    override val viewModelFactory: ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                BrowserViewModel(
                    tabRepository = tabRepository,
                    tabFolderRepository = tabFolderRepository,
                    workspaceRepository = workspaceRepository,
                    siteAllowlistRepository = siteAllowlistRepository,
                    userScriptRepository = userScriptRepository,
                    contentBlockingControls = contentBlockingControls,
                    backupRepository = backupRepository,
                    sitePermissionStore = SharedPrefsSitePermissionStore(context),
                    domainGroupDismissalStore = SharedPrefsDomainGroupDismissalStore(context),
                    historyRepository = historyRepository,
                    favoriteRepository = favoriteRepository,
                    settingsRepository = settingsRepository,
                    downloadRepository = downloadRepository,
                    downloadManager = downloadManager,
                    searchEngineRepository = searchEngineRepository,
                    webViewPool = webViewPool,
                )
            }
        }

    override fun shutdown() {
        // The pools are created lazily: only tear them down when actually instantiated.
        if (webViewPoolDelegate.isInitialized()) {
            webViewPoolDelegate.value.shutdown()
        }
        if (geckoSessionPoolDelegate.isInitialized()) {
            geckoSessionPoolDelegate.value.saveAllStates()
            geckoSessionPoolDelegate.value.clearAll()
        }
        SnapshotEngine.shutdown()
        FaviconManager.shutdown()
        AdBlockerEngine.shutdown()
    }
}
