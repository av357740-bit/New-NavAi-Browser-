package com.jestk.browser.engine.gecko

import com.jestk.browser.engine.core.BrowserTabEvent
import com.jestk.browser.engine.core.SslErrorKind
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.util.Locale

/** Decision produced by [GeckoNavigationPolicy.evaluateLoad]. */
sealed interface GeckoLoadDecision {
    /** Allow GeckoView to navigate inside the current session. */
    data object Allow : GeckoLoadDecision

    /** Deny navigation in GeckoView without triggering an external app prompt. */
    data object Deny : GeckoLoadDecision

    /** Deny in GeckoView and ask the app layer to prompt for an external app (`upi://`, `intent://`, etc.). */
    data class OpenExternalApp(val uri: String, val isUserGesture: Boolean) : GeckoLoadDecision

    /** Deny in the current session and open in a new tab (for `TARGET_WINDOW_NEW`). */
    data class OpenNewTab(val uri: String, val isUserGesture: Boolean) : GeckoLoadDecision
}

/** High-level classification for [WebRequestError] callbacks. */
enum class GeckoLoadErrorKind {
    CERT_ERROR,
    SAFE_BROWSING,
    REDIRECT_LOOP,
    HTTPS_ONLY,
    NETWORK,
    PROXY,
    UNKNOWN_PROTOCOL,
    CONTENT_CRASHED,
    OTHER,
}

/** Classified load error ready for UI rendering (never bypasses untrusted certificates). */
data class GeckoClassifiedError(
    val kind: GeckoLoadErrorKind,
    val sslError: SslErrorKind? = null,
    val errorCode: Int,
) {
    /** Untrusted TLS/SSL errors must never be silently bypassed (Q16). */
    val isBypassAllowed: Boolean = false
}

/**
 * Navigation, redirect-loop, external-scheme, and SSL safety policy for GeckoView tabs.
 *
 * Pure decision logic keeps every rule testable without spawning a native Gecko process.
 */
class GeckoNavigationPolicy {

    /**
     * Decides how to handle a `NavigationDelegate.onLoadRequest` event.
     *
     * Key invariants:
     * - HTTP(S) server redirects (`301/302/303/307/308`) are always allowed so sites never stall
     *   in a "Page has moved" loop (Q13).
     * - Top-level `javascript:` navigations are always denied (Q14).
     * - Untrusted web pages cannot navigate to `file://` URIs.
     * - Known external app schemes (`upi`, `intent`, `tg`, `tel`, `mailto`, `sms`, `market`, etc.)
     *   emit [GeckoLoadDecision.OpenExternalApp] so Gecko never shows an unknown-protocol error (Q16).
     */
    fun evaluateLoad(
        uri: String,
        triggerUri: String?,
        target: Int,
        isRedirect: Boolean,
        hasUserGesture: Boolean,
    ): GeckoLoadDecision {
        val trimmed = uri.trim()
        if (trimmed.isEmpty()) return GeckoLoadDecision.Deny

        val scheme = extractScheme(trimmed) ?: return GeckoLoadDecision.Deny

        // Never execute JS via navigation URI (Q14: prevents infinite reload loops and XSS).
        if (scheme == "javascript") return GeckoLoadDecision.Deny

        // Block web-originated attempts to open local files.
        if (scheme == "file" && isWebScheme(extractScheme(triggerUri))) {
            return GeckoLoadDecision.Deny
        }

        // Server redirects on web schemes must pass straight through to prevent redirect loops (Q13).
        if (isRedirect && isWebScheme(scheme)) {
            return GeckoLoadDecision.Allow
        }

        if (scheme in INLINE_ALLOWED_SCHEMES) {
            if (target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW && isWebScheme(scheme)) {
                return GeckoLoadDecision.OpenNewTab(uri = trimmed, isUserGesture = hasUserGesture)
            }
            return GeckoLoadDecision.Allow
        }

        if (scheme in KNOWN_EXTERNAL_SCHEMES || isCustomAppScheme(scheme)) {
            return GeckoLoadDecision.OpenExternalApp(uri = trimmed, isUserGesture = hasUserGesture)
        }

        return GeckoLoadDecision.Deny
    }

    /** Convenience mapping to GeckoView's [AllowOrDeny]. */
    fun toAllowOrDeny(decision: GeckoLoadDecision): AllowOrDeny = when (decision) {
        GeckoLoadDecision.Allow -> AllowOrDeny.ALLOW
        GeckoLoadDecision.Deny,
        is GeckoLoadDecision.OpenExternalApp,
        is GeckoLoadDecision.OpenNewTab,
        -> AllowOrDeny.DENY
    }

