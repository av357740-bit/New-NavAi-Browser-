package com.jestk.browser.ai

import com.jestk.browser.JestkApplication
import com.jestk.browser.engine.core.ExtensionInstallResult
import com.jestk.browser.engine.gecko.ai.GeckoDomBridge
import com.jestk.browser.engine.gecko.ai.NavAiBridgeSecurity
import com.jestk.browser.engine.gecko.extensions.GeckoExtensionManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Runtime host for the built-in `navai-bridge@navai.browser` GeckoView WebExtension port.
 *
 * Uses strictly allowlisted structured DOM actions ([NavAiBridgeSecurity.ALLOWED_DOM_ACTIONS]);
 * never runs arbitrary `eval`, never transmits secrets, and never touches challenge pages.
 */
internal object AiGeckoBridgeHost {

    private const val PORT_CONNECT_WAIT_MS = 1_800L
    private val ensureMutex = Mutex()

    @Volatile
    private var attachedExtensionId: String? = null

    val bridge: GeckoDomBridge = GeckoDomBridge(
        tabUrlProvider = { tabId ->
            AiBrowserBridge.allTabs().find { it.id == tabId }?.url
                ?: AiBrowserBridge.geckoControllerFor(tabId)?.currentUrl?.value
        },
        geckoTabIdResolver = { null },
    ).also { domBridge ->
        com.jestk.browser.engine.gecko.GeckoAdBlockerSync.bindControlSender(domBridge::postControlMessage)
        domBridge.onTelemetryEvent = { type, payload ->
            com.jestk.browser.engine.gecko.GeckoAdBlockerSync.onTelemetryEvent(type, payload)
        }
        domBridge.onConnected = {
            com.jestk.browser.engine.gecko.GeckoAdBlockerSync.onBridgeConnected(AiBrowserBridge.appContext())
            val active = AiBrowserBridge.activeTab()
            val gecko = active?.let { AiBrowserBridge.geckoControllerFor(it.id) }
            if (active != null && gecko != null) {
                val url = gecko.currentUrl.value.orEmpty().ifBlank { active.url }
                val targetZoom = com.jestk.browser.engine.SiteZoomStore.shared.resolveForUrl(url, active.isIncognito)
                if (targetZoom != 100 || gecko.appliedZoomPercent != targetZoom) {
                    gecko.setZoomPercent(targetZoom)
                }
            }
        }
    }

    fun isConnected(): Boolean = bridge.isConnected.value

    /** Lazily installs and attaches the built-in `navai-bridge` extension when GeckoView is live. */
    suspend fun ensureReady(context: android.content.Context? = null): Boolean {
        if (bridge.isConnected.value && attachedExtensionId == NavAiBridgeSecurity.BUILT_IN_EXTENSION_ID) {
            return true
        }
        val app = (context?.applicationContext ?: AiBrowserBridge.appContext()) as? JestkApplication ?: return false
        val manager = app.container.extensionManager as? GeckoExtensionManager ?: return false
        val attached = ensureMutex.withLock {
            val existing = manager.getLiveExtension(NavAiBridgeSecurity.BUILT_IN_EXTENSION_ID)
            if (existing != null) {
                if (attachedExtensionId != existing.id && bridge.attachTo(existing)) {
                    attachedExtensionId = existing.id
                }
                return@withLock attachedExtensionId == NavAiBridgeSecurity.BUILT_IN_EXTENSION_ID
            }
            val result = manager.ensureBuiltIn(
                uri = NavAiBridgeSecurity.BUILT_IN_EXTENSION_URI,
                extensionId = NavAiBridgeSecurity.BUILT_IN_EXTENSION_ID,
            )
            if (result is ExtensionInstallResult.Failure) {
                return@withLock false
            }
            val live = manager.getLiveExtension(NavAiBridgeSecurity.BUILT_IN_EXTENSION_ID) ?: return@withLock false
            if (bridge.attachTo(live)) {
                attachedExtensionId = live.id
                true
            } else {
                false
            }
        }
        if (!attached) return false
        return bridge.isConnected.value ||
            withTimeoutOrNull(PORT_CONNECT_WAIT_MS) { bridge.isConnected.first { it } } == true
    }

    /** Executes a safe allowlisted structured DOM action on a GeckoView tab. */
    suspend fun sendDomAction(
        tabId: String,
        action: String,
        payload: JSONObject = JSONObject(),
    ): Result<String> {
        if (!ensureReady()) {
            return Result.failure(IllegalStateException("gecko_bridge_unavailable"))
        }
        return bridge.sendCommand(tabId, action, payload.toString())
    }
}
