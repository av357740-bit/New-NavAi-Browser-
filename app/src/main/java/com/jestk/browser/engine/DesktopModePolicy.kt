// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine

import com.jestk.browser.ai.SensitiveDomainGuard
import com.jestk.browser.domain.model.registrableDomain
import com.jestk.browser.util.UrlSecurityUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure desktop/mobile precedence helper:
 * `exempt -> false`, otherwise `pageOverride > siteRule > workspaceDesktop > appDefault`.
 */
fun resolveDesktopMode(
    pageOverride: Boolean?,
    siteRule: Boolean?,
    workspaceDesktop: Boolean?,
    appDefault: Boolean = false,
    isExempt: Boolean = false,
): Boolean = if (isExempt) false else pageOverride ?: siteRule ?: workspaceDesktop ?: appDefault

/**
 * Normalizes a host or URL to its PSL registrable domain (eTLD+1) using OkHttp's bundled Public
 * Suffix List (`topPrivateDomain()`). Never slices labels with `indexOf('.')` / `lastIndexOf('.')`.
 * Falls back to the lowercased host for IP literals, `localhost`, and single-label hosts.
 */
fun normalizeRegistrableDomain(hostOrUrl: String?): String {
    val raw = hostOrUrl?.trim().orEmpty()
    if (raw.isEmpty()) return ""
    val asUrl = if (raw.contains("://")) raw else "https://$raw"
    val psl = registrableDomain(asUrl)?.lowercase(Locale.ROOT)
    if (!psl.isNullOrEmpty()) return psl
    val host = if (raw.contains("://")) UrlSecurityUtils.extractHost(raw) else raw.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
    return host.trim().trimEnd('.').lowercase(Locale.ROOT)
}

/**
 * In-memory per-tab page-level desktop/mobile choices.
 *
 * Intentionally NOT persisted to Room so `AppDatabase.VERSION` stays at 22 and page choices
 * never collide with domain-keyed `site_desktop_mode` rows. Cleared when the tab navigates to a
 * different page, resets to Home, closes, or its workspace is deleted.
 */
object PageDesktopOverrides {
    private data class Entry(
        val urlKey: String,
        val desktopUa: Boolean,
    )

    private val entries = ConcurrentHashMap<String, Entry>()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    /** Canonical comparison key for one page (normalizes http/https, leading www., drops `#fragment` and trailing `/`). */
    fun pageKey(url: String?): String {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == "about:blank") return ""
        val noFragment = trimmed.substringBefore('#').trimEnd('/').lowercase(Locale.ROOT)
        val withoutScheme = when {
            noFragment.startsWith("https://") -> noFragment.removePrefix("https://")
            noFragment.startsWith("http://") -> noFragment.removePrefix("http://")
            else -> return noFragment
        }
        return withoutScheme.removePrefix("www.")
    }

    fun set(tabId: String, url: String?, desktopUa: Boolean) {
        val key = pageKey(url)
        entries[tabId] = Entry(urlKey = key, desktopUa = desktopUa)
        _version.value = _version.value + 1
    }

    fun get(tabId: String, url: String?): Boolean? {
        val entry = entries[tabId] ?: return null
        val key = pageKey(url)
        return if (entry.urlKey == key) entry.desktopUa else null
    }

    fun clearIfNavigated(tabId: String, newUrl: String?) {
        val entry = entries[tabId] ?: return
        val newKey = pageKey(newUrl)
        if (newKey.isEmpty() || entry.urlKey != newKey) {
            if (entries.remove(tabId) != null) {
                _version.value = _version.value + 1
            }
        }
    }

    fun clear(tabId: String) {
        if (entries.remove(tabId) != null) {
            _version.value = _version.value + 1
        }
    }

    fun clearAll() {
        if (entries.isNotEmpty()) {
            entries.clear()
            _version.value = _version.value + 1
        }
    }
}

/**
 * Sites where spoofing a desktop User-Agent breaks login ("This browser or app may not be secure")
 * or conflicts with sensitive banking/UPI/UIDAI guardrails. Checked on host + registrable domain.
 */
object DesktopModeExemptions {
    private val STATIC_EXEMPT_HOSTS = setOf(
        "accounts.google.com",
        "myaccount.google.com",
        "oauth2.googleapis.com",
        "accounts.youtube.com",
        "signin.youtube.com",
    )

