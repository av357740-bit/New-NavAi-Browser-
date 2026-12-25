package com.navai.browser.desktop

import com.jestk.browser.engine.core.BrowserProxyBridge
import com.jestk.browser.engine.core.BrowserProxyConfig
import com.jestk.browser.engine.core.BrowserProxyScheme
import com.jestk.browser.proxy.DohPreset
import com.jestk.browser.proxy.NetworkPrivacyProfile
import com.jestk.browser.proxy.ProxyBypassPolicy
import com.jestk.browser.sync.DevicePairingPayload
import com.jestk.browser.sync.SyncBackendType
import com.jestk.browser.sync.SyncConflictResolver
import com.jestk.browser.sync.SyncMergeResult
import com.jestk.browser.sync.SyncRecord
import com.jestk.browser.vault.EncryptedVaultEntry
import com.jestk.browser.vault.VaultAutoLockTimeout
import com.jestk.browser.vault.VaultCredential
import com.jestk.browser.vault.VaultSecurity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates Android <-> Windows `.exe` QR pairing and zero-knowledge E2EE record merging
 * using the shared `:core-shared` sync contracts (W-PR #6).
 */
class DesktopQrSyncCoordinator(
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    fun createPairingUri(
        backend: SyncBackendType,
        endpointUrl: String,
        pairingTokenHash: String,
        ttlMs: Long = DEFAULT_PAIRING_TTL_MS,
    ): String {
        val payload = DevicePairingPayload(
            backend = backend,
            endpointUrl = endpointUrl,
            pairingTokenHash = pairingTokenHash,
            expiresAtEpochMs = clockMs() + ttlMs,
        )
        return payload.toQrUri()
    }

    fun acceptPairingUri(uri: String): Result<DevicePairingPayload> =
        DevicePairingPayload.parseQrUri(uri).mapCatching { payload ->
            check(!payload.isExpired(clockMs())) { "Pairing QR code has expired" }
            payload
        }

    fun mergeWithRemote(
        local: List<SyncRecord>,
        remote: List<SyncRecord>,
    ): SyncMergeResult = SyncConflictResolver.merge(local, remote)

    companion object {
        const val DEFAULT_PAIRING_TTL_MS: Long = 5 * 60_000L
    }
}

/**
 * Windows Credential Manager / Keyring storage contract holding ONLY ciphertext
 * [EncryptedVaultEntry] blobs (zero plaintext passwords on disk).
 */
interface DesktopCredentialStore {
    fun putEncrypted(entry: EncryptedVaultEntry)
    fun getEncrypted(id: String): EncryptedVaultEntry?
    fun delete(id: String): Boolean
    fun listEntries(): List<EncryptedVaultEntry>
}

/** Pure-JVM ciphertext-only store used by tests and in-memory desktop sessions. */
class InMemoryWindowsVaultStore : DesktopCredentialStore {
    private val entries = ConcurrentHashMap<String, EncryptedVaultEntry>()

    override fun putEncrypted(entry: EncryptedVaultEntry) {
        entries[entry.id] = entry
    }

    override fun getEncrypted(id: String): EncryptedVaultEntry? = entries[id]

    override fun delete(id: String): Boolean = entries.remove(id) != null

    override fun listEntries(): List<EncryptedVaultEntry> =
        entries.values.filterNot { it.isDeleted }.sortedBy { it.id }
}

/** High-level desktop vault controller enforcing auto-lock timeout and ciphertext-only persistence. */
class DesktopVaultController(
    private val store: DesktopCredentialStore,
    private val autoLockTimeout: VaultAutoLockTimeout = VaultAutoLockTimeout.FIVE_MINUTES,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private var lastActivityMs: Long = clockMs()
    var isLocked: Boolean = false
        private set

    fun saveCredential(credential: VaultCredential, key: ByteArray, salt: ByteArray): EncryptedVaultEntry {
        ensureUnlocked()
        val encrypted = VaultSecurity.encryptEntry(credential, key, salt)
        store.putEncrypted(encrypted)
        lastActivityMs = clockMs()
        return encrypted
    }

    fun loadCredential(id: String, key: ByteArray): VaultCredential? {
        ensureUnlocked()
        val entry = store.getEncrypted(id) ?: return null
        if (entry.isDeleted) return null
        lastActivityMs = clockMs()
        return VaultSecurity.decryptEntry(entry, key)
    }

    fun checkAutoLock(screenTurnedOff: Boolean = false): Boolean {
        val elapsed = (clockMs() - lastActivityMs).coerceAtLeast(0L)
        if (autoLockTimeout.shouldLock(elapsed, screenTurnedOff)) {
            isLocked = true
        }
        return isLocked
    }

    fun unlock() {
        isLocked = false
        lastActivityMs = clockMs()
    }

    private fun ensureUnlocked() {
        check(!isLocked) { "Desktop vault is locked" }
    }
}

/**
 * Desktop implementation of [BrowserProxyBridge] supporting HTTP/HTTPS/SOCKS5/Orbot, HTTPS-only
 * DoH presets, bypass hosts, and fail-closed kill switch.
 */
class DesktopProxyBridge(
    initialProfile: NetworkPrivacyProfile = NetworkPrivacyProfile(),
) : BrowserProxyBridge {
    private val _currentConfig = MutableStateFlow(initialProfile.proxy)
    override val currentConfig: StateFlow<BrowserProxyConfig?> = _currentConfig.asStateFlow()

    private val _profile = MutableStateFlow(initialProfile)
    val profile: StateFlow<NetworkPrivacyProfile> = _profile.asStateFlow()

    override fun applyProxy(config: BrowserProxyConfig, workspaceId: String?) {
        require(config.isValid()) { "Invalid proxy configuration: ${config.host}:${config.port}" }
        _currentConfig.value = config
        _profile.value = _profile.value.copy(workspaceId = workspaceId, proxy = config)
    }

    override fun clearProxy(workspaceId: String?) {
        _currentConfig.value = null
        _profile.value = _profile.value.copy(workspaceId = workspaceId, proxy = null)
    }

    fun updateDoh(preset: DohPreset, customUrl: String? = null) {
        _profile.value = _profile.value.copy(dohPreset = preset, customDohUrl = customUrl)
    }

    fun shouldBypassHost(hostOrUrl: String?): Boolean {
        val bypass = _currentConfig.value?.bypassHosts ?: ProxyBypassPolicy.DEFAULT_BYPASS_HOSTS
        return ProxyBypassPolicy.shouldBypass(hostOrUrl, bypass)
    }

    /** Formats the active proxy as a WebView2/Chromium `--proxy-server=...` flag, if configured. */
    fun toChromiumProxyFlag(): String? {
        val cfg = _currentConfig.value?.takeIf { it.isValid() } ?: return null
        val scheme = when (cfg.scheme) {
            BrowserProxyScheme.HTTP -> "http"
            BrowserProxyScheme.HTTPS -> "https"
            BrowserProxyScheme.SOCKS5 -> "socks5"
        }
        return "--proxy-server=$scheme://${cfg.host}:${cfg.port}"
    }
}
