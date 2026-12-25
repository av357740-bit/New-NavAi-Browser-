package com.jestk.browser.proxy

import com.jestk.browser.engine.core.BrowserProxyConfig
import com.jestk.browser.engine.core.BrowserProxyScheme
import java.util.Locale

/** DNS-over-HTTPS presets (100% free, zero paid relays). */
enum class DohPreset(val url: String?) {
    SYSTEM_DEFAULT(null),
    CLOUDFLARE("https://cloudflare-dns.com/dns-query"),
    QUAD9("https://dns.quad9.net/dns-query"),
    ADGUARD("https://dns.adguard-dns.com/dns-query"),
    CUSTOM(null),
    ;

    fun resolveUrl(customUrl: String?): String? = when (this) {
        SYSTEM_DEFAULT -> null
        CUSTOM -> customUrl?.trim()?.takeIf { DohValidator.isValidHttpsDohUrl(it) }
        else -> url
    }
}

/** Validates custom DNS-over-HTTPS endpoints strictly requiring HTTPS. */
object DohValidator {
    fun isValidHttpsDohUrl(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val afterScheme = trimmed.substringAfter("://")
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':')
        return host.contains('.') && host.none { it.isWhitespace() }
    }
}

/** WebRTC IP leak & fail-closed kill-switch configuration (Phase 14 / Q28). */
data class LeakProtectionConfig(
    val blockWebRtcUdpLeaks: Boolean = true,
    val failClosedKillSwitch: Boolean = false,
)

/**
 * Global or per-workspace proxy, DoH, and leak-protection bundle.
 * Pure Kotlin (zero `android.*` imports) for Android and future Windows `.exe` reuse.
 */
data class NetworkPrivacyProfile(
    val workspaceId: String? = null,
    val proxy: BrowserProxyConfig? = null,
    val dohPreset: DohPreset = DohPreset.SYSTEM_DEFAULT,
    val customDohUrl: String? = null,
    val leakProtection: LeakProtectionConfig = LeakProtectionConfig(),
) {
    fun resolvedDohUrl(): String? = dohPreset.resolveUrl(customDohUrl)

    fun isProxyActive(): Boolean = proxy?.isValid() == true

    /** When Kill Switch is ON and proxy is configured but invalid/offline, refuse direct connections. */
    fun shouldBlockDirectConnection(proxyHealthy: Boolean): Boolean =
        leakProtection.failClosedKillSwitch && proxy != null && !proxyHealthy

    companion object {
        val ORBOT_DEFAULT: NetworkPrivacyProfile = NetworkPrivacyProfile(
            proxy = BrowserProxyConfig.ORBOT_LOCAL,
            dohPreset = DohPreset.SYSTEM_DEFAULT,
            leakProtection = LeakProtectionConfig(
                blockWebRtcUdpLeaks = true,
                failClosedKillSwitch = true,
            ),
        )

        fun httpProxy(
            host: String,
            port: Int,
            bypassHosts: List<String> = ProxyBypassPolicy.DEFAULT_BYPASS_HOSTS,
            killSwitch: Boolean = false,
        ): BrowserProxyConfig = BrowserProxyConfig(
            scheme = BrowserProxyScheme.HTTP,
            host = host.trim(),
            port = port,
            bypassHosts = bypassHosts,
            killSwitchEnabled = killSwitch,
        )
    }
}

/** Evaluates host/domain bypass rules (`localhost`, `127.0.0.1`, `.local`, banking suffixes). */
object ProxyBypassPolicy {
    val DEFAULT_BYPASS_HOSTS: List<String> = listOf(
        "localhost",
        "127.0.0.1",
        ".local",
    )

    fun shouldBypass(hostOrUrl: String?, bypassHosts: List<String>): Boolean {
        val host = extractHost(hostOrUrl) ?: return false
        if (host.isEmpty()) return false
        return bypassHosts.any { rawRule ->
            val rule = rawRule.trim().lowercase(Locale.US)
            when {
                rule.isEmpty() -> false
                rule.startsWith("*.") -> {
                    val suffix = rule.removePrefix("*")
                    host.endsWith(suffix) && host.length > suffix.length
                }
                rule.startsWith(".") -> host.endsWith(rule) && host.length > rule.length
                else -> host == rule || host.endsWith(".$rule")
            }
        }
    }

    private fun extractHost(raw: String?): String? {
        val trimmed = raw?.trim()?.lowercase(Locale.US).orEmpty()
        if (trimmed.isEmpty()) return null
        val withoutScheme = if ("://" in trimmed) trimmed.substringAfter("://") else trimmed
        return withoutScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
            .substringBefore(':')
            .trimEnd('.')
    }
}
