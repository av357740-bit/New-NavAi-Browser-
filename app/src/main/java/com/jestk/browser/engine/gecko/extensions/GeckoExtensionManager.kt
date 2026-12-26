package com.jestk.browser.engine.gecko.extensions

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.jestk.browser.domain.model.BrowserExtension
import com.jestk.browser.domain.repository.ExtensionRepository
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.core.ExtensionActionState
import com.jestk.browser.engine.core.ExtensionInstallError
import com.jestk.browser.engine.core.ExtensionInstallResult
import com.jestk.browser.engine.core.ExtensionManager
import com.jestk.browser.engine.core.ExtensionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.Image as GeckoImage
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * GeckoView 153 implementation of [ExtensionManager].
 *
 * Keeps live [WebExtension] objects mapped by ID, persists metadata into Room via
 * [ExtensionRepository], caches genuine decoded extension icons, tracks toolbar/page action badges,
 * and exposes all 11 GeckoView install failure reasons (Q9). Lazily resolves
 * [WebExtensionController] so app cold start stays fast (Q4).
 */
/** Holds the active live `GeckoSession` rendering a WebExtension popup inside the bottom sheet. */
data class GeckoPopupSessionState(
    val extensionId: String,
    val session: GeckoSession,
)

class GeckoExtensionManager(
    private val repository: ExtensionRepository,
    private val controllerProvider: () -> WebExtensionController,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val onOpenPopupRequested: (extensionId: String, tabId: String) -> Unit = { _, _ -> },
    private val onOpenOptionsRequested: (extensionId: String) -> Unit = {},
    private val iconCacheDir: File? = null,
) : ExtensionManager {

    private val _extensions = MutableStateFlow<List<BrowserExtensionSummary>>(emptyList())
    override val extensions: StateFlow<List<BrowserExtensionSummary>> = _extensions.asStateFlow()

    private val _icons = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    /** Decoded extension icons keyed by extension ID (loaded from GeckoView or disk cache). */
    val icons: StateFlow<Map<String, Bitmap>> = _icons.asStateFlow()

    private val _activePopupSession = MutableStateFlow<GeckoPopupSessionState?>(null)
    /** Currently opened live WebExtension popup session (if any). */
    val activePopupSession: StateFlow<GeckoPopupSessionState?> = _activePopupSession.asStateFlow()

    private val liveExtensions = ConcurrentHashMap<String, WebExtension>()
    private val liveActions = ConcurrentHashMap<String, WebExtension.Action>()
    private val actionStates = ConcurrentHashMap<String, ExtensionActionState>()
    @Volatile
    private var popupSessionFactory: (() -> GeckoSession?)? = null

    /** Loads persisted rows and cached icons immediately before Gecko finishes warming up. */
    suspend fun loadCachedFromRepository() {
        val records = repository.getAll()
        publishSummaries(records)
        loadCachedIconsFromDisk(records.map { it.id })
    }

    /** Synchronizes the live GeckoView extension list with Room and attaches badge delegates. */
    suspend fun syncFromRuntime(): List<BrowserExtensionSummary> {
        val controller = runCatching { controllerProvider() }.getOrNull() ?: run {
            val cached = repository.getAll()
            publishSummaries(cached)
            loadCachedIconsFromDisk(cached.map { it.id })
            return _extensions.value
        }
        val installed = controller.list().awaitResult().getOrNull().orEmpty()
        val builtInId = com.jestk.browser.engine.gecko.ai.NavAiBridgeSecurity.BUILT_IN_EXTENSION_ID
        val prevBuiltIn = liveExtensions[builtInId]
        liveExtensions.clear()
        if (prevBuiltIn != null) liveExtensions[builtInId] = prevBuiltIn
        val now = clockMs()
        for (ext in installed) {
            liveExtensions[ext.id] = ext
            if (ext.id == builtInId) continue
            attachActionDelegate(ext)
            fetchAndCacheIcon(ext.id, ext.metaData?.icon)
            val existing = repository.getById(ext.id)
            val record = toDomainRecord(
                ext = ext,
                source = existing?.source ?: GeckoExtensionErrorMapper.classifySource(ext.location),
                installUri = existing?.installUri ?: ext.location,
                pinnedToMenu = existing?.pinnedToMenu ?: false,
                installedAt = existing?.installedAt ?: now,
                updatedAt = now,
            )
            repository.upsert(record)
        }
        publishSummaries(repository.getAll())
        return _extensions.value
    }

    override suspend fun installFromUrl(url: String): ExtensionInstallResult {
        if (!GeckoExtensionErrorMapper.isAllowedRemoteInstallUrl(url)) {
            return ExtensionInstallResult.Failure(
                reason = ExtensionInstallError.SIGNATURE_INVALID,
                detail = "Only HTTPS extension URLs are allowed.",
            )
        }
        return installInternal(
            uri = url.trim(),
            method = WebExtensionController.INSTALLATION_METHOD_MANAGER,
            source = GeckoExtensionErrorMapper.classifySource(url),
        )
    }

    override suspend fun installFromFile(pathOrUri: String): ExtensionInstallResult {
        if (!GeckoExtensionErrorMapper.isAllowedLocalFileUri(pathOrUri)) {
            return ExtensionInstallResult.Failure(
                reason = ExtensionInstallError.STORAGE_ERROR,
                detail = "Expected a file:// or content:// URI.",
            )
        }
        return installInternal(
            uri = pathOrUri.trim(),
            method = WebExtensionController.INSTALLATION_METHOD_FROM_FILE,
            source = ExtensionSource.LOCAL_FILE,
        )
    }

    /** Installs or verifies a bundled built-in extension (used for `navai-bridge` in Phase 7). */
    suspend fun ensureBuiltIn(uri: String, extensionId: String): ExtensionInstallResult {
        val controller = runCatching { controllerProvider() }.getOrElse {
            return GeckoExtensionErrorMapper.fromThrowable(it)
        }
        val result = controller.ensureBuiltIn(uri, extensionId).awaitResult()
        val ext = result.getOrElse { return GeckoExtensionErrorMapper.fromThrowable(it) }
        return persistAndPublish(ext, ExtensionSource.BUILTIN, uri)
    }

    override suspend fun setEnabled(extensionId: String, enabled: Boolean): Boolean {
        val ext = liveExtensions[extensionId]
        if (ext != null) {
            val controller = runCatching { controllerProvider() }.getOrNull() ?: return false
            val call = if (enabled) {
                controller.enable(ext, WebExtensionController.EnableSource.USER)
            } else {
                controller.disable(ext, WebExtensionController.EnableSource.USER)
            }
            val updated = call.awaitResult().getOrNull() ?: return false
            liveExtensions[extensionId] = updated
        } else if (repository.getById(extensionId) == null) {
            return false
        }
        repository.setEnabled(extensionId, enabled, clockMs())
        publishSummaries(repository.getAll())
        return true
    }

    override suspend fun setAllowedInPrivateBrowsing(extensionId: String, allowed: Boolean): Boolean {
        val ext = liveExtensions[extensionId]
        if (ext != null) {
            val controller = runCatching { controllerProvider() }.getOrNull() ?: return false
            val updated = controller.setAllowedInPrivateBrowsing(ext, allowed).awaitResult().getOrNull()
                ?: return false
            liveExtensions[extensionId] = updated
        } else if (repository.getById(extensionId) == null) {
            return false
        }
        repository.setAllowedInPrivateBrowsing(extensionId, allowed, clockMs())
        publishSummaries(repository.getAll())
        return true
    }

    /** Pins or unpins an extension inside the quick Page Actions / extensions menu. */
    suspend fun setPinnedToMenu(extensionId: String, pinned: Boolean): Boolean {
        if (repository.getById(extensionId) == null) return false
        repository.setPinnedToMenu(extensionId, pinned, clockMs())
        publishSummaries(repository.getAll())
        return true
    }

    override suspend fun uninstall(extensionId: String): Boolean {
        val record = repository.getById(extensionId)
        val ext = liveExtensions[extensionId]
        if (record?.isBuiltIn == true || ext?.isBuiltIn == true) {
            return false
        }
        if (ext != null) {
            val controller = runCatching { controllerProvider() }.getOrNull() ?: return false
            if (controller.uninstall(ext).awaitVoid().isFailure) return false
            liveExtensions.remove(extensionId)
        } else if (record == null) {
            return false
        }
        actionStates.remove(extensionId)
        removeCachedIcon(extensionId)
        repository.deleteById(extensionId)
        publishSummaries(repository.getAll())
        return true
    }

    override suspend fun checkForUpdate(extensionId: String): ExtensionInstallResult {
        val ext = liveExtensions[extensionId]
            ?: return ExtensionInstallResult.Failure(
                reason = ExtensionInstallError.DOWNLOAD_ERROR,
                detail = "Extension is not loaded: $extensionId",
            )
        val controller = runCatching { controllerProvider() }.getOrElse {
            return GeckoExtensionErrorMapper.fromThrowable(it)
        }
        val updated = controller.update(ext).awaitResult().getOrElse {
            return GeckoExtensionErrorMapper.fromThrowable(it)
        }
        val existing = repository.getById(extensionId)
        return persistAndPublish(
            ext = updated,
            source = existing?.source ?: GeckoExtensionErrorMapper.classifySource(updated.location),
            installUri = existing?.installUri ?: updated.location,
            pinnedToMenu = existing?.pinnedToMenu ?: false,
        )
    }

    override fun openPopup(extensionId: String, tabId: String) {
        onOpenPopupRequested(extensionId, tabId)
    }

    override fun openOptions(extensionId: String) {
        onOpenOptionsRequested(extensionId)
    }

    /** Updates live toolbar badge state reported by a WebExtension `ActionDelegate`. */
    internal suspend fun updateActionState(extensionId: String, action: ExtensionActionState) {
        actionStates[extensionId] = action
        publishSummaries(repository.getAll())
    }

    /** Returns the live [WebExtension] handle if loaded (used by popup/bridge wiring in PR #12/16). */
    fun getLiveExtension(extensionId: String): WebExtension? = liveExtensions[extensionId]

    /** Returns the extension's declared `options_page` URL if loaded, else null. */
    fun resolveOptionsUrl(extensionId: String): String? =
        liveExtensions[extensionId]?.metaData?.optionsPageUrl?.trim()?.takeIf { it.isNotEmpty() }

    private suspend fun installInternal(
        uri: String,
        method: String,
        source: ExtensionSource,
    ): ExtensionInstallResult {
        val controller = runCatching { controllerProvider() }.getOrElse {
            return GeckoExtensionErrorMapper.fromThrowable(it)
        }
        val installed = controller.install(uri, method).awaitResult().getOrElse {
            return GeckoExtensionErrorMapper.fromThrowable(it)
        }
        return persistAndPublish(installed, source, uri)
    }

    private suspend fun persistAndPublish(
        ext: WebExtension,
        source: ExtensionSource,
        installUri: String,
        pinnedToMenu: Boolean = false,
    ): ExtensionInstallResult.Success {
        val now = clockMs()
        liveExtensions[ext.id] = ext
        attachActionDelegate(ext)
        fetchAndCacheIcon(ext.id, ext.metaData?.icon)
        val existing = repository.getById(ext.id)
        val record = toDomainRecord(
            ext = ext,
            source = source,
            installUri = installUri,
            pinnedToMenu = existing?.pinnedToMenu ?: pinnedToMenu,
            installedAt = existing?.installedAt ?: now,
            updatedAt = now,
        )
        repository.upsert(record)
        publishSummaries(repository.getAll())
        return ExtensionInstallResult.Success(record.toSummary().copy(action = actionStates[ext.id]))
    }

    /** Triggers an extension's live `browser_action`/`page_action` popup if loaded. */
    fun triggerPopup(extensionId: String, sessionFactory: () -> GeckoSession?): Boolean {
        val action = liveActions[extensionId] ?: return false
        clearActivePopup()
        popupSessionFactory = sessionFactory
        return runCatching { action.click(); true }.getOrDefault(false)
    }

    /** Closes and releases the active extension popup `GeckoSession` safely. */
    fun clearActivePopup(extensionId: String? = null) {
        val current = _activePopupSession.value ?: return
        if (extensionId != null && current.extensionId != extensionId) return
        _activePopupSession.value = null
        runCatching { current.session.close() }
    }

    private fun attachActionDelegate(ext: WebExtension) {
        ext.setActionDelegate(
            object : WebExtension.ActionDelegate {
                override fun onBrowserAction(
                    extension: WebExtension,
                    session: GeckoSession?,
                    action: WebExtension.Action,
                ) = recordAction(extension, action)

                override fun onPageAction(
                    extension: WebExtension,
                    session: GeckoSession?,
                    action: WebExtension.Action,
                ) = recordAction(extension, action)

                override fun onOpenPopup(
                    extension: WebExtension,
                    action: WebExtension.Action,
                ): GeckoResult<GeckoSession>? = openPopupFor(extension)

                override fun onTogglePopup(
                    extension: WebExtension,
                    action: WebExtension.Action,
                ): GeckoResult<GeckoSession>? = openPopupFor(extension)
            },
        )
    }

    private fun recordAction(extension: WebExtension, action: WebExtension.Action) {
        liveActions[extension.id] = action
        val state = ExtensionActionState(
            title = action.title,
            badgeText = action.badgeText,
            badgeBackgroundColorArgb = action.badgeBackgroundColor,
            enabled = action.enabled ?: true,
        )
        actionStates[extension.id] = state
        _extensions.value = _extensions.value.map { summary ->
            if (summary.id == extension.id) summary.copy(action = state) else summary
        }
        action.icon?.let { icon ->
            icon.getBitmap(ICON_SIZE_PX).accept(
                { bitmap ->
                    if (bitmap != null) storeIconBitmap(extension.id, bitmap)
                },
                {},
            )
        }
    }

    private fun openPopupFor(extension: WebExtension): GeckoResult<GeckoSession>? {
        val factory = popupSessionFactory ?: return null
        val session = runCatching { factory() }.getOrNull() ?: return null
        _activePopupSession.value = GeckoPopupSessionState(extension.id, session)
        return GeckoResult.fromValue(session)
    }

    private suspend fun fetchAndCacheIcon(extensionId: String, icon: GeckoImage?) {
        if (icon == null) return
        val bitmap = icon.getBitmap(ICON_SIZE_PX).awaitResult().getOrNull() ?: return
        storeIconBitmap(extensionId, bitmap)
    }

    private fun storeIconBitmap(extensionId: String, bitmap: Bitmap) {
        _icons.value = _icons.value + (extensionId to bitmap)
        val dir = iconCacheDir ?: return
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            iconFileFor(dir, extensionId).outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }

    private suspend fun loadCachedIconsFromDisk(extensionIds: List<String>) {
        val dir = iconCacheDir ?: return
        if (!dir.exists()) return
        val loaded = withContext(Dispatchers.IO) {
            buildMap<String, Bitmap> {
                for (id in extensionIds) {
                    if (_icons.value.containsKey(id)) continue
                    val file = iconFileFor(dir, id)
                    if (!file.isFile) continue
                    val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                    if (bitmap != null) put(id, bitmap)
                }
            }
        }
        if (loaded.isNotEmpty()) {
            _icons.value = _icons.value + loaded
        }
    }

    private fun removeCachedIcon(extensionId: String) {
        _icons.value = _icons.value - extensionId
        val dir = iconCacheDir ?: return
        runCatching { iconFileFor(dir, extensionId).delete() }
    }

    private fun iconFileFor(dir: File, extensionId: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(extensionId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(dir, "$hash.png")
    }

    private fun toDomainRecord(
        ext: WebExtension,
        source: ExtensionSource,
        installUri: String,
        pinnedToMenu: Boolean,
        installedAt: Long,
        updatedAt: Long,
    ): BrowserExtension = BrowserExtension(
        id = ext.id,
        name = ext.metaData?.name?.takeIf { it.isNotBlank() } ?: ext.id,
        version = ext.metaData?.version?.takeIf { it.isNotBlank() } ?: "0.0",
        source = source,
        installUri = installUri,
        enabled = ext.metaData?.enabled ?: true,
        allowPrivateBrowsing = ext.metaData?.allowedInPrivateBrowsing ?: false,
        pinnedToMenu = pinnedToMenu,
        isBuiltIn = ext.isBuiltIn,
        description = ext.metaData?.description.orEmpty(),
        homepageUrl = ext.metaData?.homepageUrl,
        installedAt = installedAt,
        updatedAt = updatedAt,
    )

    private fun publishSummaries(records: List<BrowserExtension>) {
        val all = records.map { record ->
            record.toSummary().copy(action = actionStates[record.id])
        }
        _extensions.value = all
        com.jestk.browser.engine.gecko.GeckoAdBlockerSync.updateExtensions(
            all.filterNot { it.id == com.jestk.browser.engine.gecko.ai.NavAiBridgeSecurity.BUILT_IN_EXTENSION_ID },
        )
    }

    private companion object {
        const val ICON_SIZE_PX = 96
    }
}

private suspend fun <T> GeckoResult<T>.awaitResult(): Result<T> =
    suspendCancellableCoroutine { cont ->
        accept(
            { value ->
                if (cont.isActive) {
                    if (value != null) cont.resume(Result.success(value))
                    else cont.resume(Result.failure(IllegalStateException("Null GeckoResult value")))
                }
            },
            { error ->
                if (cont.isActive) {
                    cont.resume(Result.failure(error ?: IllegalStateException("Unknown GeckoResult error")))
                }
            },
        )
    }

private suspend fun GeckoResult<Void>.awaitVoid(): Result<Unit> =
    suspendCancellableCoroutine { cont ->
        accept(
            { if (cont.isActive) cont.resume(Result.success(Unit)) },
            { error ->
                if (cont.isActive) {
                    cont.resume(Result.failure(error ?: IllegalStateException("Unknown GeckoResult error")))
                }
            },
        )
    }