    /**
     * Upgrades user-typed `http://` URLs on Indian government domains (`.gov.in` / `.nic.in`)
     * to `https://` for transport safety, while never rewriting server redirects (Q13/Q16).
     */
    fun upgradeGovInIfApplicable(url: String, isRedirect: Boolean): String {
        if (isRedirect) return url
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) return url
        val host = extractHost(trimmed) ?: return url
        return if (host.endsWith(".gov.in") || host == "gov.in" ||
            host.endsWith(".nic.in") || host == "nic.in"
        ) {
            "https://" + trimmed.substring("http://".length)
        } else {
            url
        }
    }

    /** Classifies a [WebRequestError] without ever bypassing TLS/certificate failures (Q16). */
    fun classifyError(error: WebRequestError): GeckoClassifiedError {
        val kind = when (error.code) {
            WebRequestError.ERROR_SECURITY_BAD_CERT,
            WebRequestError.ERROR_SECURITY_SSL,
            WebRequestError.ERROR_BAD_HSTS_CERT,
            -> GeckoLoadErrorKind.CERT_ERROR
            WebRequestError.ERROR_SAFEBROWSING_MALWARE_URI,
            WebRequestError.ERROR_SAFEBROWSING_UNWANTED_URI,
            WebRequestError.ERROR_SAFEBROWSING_HARMFUL_URI,
            WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI,
            -> GeckoLoadErrorKind.SAFE_BROWSING
            WebRequestError.ERROR_REDIRECT_LOOP -> GeckoLoadErrorKind.REDIRECT_LOOP
            WebRequestError.ERROR_HTTPS_ONLY -> GeckoLoadErrorKind.HTTPS_ONLY
            WebRequestError.ERROR_UNKNOWN_PROTOCOL -> GeckoLoadErrorKind.UNKNOWN_PROTOCOL
            WebRequestError.ERROR_CONTENT_CRASHED -> GeckoLoadErrorKind.CONTENT_CRASHED
            WebRequestError.ERROR_NET_INTERRUPT,
            WebRequestError.ERROR_NET_TIMEOUT,
            WebRequestError.ERROR_CONNECTION_REFUSED,
            WebRequestError.ERROR_OFFLINE,
            WebRequestError.ERROR_NET_RESET,
            WebRequestError.ERROR_UNKNOWN_HOST,
            -> GeckoLoadErrorKind.NETWORK
            WebRequestError.ERROR_PROXY_CONNECTION_REFUSED,
            WebRequestError.ERROR_UNKNOWN_PROXY_HOST,
            -> GeckoLoadErrorKind.PROXY
            else -> if (error.category == WebRequestError.ERROR_CATEGORY_SECURITY) {
                GeckoLoadErrorKind.CERT_ERROR
            } else {
                GeckoLoadErrorKind.OTHER
            }
        }
        val sslKind = if (kind == GeckoLoadErrorKind.CERT_ERROR) {
            SslErrorKind.UNTRUSTED_CHAIN
        } else {
            null
        }
        return GeckoClassifiedError(
            kind = kind,
            sslError = sslKind,
            errorCode = error.code,
        )
    }

    /** Extracts a [BrowserTabEvent.DownloadRequested] event from a Gecko [WebResponse]. */
    fun toDownloadEvent(response: WebResponse): BrowserTabEvent.DownloadRequested {
        val headers = response.headers.entries.associate { (k, v) ->
            k.lowercase(Locale.US) to v
        }
        val contentLength = headers["content-length"]?.trim()?.toLongOrNull() ?: -1L
        return BrowserTabEvent.DownloadRequested(
            url = response.uri,
            userAgent = headers["user-agent"],
            contentDisposition = headers["content-disposition"],
            mimeType = headers["content-type"]?.substringBefore(';')?.trim(),
            contentLength = contentLength,
        )
    }

    companion object {
        private val INLINE_ALLOWED_SCHEMES = setOf(
            "http",
            "https",
            "about",
            "data",
            "blob",
            "moz-extension",
        )

        private val KNOWN_EXTERNAL_SCHEMES = setOf(
            "intent",
            "market",
            "tel",
            "mailto",
            "sms",
            "upi",
            "paytmmp",
            "phonepe",
            "tez",
            "gpay",
            "tg",
            "whatsapp",
        )

        private val BLOCKED_SCHEMES = setOf(
            "javascript",
            "file",
            "content",
            "resource",
            "chrome",
            "view-source",
        )

        private val SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*$")

        private fun isWebScheme(scheme: String?): Boolean = scheme == "http" || scheme == "https"

        private fun isCustomAppScheme(scheme: String): Boolean =
            scheme !in INLINE_ALLOWED_SCHEMES &&
                scheme !in BLOCKED_SCHEMES &&
                SCHEME_REGEX.matches(scheme)

        internal fun extractScheme(uri: String?): String? {
            if (uri.isNullOrBlank()) return null
            val colon = uri.indexOf(':')
            if (colon <= 0) return null
            return uri.substring(0, colon).trim().lowercase(Locale.US)
        }

        internal fun extractHost(url: String): String? {
            val schemeEnd = url.indexOf("://")
            if (schemeEnd < 0) return null
            val rest = url.substring(schemeEnd + 3)
            val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            val authority = if (authorityEnd >= 0) rest.substring(0, authorityEnd) else rest
            val withoutUser = authority.substringAfterLast('@')
            val host = withoutUser.substringBefore(':').trim().lowercase(Locale.US)
            return host.takeIf { it.isNotEmpty() }
        }
    }
}
