package com.navai.browser.desktop

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.core.crypto.NavAiCrypto
import com.jestk.browser.engine.core.BrowserProxyConfig
import com.jestk.browser.proxy.DohPreset
import com.jestk.browser.proxy.LeakProtectionConfig
import com.jestk.browser.proxy.NetworkPrivacyProfile
import com.jestk.browser.sync.SyncBackendType
import com.jestk.browser.sync.SyncDataType
import com.jestk.browser.sync.SyncRecord
import com.jestk.browser.vault.VaultAutoLockTimeout
import com.jestk.browser.vault.VaultCredential
import org.junit.Test

class DesktopSyncVaultProxyTest {

    @Test
    fun `qr pairing enforces https expiry and deterministic sync merge`() {
        var now = 1_000L
        val sync = DesktopQrSyncCoordinator(clockMs = { now })
        val uri = sync.createPairingUri(
            backend = SyncBackendType.CLOUDFLARE_FREE,
            endpointUrl = "https://sync.example.com",
            pairingTokenHash = "sha256:abc123",
            ttlMs = 60_000L,
        )
        assertThat(sync.acceptPairingUri(uri).isSuccess).isTrue()
        now = 70_000L
        assertThat(sync.acceptPairingUri(uri).isFailure).isTrue()

        val local = listOf(SyncRecord("bm-1", SyncDataType.BOOKMARKS, "ct-old", updatedAt = 10L, deviceId = "win-1"))
        val remote = listOf(SyncRecord("bm-1", SyncDataType.BOOKMARKS, "ct-del", updatedAt = 10L, deletedAt = 20L, deviceId = "android-1"))
        val merged = sync.mergeWithRemote(local, remote)
        assertThat(merged.merged.single().isDeleted).isTrue()
        assertThat(merged.toApplyLocally).hasSize(1)
    }

    @Test
    fun `desktop vault stores only ciphertext enforces redaction and auto locks`() {
        var now = 0L
        val store = InMemoryWindowsVaultStore()
        val vault = DesktopVaultController(
            store = store,
            autoLockTimeout = VaultAutoLockTimeout.ONE_MINUTE,
            clockMs = { now },
        )
        val salt = NavAiCrypto.generateSalt()
        val key = NavAiCrypto.deriveKey("desktop-master-pass".toCharArray(), salt)
        val secret = "SuperSecret!99"
        val saved = vault.saveCredential(
            VaultCredential("cred-1", "https://example.com", "user@example.com", secret),
            key,
            salt,
        )
        assertThat(saved.encryptedBlob).doesNotContain(secret)
        val loaded = vault.loadCredential("cred-1", key)
        assertThat(loaded?.password).isEqualTo(secret)
        assertThat(loaded.toString()).doesNotContain(secret)

        now = 61_000L
        assertThat(vault.checkAutoLock()).isTrue()
        assertThat(runCatching { vault.loadCredential("cred-1", key) }.isFailure).isTrue()
    }

    @Test
    fun `desktop proxy bridge formats chromium flag resolves DoH and honors bypass and kill switch`() {
        val bridge = DesktopProxyBridge(
            NetworkPrivacyProfile(
                leakProtection = LeakProtectionConfig(blockWebRtcUdpLeaks = true, failClosedKillSwitch = true),
            ),
        )
        assertThat(bridge.toChromiumProxyFlag()).isNull()
        bridge.applyProxy(BrowserProxyConfig.ORBOT_LOCAL, workspaceId = "private")
        assertThat(bridge.toChromiumProxyFlag()).isEqualTo("--proxy-server=socks5://127.0.0.1:9050")
        assertThat(bridge.shouldBypassHost("http://127.0.0.1:8080/test")).isTrue()
        assertThat(bridge.shouldBypassHost("https://example.com")).isFalse()
        assertThat(bridge.profile.value.shouldBlockDirectConnection(proxyHealthy = false)).isTrue()

        bridge.updateDoh(DohPreset.QUAD9)
        assertThat(bridge.profile.value.resolvedDohUrl()).isEqualTo("https://dns.quad9.net/dns-query")
    }
}
