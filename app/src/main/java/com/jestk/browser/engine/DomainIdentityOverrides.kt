package com.jestk.browser.engine

import android.content.Context
import android.net.Uri
import android.webkit.WebSettings
import androidx.webkit.UserAgentMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Per-domain browser identity (User-Agent + Client Hints) override list.
 *
 * Follows the DuckDuckGo model: global WebView identity stays default (off) so sites like
 * Google Docs and WhatsApp keep real Chromium client hints. Owners can opt specific domains
 * in from Settings when a portal blocks the embedded `; wv` token.
 */
object DomainIdentityOverrides {

    private const val PREFS_NAME = "navai_domain_identity_overrides"
    private const val KEY_DOMAINS = "override_domains"
    private val _domains = MutableStateFlow<Set<String>>(emptySet())
    val domains: StateFlow<Set<String>> = _domains.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getStringSet(KEY_DOMAINS, emptySet()).orEmpty()
        _domains.value = stored.mapNotNull(::normalizeDomain).toSet()
        initialized = true
    }

    fun isEnabledForUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
        return isEnabledForHost(host)
    }

    fun isEnabledForHost(host: String?): Boolean {
        val normalized = normalizeDomain(host) ?: return false
        val current = _domains.value
        if (current.isEmpty()) return false
        return current.any { rule -> normalized == rule || normalized.endsWith(".$rule") }
    }

    fun addDomain(context: Context, rawDomain: String): Boolean {
        init(context)
        val normalized = normalizeDomain(rawDomain) ?: return false
        val updated = _domains.value + normalized
        save(context, updated)
        return true
    }

    fun removeDomain(context: Context, domain: String) {
        init(context)
        val normalized = normalizeDomain(domain) ?: return
        val updated = _domains.value - normalized
        save(context, updated)
    }

    /**
     * Applies per-domain Chrome-like identity when opted in, or restores the system default
     * (`userAgentString = null`) so native WebView client hints stay intact.
     */
    fun applyForUrl(
        settings: WebSettings,
        url: String?,
        rawUserAgent: String?,
        nativeMetadata: UserAgentMetadata?,
        applyMetadata: (WebSettings, UserAgentMetadata) -> Unit,
    ) {
        // The User-Agent and the client hints must always describe the same browser. Restoring the
        // raw WebView UA (`userAgentString = null`, which carries `; wv` and `Version/4.0`) while the
        // hints still said "Google Chrome" made Google show a "verify you are not a robot" loop, and
        // the next applyWebPrefs saw a different UA and reloaded the page again.
        val sanitized = UserAgentSanitizer.sanitize(rawUserAgent)
        settings.userAgentString = sanitized
        val updated = UserAgentMetadataProvider.buildOrUpdateMetadata(
            currentMetadata = nativeMetadata,
            userAgent = sanitized,
            rawUserAgent = rawUserAgent,
        )
        // Chrome for Android sends an empty Sec-CH-UA-Model header.
        val chromeMeta = UserAgentMetadata.Builder(updated).setModel("").build()
        applyMetadata(settings, chromeMeta)
    }

    fun normalizeDomain(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        val host = if (trimmed.contains("://")) {
            runCatching { Uri.parse(trimmed).host.orEmpty() }.getOrDefault("")
        } else {
            trimmed.substringBefore('/').substringBefore(':').substringBefore('?')
        }.removePrefix("www.")
        if (host.isBlank() || !host.contains('.') || host.contains(' ')) return null
        return host
    }

    private fun save(context: Context, updated: Set<String>) {
        _domains.value = updated
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_DOMAINS, updated)
            .apply()
    }
}
