package com.jestk.browser.engine.gecko

import android.util.Log
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.engine.core.BrowserTabController
import com.jestk.browser.engine.core.BrowserTabEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.lang.ref.WeakReference

/**
 * [BrowserTabController] backed by a single Mozilla [GeckoSession].
 *
 * Never calls `loadUri("javascript:...")` (Q14) and keeps all navigation/lifecycle callbacks
 * routed through [events] so the UI layer remains engine-agnostic.
 */
private const val TAG = "GeckoTabController"

class GeckoTabController(
    override val tabId: String,
    val session: GeckoSession,
    override val isIncognito: Boolean,
    val contextId: String?,
    private val onThemeChanged: (Boolean) -> Unit = {},
    private val onDestroyRequested: (String) -> Unit = {},
    private val navigationPolicy: GeckoNavigationPolicy = GeckoNavigationPolicy(),
    private val crashRecovery: GeckoCrashRecovery = GeckoCrashRecovery(),
    private val onNewSessionRequested: ((uri: String, isUserGesture: Boolean) -> GeckoSession?)? = null,
    private val onLoadErrorClassified: ((uri: String?, error: GeckoClassifiedError) -> Unit)? = null,
    val permissionBridge: GeckoPermissionBridge = GeckoPermissionBridge(),
    val promptBridge: GeckoPromptBridge = GeckoPromptBridge(),
    mediaBridge: GeckoMediaBridge? = null,
    private val onZoomChanged: (tabId: String, percent: Int) -> Unit = { _, _ -> },
) : BrowserTabController {
    override val engineType: BrowserEngineType = BrowserEngineType.GECKOVIEW

    val mediaBridge: GeckoMediaBridge = mediaBridge ?: GeckoMediaBridge { keepAlive ->
        setKeepVisibleForAudio(keepAlive)
    }

    private val _currentUrl = MutableStateFlow<String?>(null)
    override val currentUrl: StateFlow<String?> = _currentUrl.asStateFlow()

    private val _canGoBack = MutableStateFlow(false)
    override val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    override val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private val _hasPainted = MutableStateFlow(false)
    val hasPainted: StateFlow<Boolean> = _hasPainted.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _scrollY = MutableStateFlow(0)
    val scrollY: StateFlow<Int> = _scrollY.asStateFlow()

    private val _zoomPercent = MutableStateFlow(100)
    val zoomPercent: StateFlow<Int> = _zoomPercent.asStateFlow()

    @Volatile
    var appliedZoomPercent: Int? = null
        private set

    /** Records the zoom value only after `navai-bridge` confirms `set_zoom` succeeded. */
    fun markZoomApplied(percent: Int) {
        appliedZoomPercent = percent.coerceIn(50, 200)
    }

    private val _events = MutableSharedFlow<BrowserTabEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<BrowserTabEvent> = _events.asSharedFlow()

    @Volatile
    private var latestSessionState: GeckoSession.SessionState? = null

    @Volatile
    private var lastScrollY: Int = 0

    @Volatile
    private var appliedDesktopMode: Boolean? = null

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

                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest,
                ): GeckoResult<AllowOrDeny> {
                    val decision = navigationPolicy.evaluateLoad(
                        uri = request.uri,
                        triggerUri = request.triggerUri,
                        target = request.target,
                        isRedirect = request.isRedirect,
                        hasUserGesture = request.hasUserGesture,
                    )
                    when (decision) {
                        is GeckoLoadDecision.OpenExternalApp ->
                            _events.tryEmit(BrowserTabEvent.ExternalAppRequested(decision.uri, decision.isUserGesture))
                        is GeckoLoadDecision.OpenNewTab ->
                            _events.tryEmit(BrowserTabEvent.NewTabRequested(decision.uri, decision.isUserGesture))
                        GeckoLoadDecision.Allow,
                        GeckoLoadDecision.Deny,
                        -> Unit
                    }
                    return GeckoResult.fromValue(navigationPolicy.toAllowOrDeny(decision))
                }

                override fun onNewSession(
                    session: GeckoSession,
                    uri: String,
                ): GeckoResult<GeckoSession>? {
                    _events.tryEmit(BrowserTabEvent.NewTabRequested(url = uri, isUserGesture = true))
                    val target = onNewSessionRequested?.invoke(uri, true) ?: return null
                    return GeckoResult.fromValue(target)
                }

                override fun onLoadError(
                    session: GeckoSession,
                    uri: String?,
                    error: WebRequestError,
                ): GeckoResult<String>? {
                    val classified = navigationPolicy.classifyError(error)
                    if (classified.kind == GeckoLoadErrorKind.CERT_ERROR) {
                        _events.tryEmit(
                            BrowserTabEvent.SecurityChanged(
                                isSecure = false,
                                sslError = classified.sslError,
                            ),
                        )
                    }
                    _isLoading.value = false
                    _hasPainted.value = true
                    onLoadErrorClassified?.invoke(uri, classified)
                    // Never bypass untrusted certificates automatically (Q16).
                    return null
                }
            },
        )

        session.setProgressDelegate(
            object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    _currentUrl.value = url
                    _isLoading.value = true
                    lastScrollY = 0
                    _scrollY.value = 0
                    appliedZoomPercent = null
                    _events.tryEmit(BrowserTabEvent.PageStarted(url))
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    _isLoading.value = false
                    _hasPainted.value = true
                    if (success) {
                        crashRecovery.onPageLoaded(tabId)
                    }
                    val url = _currentUrl.value.orEmpty()
                    _events.tryEmit(BrowserTabEvent.PageFinished(url))
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    val clamped = progress.coerceIn(0, 100)
                    if (clamped >= 20) _hasPainted.value = true
                    // A page that reaches 100% is no longer loading even if onPageStop never arrives
                    // (denied load, stopped navigation). Without this the tab stayed "loading", the
                    // first-paint hold was never released and Home stayed drawn over the page forever.
                    if (clamped >= 100) _isLoading.value = false
                    _events.tryEmit(BrowserTabEvent.ProgressChanged(clamped))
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
                    _hasPainted.value = true
                    _events.tryEmit(BrowserTabEvent.FirstFrameRendered)
                }

                override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                    val downloadEvent = navigationPolicy.toDownloadEvent(response)
                    if (!downloadEvent.url.startsWith("blob:", ignoreCase = true)) {
                        runCatching { response.body?.close() }
                    }
                    if (_events.subscriptionCount.value == 0 || !_events.tryEmit(downloadEvent)) {
                        GeckoDownloadBridge.enqueuePending(tabId, downloadEvent)
                    }
                }

                override fun onCrash(session: GeckoSession) {
                    _isLoading.value = false
                    _hasPainted.value = true
                    handleContentTermination(isFatal = false)
                }

                override fun onKill(session: GeckoSession) {
                    _isLoading.value = false
                    _hasPainted.value = true
                    handleContentTermination(isFatal = true)
                }
            },
        )

        session.setScrollDelegate(
            object : GeckoSession.ScrollDelegate {
                override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                    val deltaY = scrollY - lastScrollY
                    lastScrollY = scrollY
                    _scrollY.value = scrollY.coerceAtLeast(0)
                    _events.tryEmit(BrowserTabEvent.ScrollChanged(scrollY = scrollY, deltaY = deltaY))
                }
            },
        )

        session.setPermissionDelegate(permissionBridge)
        session.setPromptDelegate(promptBridge)
        session.setMediaSessionDelegate(mediaBridge)
    }

    private fun handleContentTermination(isFatal: Boolean) {
        val action = crashRecovery.onCrash(tabId)
        _events.tryEmit(BrowserTabEvent.ProcessCrashed(isFatal = isFatal))
        if (action == CrashRecoveryAction.RECOVER) {
            val saved = latestSessionState
            val url = _currentUrl.value
            if (saved != null) {
                session.restoreState(saved)
            } else if (!url.isNullOrBlank()) {
                session.loadUri(url)
            }
        }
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
        val safeUrl = navigationPolicy.upgradeGovInIfApplicable(url, isRedirect = false)
        if (shouldStopBeforeLoad(_isLoading.value, _currentUrl.value, safeUrl)) {
            runCatching { session.stop() }
        }
        _currentUrl.value = safeUrl
        _isLoading.value = true
        lastScrollY = 0
        _scrollY.value = 0
        appliedZoomPercent = null
        runCatching { session.loadUri(safeUrl) }.onFailure { error ->
            // A refused load never calls onPageStart/onPageStop, so clear the flag here or the tab
            // stays "loading" (and the first-paint placeholder stays up) for the rest of the session.
            _isLoading.value = false
            _hasPainted.value = true
            Log.w(TAG, "loadUri failed", error)
        }
    }

    override fun reload() {
        if (_currentUrl.value.isNullOrBlank()) return
        _isLoading.value = true
        runCatching { session.reload() }.onFailure { error ->
            _isLoading.value = false
            Log.w(TAG, "reload failed", error)
        }
    }

    override fun stop() {
        _isLoading.value = false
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
        setDesktopMode(enabled, reloadIfChanged = false)
    }

    /** Switches GeckoView user-agent and viewport mode, reloading the active page when toggled live. */
    fun setDesktopMode(enabled: Boolean, reloadIfChanged: Boolean) {
        val previous = appliedDesktopMode
        appliedDesktopMode = enabled
        val settings = session.settings
        settings.setUserAgentMode(
            if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            else GeckoSessionSettings.USER_AGENT_MODE_MOBILE,
        )
        settings.setViewportMode(
            if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            else GeckoSessionSettings.VIEWPORT_MODE_MOBILE,
        )
        runCatching { settings.setUserAgentOverride(null) }
        val current = _currentUrl.value.orEmpty()
        if (reloadIfChanged && previous != null && previous != enabled &&
            current.isNotBlank() && !current.equals("about:blank", ignoreCase = true)
        ) {
            reload()
        }
    }

    override fun setZoomPercent(percent: Int) {
        val clamped = percent.coerceIn(50, 200)
        _zoomPercent.value = clamped
        onZoomChanged(tabId, clamped)
    }

    override fun setTextZoomPercent(percent: Int) {
        setZoomPercent(percent)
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
        crashRecovery.removeTab(tabId)
        activeActivityRef = null
        onDestroyRequested(tabId)
    }

    override fun findAll(query: String) {
        lastFindQuery = query
        session.finder.find(query, GeckoSession.FINDER_FIND_FORWARD)
    }

    /** Runs GeckoView Finder and returns the total match count when reported (null if unavailable). */
    suspend fun findAllWithCount(query: String): Int? {
        lastFindQuery = query
        return kotlinx.coroutines.withTimeoutOrNull(2_500L) {
            kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                val result = runCatching {
                    session.finder.find(query, GeckoSession.FINDER_FIND_FORWARD)
                }.getOrNull()
                if (result == null) {
                    if (cont.isActive) cont.resumeWith(Result.success(null))
                    return@suspendCancellableCoroutine
                }
                result.accept(
                    { finderResult ->
                        if (cont.isActive) cont.resumeWith(Result.success(finderResult?.total))
                    },
                    {
                        if (cont.isActive) cont.resumeWith(Result.success(null))
                    },
                )
            }
        }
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

/**
 * Stops an in-flight GeckoView navigation before starting a new search/URL load so Google and
 * other redirecting sites never stall on the 2nd or 3rd search (RED LIST UM-03).
 */
internal fun shouldStopBeforeLoad(
    isCurrentlyLoading: Boolean,
    currentUrl: String?,
    nextUrl: String,
): Boolean {
    if (isCurrentlyLoading) return true
    val cleanCurrent = currentUrl?.trim().orEmpty()
    val cleanNext = nextUrl.trim()
    return cleanCurrent.isNotEmpty() &&
        !cleanCurrent.equals("about:blank", ignoreCase = true) &&
        !cleanCurrent.equals(cleanNext, ignoreCase = false)
}

