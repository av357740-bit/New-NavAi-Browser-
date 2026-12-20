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
    /** Chromium's own metadata, or null when the WebView cannot override it. */
    val nativeMetadata: Result<UserAgentMetadata?>?,
)

/**
 * Applies the client hints of a new WebView, whose settings still have the default [WebPrefs],
 * and remembers what [applyWebPrefs] switches from. [rawUserAgent] is the unsanitized one.
 */
internal fun WebViewPool.recordWebDefaults(webView: WebView, rawUserAgent: String?) {
    val settings = webView.settings
    val state = WebPrefsState(
        prefs = WebPrefs(),
        mobileUserAgent = settings.userAgentString.orEmpty(),
        rawUserAgent = rawUserAgent,
        nativeMetadata = if (isUserAgentMetadataSupported()) runCatching { userAgentMetadataGetter(settings) } else null,
    )
    webView.setTag(R.id.web_prefs, state)
    applyUserAgentMetadata(webView, state)
}

private fun WebViewPool.applyUserAgentMetadata(webView: WebView, state: WebPrefsState) {
    val native = state.nativeMetadata ?: return
    native.mapCatching { current ->
        val mobile = UserAgentMetadataProvider.buildOrUpdateMetadata(
            currentMetadata = current,
            userAgent = state.mobileUserAgent,
            rawUserAgent = state.rawUserAgent,
        )
        val metadata = if (state.prefs.desktopUa) UserAgentMetadataProvider.toDesktop(mobile) else mobile
        userAgentMetadataApplier(webView.settings, metadata)
    }.onFailure { Log.w(TAG, "Failed to apply user agent metadata", it) }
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

/** Gives [webView] the values [prefs]; true when it had others, so a page it holds must reload. */
@SuppressLint("SetJavaScriptEnabled")
internal fun WebViewPool.applyWebPrefs(webView: WebView, prefs: WebPrefs): Boolean {
    val state = webView.getTag(R.id.web_prefs) as? WebPrefsState ?: return false
    val isIncognito = (webView as? NestedWebView)?.isIncognito == true
    val fontScale = webView.resources?.configuration?.fontScale ?: 1f
    val pageUrl = (webView as? NestedWebView)?.loadedUrl ?: webView.url
    val pageZoom = SiteZoomStore.shared.resolveForUrl(pageUrl, isIncognito)
    val effectiveTextZoom = com.jestk.browser.domain.model.SiteZoomPolicy.effectiveTextZoom(
        systemFontScale = fontScale,
        userTextZoomPercent = prefs.textZoom,
        pageZoomPercent = pageZoom,
    )
    if (webView.settings.textZoom != effectiveTextZoom) {
        webView.settings.textZoom = effectiveTextZoom
    }
    if (state.prefs == prefs) return false
    val needsReload = state.prefs.javaScript != prefs.javaScript || state.prefs.desktopUa != prefs.desktopUa
    val next = state.copy(prefs = prefs)
    webView.settings.javaScriptEnabled = prefs.javaScript
    if (prefs.desktopUa != state.prefs.desktopUa) {
        webView.settings.userAgentString =
            if (prefs.desktopUa) UserAgentSanitizer.desktop(state.mobileUserAgent) else state.mobileUserAgent
        applyUserAgentMetadata(webView, next)
    }
    webView.setTag(R.id.web_prefs, next)
    return needsReload
}

/** [applyWebPrefs] for a WebView already in use: its page reloads when the values changed. */
internal fun WebViewPool.followWebPrefs(webView: WebView, prefs: WebPrefs) {
    if (applyWebPrefs(webView, prefs) && hasPage(webView)) webView.reload()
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

/** Applies per-domain identity override (when opted in) without overriding desktop mode. */
internal fun applyDomainIdentityForUrl(webView: WebView, url: String) {
    val state = webView.getTag(R.id.web_prefs) as? WebPrefsState ?: return
    if (state.prefs.desktopUa) return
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
