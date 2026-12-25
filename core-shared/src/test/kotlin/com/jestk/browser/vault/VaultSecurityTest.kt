package com.jestk.browser.vault

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.core.crypto.NavAiCrypto
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import javax.crypto.AEADBadTagException

class VaultSecurityTest {

    @Test
    fun encryptAndDecrypt_storesOnlyCiphertextRedactsToStringAndBindsEntryId() {
        val salt = NavAiCrypto.generateSalt()
        val key = NavAiCrypto.deriveKey("vault-master-pass".toCharArray(), salt, iterations = 10_000)
        val cred = VaultCredential(
            id = "entry-1",
            siteUrl = "https://github.com/login",
            username = "owner@example.com",
            password = "SuperSecretPassword!99",
            notes = "2FA backup",
            folder = "Work",
            updatedAt = 123456L,
        )

        assertThat(cred.toString()).doesNotContain("SuperSecretPassword!99")
        assertThat(cred.toString()).contains("[REDACTED]")

        val encrypted = VaultSecurity.encryptEntry(cred, key, salt)
        assertThat(encrypted.encryptedBlob).doesNotContain("SuperSecretPassword!99")
        assertThat(encrypted.encryptedBlob).doesNotContain("owner@example.com")

        val decrypted = VaultSecurity.decryptEntry(encrypted, key)
        assertThat(decrypted).isEqualTo(cred)

        val swappedId = encrypted.copy(id = "entry-2")
        assertThrows(AEADBadTagException::class.java) {
            VaultSecurity.decryptEntry(swappedId, key)
        }
    }

    @Test
    fun generatorAndStrengthMeter_produceStrongPasswords() {
        val pwd = VaultSecurity.generatePassword(length = 24)
        assertThat(pwd).hasLength(24)
        assertThat(pwd.any { it.isLowerCase() }).isTrue()
        assertThat(pwd.any { it.isUpperCase() }).isTrue()
        assertThat(pwd.any { it.isDigit() }).isTrue()
        assertThat(pwd.any { !it.isLetterOrDigit() }).isTrue()
        assertThat(VaultSecurity.evaluateStrength(pwd)).isEqualTo(PasswordStrength.VERY_STRONG)
        assertThat(VaultSecurity.evaluateStrength("1234")).isEqualTo(PasswordStrength.WEAK)
    }

    @Test
    fun autoLockAndClipboardPolicies_enforceTimeoutAnd30sWipe() {
        assertThat(VaultAutoLockTimeout.IMMEDIATE.shouldLock(elapsedMs = 0L, screenTurnedOff = false)).isTrue()
        assertThat(VaultAutoLockTimeout.FIVE_MINUTES.shouldLock(elapsedMs = 10_000L, screenTurnedOff = false)).isFalse()
        assertThat(VaultAutoLockTimeout.FIVE_MINUTES.shouldLock(elapsedMs = 300_000L, screenTurnedOff = false)).isTrue()
        assertThat(VaultAutoLockTimeout.ON_SCREEN_OFF.shouldLock(elapsedMs = 999_999L, screenTurnedOff = false)).isFalse()
        assertThat(VaultAutoLockTimeout.ON_SCREEN_OFF.shouldLock(elapsedMs = 1L, screenTurnedOff = true)).isTrue()

        assertThat(VaultSecurity.shouldClearClipboard(1_000L, 30_999L)).isFalse()
        assertThat(VaultSecurity.shouldClearClipboard(1_000L, 31_000L)).isTrue()
    }

    @Test
    fun vaultPackage_containsZeroAndroidImportsForWindowsReuse() {
        val file = File("src/main/kotlin/com/jestk/browser/vault/VaultSecurity.kt")
        assertThat(file.exists()).isTrue()
        assertThat(file.readText()).doesNotContain("import android.")
    }
}