    private val SIGN_IN_REGISTRABLE_DOMAINS = setOf(
        "youtube.com",
        "google.com",
    )

    private val SIGN_IN_PATH_PREFIXES = listOf(
        "/signin",
        "/servicelogin",
        "/account/signin",
        "/accounts/login",
        "/o/oauth2",
        "/oauth",
    )

    private val remoteExemptDomains = AtomicReference<Set<String>>(emptySet())

    /** Hook for future remote-config exemption updates without changing code. */
    fun setRemoteExemptions(domains: Set<String>) {
        remoteExemptDomains.set(domains.mapNotNull { normalizeRegistrableDomain(it).ifEmpty { null } }.toSet())
    }

    fun isExempt(urlOrHost: String?): Boolean {
        val raw = urlOrHost?.trim().orEmpty()
        if (raw.isEmpty() || raw == "about:blank") return false
        val host = extractCleanHost(raw)
        if (host.isEmpty()) return false
        if (STATIC_EXEMPT_HOSTS.any { host == it || host.endsWith(".$it") }) return true

        val regDomain = normalizeRegistrableDomain(raw)
        val remote = remoteExemptDomains.get()
        if (regDomain.isNotEmpty() && regDomain in remote) return true
        if (remote.any { host == it || host.endsWith(".$it") }) return true

        if (SensitiveDomainGuard.isSensitiveHost(host)) return true

        if (regDomain in SIGN_IN_REGISTRABLE_DOMAINS) {
            val path = extractLowerPath(raw)
            if (SIGN_IN_PATH_PREFIXES.any { path.startsWith(it) }) return true
        }
        return false
    }

    private fun extractCleanHost(raw: String): String {
        val host = if (raw.contains("://")) {
            UrlSecurityUtils.extractHost(raw)
        } else {
            raw.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        }
        return host.trim().trimEnd('.').lowercase(Locale.ROOT)
    }

    private fun extractLowerPath(raw: String): String {
        val withoutScheme = if (raw.contains("://")) raw.substringAfter("://") else raw
        val slashIdx = withoutScheme.indexOf('/')
        if (slashIdx == -1) return "/"
        return withoutScheme.substring(slashIdx).substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
    }
}

/**
 * True when [targetUrl] looks like a mobile/desktop redirect of [originUrl] on the same PSL
 * registrable domain (for example `https://example.com/news` -> `https://m.example.com/news`).
 * Used to preserve the pre-redirect URL so toggling Desktop reloads the original address instead
 * of blindly reloading `m.*`.
 */
fun isMobileRedirectPair(originUrl: String?, targetUrl: String?): Boolean {
    if (originUrl.isNullOrBlank() || targetUrl.isNullOrBlank()) return false
    val originReg = normalizeRegistrableDomain(originUrl)
    val targetReg = normalizeRegistrableDomain(targetUrl)
    if (originReg.isEmpty() || originReg != targetReg) return false
    val originHost = UrlSecurityUtils.extractHost(originUrl).lowercase(Locale.ROOT)
    val targetHost = UrlSecurityUtils.extractHost(targetUrl).lowercase(Locale.ROOT)
    if (originHost.isEmpty() || targetHost.isEmpty() || originHost == targetHost) return false
    return isMobileSubdomainOf(targetHost, originHost) || isMobileSubdomainOf(originHost, targetHost)
}

private fun isMobileSubdomainOf(candidate: String, base: String): Boolean {
    val prefixes = listOf("m.", "mobile.", "touch.")
    return prefixes.any { prefix ->
        val stripped = base.removePrefix("www.")
        candidate == prefix + stripped || candidate == prefix + base
    }
}

/** Returns the original URL before any mobile/desktop redirect, falling back to `loadedUrl`. */
fun NestedWebView.desktopReloadTargetUrl(): String? {
    val candidate = preRedirectUrl
    if (!candidate.isNullOrBlank() && (candidate.startsWith("http://") || candidate.startsWith("https://"))) {
        return candidate
    }
    return loadedUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
}

/** Records [url] on `onPageStarted`, keeping `preRedirectUrl` when redirected to an `m.*`/`mobile.*` variant. */
internal fun NestedWebView.recordPageStartedUrl(url: String) {
    val previous = preRedirectUrl
    if (previous.isNullOrBlank() || !isMobileRedirectPair(previous, url)) {
        preRedirectUrl = url
    }
    loadedUrl = url
}
