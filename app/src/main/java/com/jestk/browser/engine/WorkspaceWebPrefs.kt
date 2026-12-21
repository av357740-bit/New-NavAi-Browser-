package com.jestk.browser.engine

import android.annotation.SuppressLint
import android.util.Log
import android.webkit.WebView
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.jestk.browser.R
import com.jestk.browser.domain.model.WebPrefs

private const val TAG = "WorkspaceWebPrefs"

/**
 * The values a pooled WebView has now, and what it had before any desktop override, so switching
 * back restores them byte for byte. Kept as a tag of the WebView.
 */
private data class WebPrefsState(
    val prefs: WebPrefs,
    val mobileUserAgent: String,
    val rawUserAgent: String?,
    val mobileUseWideViewPort: Boolean = true,
    val mobileLoadWithOverviewMode: Boolean = true,
    val appliedDesktopUa: Boolean = false,
    val appliedMetadata: Boolean = false,
    val appliedExempt: Boolean = false,
    /** Chromium's own metadata, or null when the WebView cannot override it. */
    val nativeMetadata: Result<UserAgentMetadata?>?,
)

/**
 * Applies the client hints of a new WebView, whose settings still have the default [WebPrefs],
 * and remembers what [applyWebPrefs] switches from. [rawUserAgent] is the unsanitized one.
 */
internal fun WebViewPool.recordWebDefaults(webView: WebView, rawUserAgent: String?) {
    val settings = webView.settings
    val metadataSupported = isUserAgentMetadataSupported()
    val state = WebPrefsState(
        prefs = WebPrefs(),
        mobileUserAgent = settings.userAgentString.orEmpty(),
        rawUserAgent = rawUserAgent,
        mobileUseWideViewPort = settings.useWideViewPort,
        mobileLoadWithOverviewMode = settings.loadWithOverviewMode,
        appliedDesktopUa = false,
        appliedMetadata = metadataSupported,
        appliedExempt = false,
        nativeMetadata = if (metadataSupported) runCatching { userAgentMetadataGetter(settings) } else null,
    )
    webView.setTag(R.id.web_prefs, state)
    applyUserAgentMetadata(webView, state, desktopUa = false)
}

private fun WebViewPool.applyUserAgentMetadata(
    webView: WebView,
    state: WebPrefsState,
    desktopUa: Boolean,
): Boolean {
    if (!isUserAgentMetadataSupported()) return false
    val native = state.nativeMetadata ?: return false
    return native.mapCatching { current ->
        val mobile = UserAgentMetadataProvider.buildOrUpdateMetadata(
            currentMetadata = current,
            userAgent = state.mobileUserAgent,
            rawUserAgent = state.rawUserAgent,
        )
        val metadata = if (desktopUa) UserAgentMetadataProvider.toDesktop(mobile) else mobile
        userAgentMetadataApplier(webView.settings, metadata)
        true
    }.onFailure { Log.w(TAG, "Failed to apply user agent metadata", it) }.getOrDefault(false)
}

/**
 * Recomputes and applies WebView `settings.textZoom` from system `fontScale * userTextZoom`,
 * capped so `pageZoomPercent * effectiveTextZoom <= 200%`. Main thread only.
 */
internal fun refreshEffectiveTextZoom(webView: WebView, pageZoomPercent: Int) {
    val state = webView.getTag(R.id.web_prefs) as? WebPrefsState ?: return
    val fontScale = webView.resources?.configuration?.fontScale ?: 1f
    val effectiveTextZoom = com.jestk.browser.domain.model.SiteZoomPolicy.effectiveTextZoom(
        systemFontScale = fontScale,
        userTextZoomPercent = state.prefs.textZoom,
        pageZoomPercent = pageZoomPercent,
    )
    if (webView.settings.textZoom != effectiveTextZoom) {
        webView.settings.textZoom = effectiveTextZoom
    }
}

/**
 * Gives [webView] the values [prefs]; returns true when UA, JS, viewport, or client-hint state
 * changed so a loaded page must reload. Checks actual WebSettings divergence rather than blindly
 * returning false when `state.prefs == prefs`.
 */
