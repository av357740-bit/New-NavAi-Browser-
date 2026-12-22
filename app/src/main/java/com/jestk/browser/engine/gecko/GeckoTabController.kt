package com.jestk.browser.engine.gecko

import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabController
import com.jestk.browser.engine.core.BrowserTabEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import java.lang.ref.WeakReference

/**
 * [BrowserTabController] backed by a single Mozilla [GeckoSession].
 *
 * Never calls `loadUri("javascript:...")` (Q14) and keeps all navigation/lifecycle callbacks
 * routed through [events] so the UI layer remains engine-agnostic.
 */
class GeckoTabController(
    override val tabId: String,
    val session: GeckoSession,
    override val isIncognito: Boolean,
    val contextId: String?,
    private val onThemeChanged: (Boolean) -> Unit = {},
    private val onDestroyRequested: (String) -> Unit = {},
) : BrowserTabController {
    override val engineType: BrowserEngineType = BrowserEngineType.GECKOVIEW

    private val _currentUrl = MutableStateFlow<String?>(null)
    override val currentUrl: StateFlow<String?> = _currentUrl.asStateFlow()

    private val _canGoBack = MutableStateFlow(false)
    override val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    override val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private val _events = MutableSharedFlow<BrowserTabEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<BrowserTabEvent> = _events.asSharedFlow()

    @Volatile
    private var latestSessionState: GeckoSession.SessionState? = null

    @Volatile
    private var lastScrollY: Int = 0

    @Volatile
    private var activeActivityRef: WeakReference<Any>? = null

    @Volatile
    private var keepVisibleForAudio: Boolean = false

    @Volatile
    private var lastFindQuery: String? = null

    init {
        attachCoreDelegates()
    }

    /**
     * Rebinds the current host owner (e.g. an Activity) without recreating the [GeckoSession],
     * preventing dialog/prompt leaks across configuration changes (Q7).
     */
    fun rebindHost(host: Any?) {
        activeActivityRef = host?.let { WeakReference(it) }
    }

    /** Current rebound host reference if still alive. */
    fun currentHost(): Any? = activeActivityRef?.get()

    private fun attachCoreDelegates() {
        session.setNavigationDelegate(
            object : GeckoSession.NavigationDelegate {
                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean,
                ) {
                    if (url != null) {
                        _currentUrl.value = url
                    }
                }

                override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                    _canGoBack.value = canGoBack
                }

                override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                    _canGoForward.value = canGoForward
                }
            },
        )

        session.setProgressDelegate(
            object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    _currentUrl.value = url
                    _events.tryEmit(BrowserTabEvent.PageStarted(url))
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    val url = _currentUrl.value.orEmpty()
                    _events.tryEmit(BrowserTabEvent.PageFinished(url))
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    _events.tryEmit(BrowserTabEvent.ProgressChanged(progress.coerceIn(0, 100)))
                }

                override fun onSecurityChange(
                    session: GeckoSession,
                    securityInfo: GeckoSession.ProgressDelegate.SecurityInformation,
                ) {
                    _events.tryEmit(
                        BrowserTabEvent.SecurityChanged(
                            isSecure = securityInfo.isSecure,
                            sslError = null,
                        ),
                    )
                }

                override fun onSessionStateChange(
                    session: GeckoSession,
                    sessionState: GeckoSession.SessionState,
                ) {
                    latestSessionState = sessionState
                }
            },
        )

        session.setContentDelegate(
            object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    title?.let { _events.tryEmit(BrowserTabEvent.TitleChanged(it)) }
                }

                override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                    _events.tryEmit(BrowserTabEvent.FullscreenChanged(fullScreen))
                }

                override fun onFirstComposite(session: GeckoSession) {
                    _events.tryEmit(BrowserTabEvent.FirstFrameRendered)
                }

                override fun onCrash(session: GeckoSession) {
                    _events.tryEmit(BrowserTabEvent.ProcessCrashed(isFatal = false))
                }

                override fun onKill(session: GeckoSession) {
                    _events.tryEmit(BrowserTabEvent.ProcessCrashed(isFatal = true))
                }
            },
        )

        session.setScrollDelegate(
            object : GeckoSession.ScrollDelegate {
                override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                    val deltaY = scrollY - lastScrollY
                    lastScrollY = scrollY
                    _events.tryEmit(BrowserTabEvent.ScrollChanged(scrollY = scrollY, deltaY = deltaY))
                }
            },
        )
    }

    /** Lets tests or delegates forward an event without touching private flows. */
    internal fun emitEvent(event: BrowserTabEvent) {
        when (event) {
            is BrowserTabEvent.PageStarted -> _currentUrl.value = event.url
            is BrowserTabEvent.PageFinished -> if (event.url.isNotEmpty()) _currentUrl.value = event.url
            else -> Unit
        }
        _events.tryEmit(event)
    }

    override fun loadUrl(url: String) {
        _currentUrl.value = url
        session.loadUri(url)
    }

    override fun reload() {
        session.reload()
    }

    override fun stop() {
        session.stop()
    }

    override fun goBack(): Boolean {
        if (!_canGoBack.value) return false
        session.goBack()
        return true
    }

    override fun goForward(): Boolean {
        if (!_canGoForward.value) return false
        session.goForward()
        return true
    }

    override fun applyTheme(isDark: Boolean) {
        onThemeChanged(isDark)
    }

    override fun setDesktopMode(enabled: Boolean) {
        val settings = session.settings
        settings.setUserAgentMode(
            if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            else GeckoSessionSettings.USER_AGENT_MODE_MOBILE,
        )
        settings.setViewportMode(
            if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            else GeckoSessionSettings.VIEWPORT_MODE_MOBILE,
        )
    }

    override fun setZoomPercent(percent: Int) {
        // Per-site CSS/zoom integration follows in Phase 3.6.
    }

    override fun setTextZoomPercent(percent: Int) {
        // Managed globally via GeckoRuntime font settings in Phase 3.6.
    }

    override fun setActive(active: Boolean) {
        session.setActive(active || keepVisibleForAudio)
        session.setPriorityHint(
            if (active || keepVisibleForAudio) GeckoSession.PRIORITY_HIGH
            else GeckoSession.PRIORITY_DEFAULT,
        )
    }

    override fun saveState(): ByteArray? = GeckoSessionStateCodec.encode(latestSessionState)

    override fun restoreState(state: ByteArray): Boolean {
        val decoded = GeckoSessionStateCodec.decode(state) ?: return false
        latestSessionState = decoded
        session.restoreState(decoded)
        return true
    }

    override fun destroy() {
        activeActivityRef = null
        onDestroyRequested(tabId)
    }

    override fun findAll(query: String) {
        lastFindQuery = query
        session.finder.find(query, GeckoSession.FINDER_FIND_FORWARD)
    }

    override fun findNext() {
        val query = lastFindQuery ?: return
        session.finder.find(query, GeckoSession.FINDER_FIND_FORWARD)
    }

    override fun findPrevious() {
        val query = lastFindQuery ?: return
        session.finder.find(query, GeckoSession.FINDER_FIND_BACKWARDS)
    }

    override fun clearFind() {
        lastFindQuery = null
        session.finder.clear()
    }

    override fun exitFullscreen() {
        session.exitFullScreen()
    }

    override fun setKeepVisibleForAudio(enabled: Boolean) {
        keepVisibleForAudio = enabled
        session.settings.setSuspendMediaWhenInactive(!enabled)
        if (enabled) {
            session.setActive(true)
            session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        }
    }
}
