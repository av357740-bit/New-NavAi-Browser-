package com.jestk.browser.engine.gecko.extensions

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.util.concurrent.atomic.AtomicBoolean

/** Immutable UI snapshot for an in-browser `.xpi` extension install confirmation prompt. */
data class PendingExtensionInstallPrompt(
    val extensionId: String,
    val name: String,
    val version: String,
    val permissions: List<String>,
    val origins: List<String>,
    private val onResolve: (granted: Boolean, allowPrivate: Boolean) -> Unit,
) {
    /** Completes the prompt once with the user's explicit decision. */
    fun respond(granted: Boolean, allowPrivate: Boolean = false) {
        onResolve(granted, allowPrivate)
    }

    companion object {
        /** Formats permissions + host origins into a deduplicated, user-readable list. */
        fun combineRequestedAccess(
            permissions: Array<out String>?,
            origins: Array<out String>?,
        ): List<String> = buildList {
            permissions?.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty()) add(clean)
            }
            origins?.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty()) add(clean)
            }
        }.distinct()
    }
}

/**
 * Coordinates GeckoView 153 `WebExtensionController` delegates so installing `.xpi` extensions
 * directly from `addons.mozilla.org` inside a live GeckoView tab prompts the user explicitly,
 * keeps Room state synchronized, and routes extension-created tabs back into the browser UI.
 */
class GeckoExtensionInstallCoordinator(
    private val extensionManager: GeckoExtensionManager,
    private val onOpenTabRequested: (url: String) -> Unit = {},
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    private val installedOnController = AtomicBoolean(false)

    private val _pendingPrompt = MutableStateFlow<PendingExtensionInstallPrompt?>(null)
    val pendingPrompt: StateFlow<PendingExtensionInstallPrompt?> = _pendingPrompt.asStateFlow()

    /** Attaches prompt and add-on manager delegates once onto [controller]. */
    fun attachTo(controller: WebExtensionController) {
        if (!installedOnController.compareAndSet(false, true)) return

        controller.setPromptDelegate(
            object : WebExtensionController.PromptDelegate {
                override fun onInstallPromptRequest(
                    extension: WebExtension,
                    permissions: Array<out String>,
                    origins: Array<out String>,
                    dataCollectionPermissions: Array<out String>,
                ): GeckoResult<WebExtension.PermissionPromptResponse> {
                    val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                    val displayName = extension.metaData?.name?.takeIf { it.isNotBlank() } ?: extension.id
                    val version = extension.metaData?.version?.takeIf { it.isNotBlank() } ?: "1.0"
                    val prompt = PendingExtensionInstallPrompt(
                        extensionId = extension.id,
                        name = displayName,
                        version = version,
                        permissions = PendingExtensionInstallPrompt.combineRequestedAccess(
                            permissions = permissions,
                            origins = dataCollectionPermissions,
                        ),
                        origins = PendingExtensionInstallPrompt.combineRequestedAccess(
                            permissions = null,
                            origins = origins,
                        ),
                        onResolve = { granted, allowPrivate ->
                            _pendingPrompt.value = null
                            result.complete(
                                WebExtension.PermissionPromptResponse(
                                    granted,
                                    granted && allowPrivate,
                                    false,
                                ),
                            )
                        },
                    )
                    _pendingPrompt.value = prompt
                    return result
                }

                override fun onUpdatePrompt(
                    extension: WebExtension,
                    newPermissions: Array<out String>,
                    newOrigins: Array<out String>,
                    newDataCollectionPermissions: Array<out String>,
                ): GeckoResult<AllowOrDeny> =
                    // Require explicit review only when new permissions are requested.
                    if (newPermissions.isEmpty() && newOrigins.isEmpty()) {
                        GeckoResult.fromValue(AllowOrDeny.ALLOW)
                    } else {
                        GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
            },
        )

        controller.setAddonManagerDelegate(
            object : WebExtensionController.AddonManagerDelegate {
                override fun onInstalled(extension: WebExtension) {
                    attachTabDelegate(extension)
                    syncAsync()
                }

                override fun onReady(extension: WebExtension) {
                    attachTabDelegate(extension)
                }

                override fun onEnabled(extension: WebExtension) {
                    syncAsync()
                }

                override fun onDisabled(extension: WebExtension) {
                    syncAsync()
                }

                override fun onUninstalled(extension: WebExtension) {
                    syncAsync()
                }
            },
        )
    }

    @Volatile
    private var tabOpener: ((String) -> Unit)? = onOpenTabRequested

    /** Updates the active UI callback for extension-opened tabs without retaining old Activities. */
    fun setTabOpener(opener: ((String) -> Unit)?) {
        tabOpener = opener
    }

    /** Attaches a tab delegate so extension options pages and `tabs.create` open real tabs. */
    fun attachTabDelegate(extension: WebExtension) {
        extension.setTabDelegate(
            object : WebExtension.TabDelegate {
                override fun onNewTab(
                    source: WebExtension,
                    createDetails: WebExtension.CreateTabDetails,
                ): GeckoResult<GeckoSession>? {
                    val target = createDetails.url?.trim().orEmpty()
                    if (target.isNotEmpty()) {
                        tabOpener?.invoke(target)
                    }
                    return null
                }

                override fun onOpenOptionsPage(source: WebExtension) {
                    val optionsUrl = source.metaData?.optionsPageUrl?.trim().orEmpty()
                    if (optionsUrl.isNotEmpty()) {
                        tabOpener?.invoke(optionsUrl)
                    }
                }
            },
        )
    }

    /** Dismisses any active prompt safely by denying installation. */
    fun dismissPendingAsDenied() {
        _pendingPrompt.value?.respond(granted = false, allowPrivate = false)
        _pendingPrompt.value = null
    }

    /** Dispatches a tab/options URL open request through the currently attached opener. */
    fun resolveTabOpener(url: String) {
        if (url.isNotBlank()) tabOpener?.invoke(url)
    }

    private fun syncAsync() {
        scope.launch {
            runCatching { extensionManager.syncFromRuntime() }
        }
    }
}
