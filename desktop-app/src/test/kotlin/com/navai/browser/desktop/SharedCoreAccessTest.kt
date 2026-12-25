package com.navai.browser.desktop

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.core.crypto.NavAiCrypto
import com.jestk.browser.domain.model.SplitScreenState
import com.jestk.browser.engine.core.BrowserEngineType
import com.jestk.browser.proxy.DohPreset
import com.jestk.browser.vault.VaultSecurity
import org.junit.Test

/** Proves `:desktop-app` consumes all migrated pure-Kotlin core modules with zero Android runtime. */
class SharedCoreAccessTest {

    @Test
    fun `desktop module accesses crypto vault proxy split screen and engine contracts`() {
        val salt = NavAiCrypto.generateSalt()
        val key = NavAiCrypto.deriveKey(NavAiCrypto.generateRecoveryKey().toCharArray(), salt)
        val encrypted = NavAiCrypto.encryptString("navai-desktop-test", key, salt, "win")
        val decrypted = NavAiCrypto.decryptString(encrypted, key, "win")
        assertThat(decrypted).isEqualTo("navai-desktop-test")

        val generated = VaultSecurity.generatePassword(length = 20)
        assertThat(generated).hasLength(20)
        assertThat(DohPreset.CLOUDFLARE.url).startsWith("https://")
        assertThat(SplitScreenState().splitRatio).isEqualTo(0.5f)
        assertThat(BrowserEngineType.GECKOVIEW.storageKey).isEqualTo("geckoview")
    }
}
