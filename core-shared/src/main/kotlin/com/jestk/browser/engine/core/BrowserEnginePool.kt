package com.jestk.browser.engine.core

import kotlinx.coroutines.flow.StateFlow

/** Browsing data buckets cleared atomically by [BrowserEnginePool.clearBrowsingData]. */
enum class BrowserClearDataFlag {
    COOKIES,
    CACHE,
    SITE_STORAGE,
    PERMISSIONS,
    HISTORY,
}

/**
 * Engine-agnostic pool owning live tab controllers across workspaces and incognito sessions.
 * Pure Kotlin contract ready for both Android and future desktop targets.
 */
interface BrowserEnginePool {
    val engineType: BrowserEngineType
    val loadedTabIds: StateFlow<Set<String>>

    fun getOrCreate(
        tabId: String,
        workspaceId: String?,
        isIncognito: Boolean,
    ): BrowserTabController

    fun get(tabId: String): BrowserTabController?
    fun remove(tabId: String, keepState: Boolean = true)
    fun trimMemory(level: Int)
    fun saveAllStates()
    fun clearAll()
    suspend fun clearBrowsingData(flags: Set<BrowserClearDataFlag>)
}

/** Engine-agnostic cookie store bridge replacing direct android.webkit.CookieManager usage. */
interface BrowserCookieBridge {
    suspend fun getCookies(url: String, isIncognito: Boolean): String?
    suspend fun setCookie(url: String, cookieHeader: String, isIncognito: Boolean)
    suspend fun clearCookies(isIncognito: Boolean)
}

/**
 * Engine-agnostic message bridge for AI automation, translate, reader, and page helpers.
 * Avoids raw `loadUri("javascript:...")` loops on GeckoView and keeps the JS contract portable.
 */
interface PageScriptBridge {
    suspend fun sendCommand(
        tabId: String,
        action: String,
        payloadJson: String,
    ): Result<String>
}

/** Supported user-configured proxy schemes (zero paid servers). */
enum class BrowserProxyScheme {
    HTTP,
    HTTPS,
    SOCKS5,
}

/** Immutable global or per-workspace proxy configuration. */
data class BrowserProxyConfig(
    val scheme: BrowserProxyScheme,
    val host: String,
    val port: Int,
    val bypassHosts: List<String> = emptyList(),
    val killSwitchEnabled: Boolean = false,
) {
    /** True only when host is non-blank and TCP port is in valid range 1..65535. */
    fun isValid(): Boolean = host.isNotBlank() && port in 1..65535

    companion object {
        /** One-tap local Orbot/Tor SOCKS5 preset (free, user-run). */
        val ORBOT_LOCAL: BrowserProxyConfig = BrowserProxyConfig(
            scheme = BrowserProxyScheme.SOCKS5,
            host = "127.0.0.1",
            port = 9050,
            bypassHosts = listOf("localhost", "127.0.0.1"),
        )
    }
}

/** Engine-agnostic proxy controller contract (implemented in Phase 14). */
interface BrowserProxyBridge {
    val currentConfig: StateFlow<BrowserProxyConfig?>
    fun applyProxy(config: BrowserProxyConfig, workspaceId: String? = null)
    fun clearProxy(workspaceId: String? = null)
}