@SuppressLint("SetJavaScriptEnabled")
internal fun WebViewPool.applyWebPrefs(webView: WebView, prefs: WebPrefs): Boolean {
    val state = webView.getTag(R.id.web_prefs) as? WebPrefsState ?: return false
    val nested = webView as? NestedWebView
    val isIncognito = nested?.isIncognito == true
    val fontScale = webView.resources?.configuration?.fontScale ?: 1f
    val pageUrl = nested?.desktopReloadTargetUrl() ?: nested?.loadedUrl ?: webView.url
    val pageZoom = SiteZoomStore.shared.resolveForUrl(pageUrl, isIncognito)
    val effectiveTextZoom = com.jestk.browser.domain.model.SiteZoomPolicy.effectiveTextZoom(
        systemFontScale = fontScale,
        userTextZoomPercent = prefs.textZoom,
        pageZoomPercent = pageZoom,
    )
    if (webView.settings.textZoom != effectiveTextZoom) {
        webView.settings.textZoom = effectiveTextZoom
    }

    val isExempt = DesktopModeExemptions.isExempt(pageUrl)
    val effectiveDesktop = prefs.desktopUa && !isExempt
    val targetUa = if (effectiveDesktop) UserAgentSanitizer.desktop(state.mobileUserAgent) else state.mobileUserAgent
    val metadataSupported = isUserAgentMetadataSupported()
    val targetWideViewPort = if (effectiveDesktop) true else state.mobileUseWideViewPort
    val targetOverviewMode = if (effectiveDesktop) true else state.mobileLoadWithOverviewMode

    val uaChanged = state.appliedDesktopUa != effectiveDesktop || webView.settings.userAgentString != targetUa
    val jsChanged = state.prefs.javaScript != prefs.javaScript || webView.settings.javaScriptEnabled != prefs.javaScript
    val viewportChanged =
        webView.settings.useWideViewPort != targetWideViewPort ||
            webView.settings.loadWithOverviewMode != targetOverviewMode
    val metadataNeedsSync = metadataSupported && (state.appliedDesktopUa != effectiveDesktop || !state.appliedMetadata)
    val exemptChanged = state.appliedExempt != isExempt

    if (!uaChanged && !jsChanged && !viewportChanged && !metadataNeedsSync && !exemptChanged && state.prefs == prefs) {
        return false
    }

    val needsReload = jsChanged || uaChanged
    webView.settings.javaScriptEnabled = prefs.javaScript
    webView.settings.useWideViewPort = targetWideViewPort
    webView.settings.loadWithOverviewMode = targetOverviewMode
    if (uaChanged || webView.settings.userAgentString != targetUa) {
        webView.settings.userAgentString = targetUa
    }
    val metadataApplied = if (metadataNeedsSync || uaChanged) {
        applyUserAgentMetadata(webView, state, desktopUa = effectiveDesktop)
    } else {
        state.appliedMetadata
    }
    val next = state.copy(
        prefs = prefs,
        appliedDesktopUa = effectiveDesktop,
        appliedMetadata = metadataApplied,
        appliedExempt = isExempt,
    )
    webView.setTag(R.id.web_prefs, next)
    return needsReload
}

/**
 * [applyWebPrefs] for a WebView already in use: reloads the **pre-redirect URL** via `loadUrl`
 * when a site redirected (e.g. `example.com` -> `m.example.com`) and the desktop/mobile variant
 * changed, otherwise calls `reload()`.
 */
internal fun WebViewPool.followWebPrefs(webView: WebView, prefs: WebPrefs) {
    val previousDesktop = (webView.getTag(R.id.web_prefs) as? WebPrefsState)?.appliedDesktopUa
    if (!applyWebPrefs(webView, prefs) || !hasPage(webView)) return
    val newDesktop = (webView.getTag(R.id.web_prefs) as? WebPrefsState)?.appliedDesktopUa
    val desktopChanged = previousDesktop != null && newDesktop != null && previousDesktop != newDesktop
    val nested = webView as? NestedWebView
    val preRedirect = nested?.desktopReloadTargetUrl()
    val currentUrl = webView.url ?: nested?.loadedUrl
    if (desktopChanged && !preRedirect.isNullOrBlank() && !currentUrl.isNullOrBlank() &&
        PageDesktopOverrides.pageKey(preRedirect) != PageDesktopOverrides.pageKey(currentUrl)
    ) {
        webView.loadUrl(preRedirect)
    } else {
        webView.reload()
    }
}

/**
 * The values of some tabs changed: the live WebViews among [prefsByTabId] reload with them, and the
 * other tabs reload once when they load, so a restored page is not the cached old variant.
 */
fun WebViewPool.applyTabWebPrefs(
    prefsByTabId: Map<String, WebPrefs>,
    incognitoTabIds: Set<String> = emptySet(),
) = onMainThread {
    prefsByTabId.forEach { (tabId, prefs) ->
        val webView = getWebView(tabId)
        if (webView != null) {
            followWebPrefs(webView, prefs)
        } else {
            WebViewStateStore.markReloadPending(tabId, isIncognito = tabId in incognitoTabIds)
        }
    }
}

/** Applies per-domain identity override (when opted in) without overriding desktop mode or exempted sites. */
internal fun applyDomainIdentityForUrl(webView: WebView, url: String) {
    val state = webView.getTag(R.id.web_prefs) as? WebPrefsState ?: return
    if (state.appliedDesktopUa || DesktopModeExemptions.isExempt(url)) return
    val nativeMeta = state.nativeMetadata?.getOrNull()
    DomainIdentityOverrides.applyForUrl(
        settings = webView.settings,
        url = url,
        rawUserAgent = state.rawUserAgent,
        nativeMetadata = nativeMeta,
        applyMetadata = { settings, meta ->
            if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                runCatching { WebSettingsCompat.setUserAgentMetadata(settings, meta) }
            }
        },
    )
}
