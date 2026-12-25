package com.jestk.browser.vault

import com.jestk.browser.core.crypto.NavAiCrypto
import java.security.SecureRandom
import kotlin.math.log2

/** Auto-lock timeout choices for the encrypted Password Vault (Phase 15 / Q29). */
enum class VaultAutoLockTimeout(val durationMs: Long?) {
    IMMEDIATE(0L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(5 * 60_000L),
    FIFTEEN_MINUTES(15 * 60_000L),
    ON_SCREEN_OFF(null),
    ;

    fun shouldLock(elapsedMs: Long, screenTurnedOff: Boolean): Boolean = when {
        this == IMMEDIATE -> true
        screenTurnedOff -> true
        durationMs != null -> elapsedMs >= durationMs
        else -> false
    }
}

/** User choice preventing popup collisions between built-in vault and Bitwarden/Proton Pass. */
enum class AutofillProviderMode {
    NAVAI_VAULT,
    EXTENSION_MANAGER,
    DISABLED,
}

/** Password strength buckets displayed in the Vault UI. */
enum class PasswordStrength {
    WEAK,
    FAIR,
    STRONG,
    VERY_STRONG,
}

/** Ciphertext-only vault record safe for Room DB storage or E2EE cloud sync (zero plaintext!). */
data class EncryptedVaultEntry(
    val id: String,
    val encryptedBlob: String,
    val updatedAt: Long,
    val deletedAt: Long? = null,
) {
    val isDeleted: Boolean get() = deletedAt != null && deletedAt >= updatedAt
}

/** Decrypted in-memory credential (never written to DB, logs, or clipboard without auto-clear). */
data class VaultCredential(
    val id: String,
    val siteUrl: String,
    val username: String,
    val password: String,
    val notes: String = "",
    val folder: String = "",
    val updatedAt: Long = 0L,
) {
    override fun toString(): String =
        "VaultCredential(id=$id, siteUrl=$siteUrl, username=$username, password=[REDACTED])"
}

/**
 * Pure Kotlin Password Vault crypto serializer, strong password generator, strength meter,
 * and 30-second clipboard clear policy (zero `android.*` imports — Windows `.exe` ready!).
 */
object VaultSecurity {
    const val CLIPBOARD_AUTO_CLEAR_MS = 30_000L
    const val DEFAULT_PASSWORD_LENGTH = 20
    const val MIN_PASSWORD_LENGTH = 12
    const val MAX_PASSWORD_LENGTH = 64

    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#$%^&*-_=+?"
    private const val FIELD_SEP = "\u001F"
    private val random = SecureRandom()

    /** Encrypts [credential] into a ciphertext-only [EncryptedVaultEntry] using AES-256-GCM. */
    fun encryptEntry(
        credential: VaultCredential,
        key: ByteArray,
        salt: ByteArray,
    ): EncryptedVaultEntry {
        val packed = listOf(
            credential.siteUrl,
            credential.username,
            credential.password,
            credential.notes,
            credential.folder,
            credential.updatedAt.toString(),
        ).joinToString(FIELD_SEP)
        val ciphertext = NavAiCrypto.encryptString(packed, key, salt, aad = credential.id)
        return EncryptedVaultEntry(
            id = credential.id,
            encryptedBlob = ciphertext,
            updatedAt = credential.updatedAt,
        )
    }

    /** Decrypts [entry] verifying the entry ID as GCM Additional Authenticated Data (AAD). */
    fun decryptEntry(entry: EncryptedVaultEntry, key: ByteArray): VaultCredential {
        val packed = NavAiCrypto.decryptString(entry.encryptedBlob, key, aad = entry.id)
        val parts = packed.split(FIELD_SEP)
        require(parts.size == 6) { "Corrupted vault entry payload" }
        return VaultCredential(
            id = entry.id,
            siteUrl = parts[0],
            username = parts[1],
            password = parts[2],
            notes = parts[3],
            folder = parts[4],
            updatedAt = parts[5].toLongOrNull() ?: entry.updatedAt,
        )
    }

    /** Generates a cryptographically strong password guaranteeing each enabled character class. */
    fun generatePassword(
        length: Int = DEFAULT_PASSWORD_LENGTH,
        includeUppercase: Boolean = true,
        includeDigits: Boolean = true,
        includeSymbols: Boolean = true,
    ): String {
        val safeLen = length.coerceIn(MIN_PASSWORD_LENGTH, MAX_PASSWORD_LENGTH)
        val required = mutableListOf(LOWER[random.nextInt(LOWER.length)])
        val pool = StringBuilder(LOWER)
        if (includeUppercase) {
            pool.append(UPPER)
            required.add(UPPER[random.nextInt(UPPER.length)])
        }
        if (includeDigits) {
            pool.append(DIGITS)
            required.add(DIGITS[random.nextInt(DIGITS.length)])
        }
        if (includeSymbols) {
            pool.append(SYMBOLS)
            required.add(SYMBOLS[random.nextInt(SYMBOLS.length)])
        }
        val chars = CharArray(safeLen)
        for (i in required.indices) {
            chars[i] = required[i]
        }
        for (i in required.size until safeLen) {
            chars[i] = pool[random.nextInt(pool.length)]
        }
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    /** Estimates entropy-based strength without ever logging or persisting the password. */
    fun evaluateStrength(password: String): PasswordStrength {
        if (password.length < 8) return PasswordStrength.WEAK
        var poolSize = 0
        if (password.any { it in 'a'..'z' }) poolSize += 26
        if (password.any { it in 'A'..'Z' }) poolSize += 26
        if (password.any { it in '0'..'9' }) poolSize += 10
        if (password.any { !it.isLetterOrDigit() }) poolSize += 32
        val entropyBits = if (poolSize == 0) 0.0 else password.length * log2(poolSize.toDouble())
        return when {
            entropyBits >= 80.0 -> PasswordStrength.VERY_STRONG
            entropyBits >= 60.0 -> PasswordStrength.STRONG
            entropyBits >= 40.0 -> PasswordStrength.FAIR
            else -> PasswordStrength.WEAK
        }
    }

    /** True when a copied secret has exceeded [CLIPBOARD_AUTO_CLEAR_MS] (30s) and must be wiped. */
    fun shouldClearClipboard(copiedAtEpochMs: Long, nowEpochMs: Long): Boolean =
        copiedAtEpochMs > 0L && nowEpochMs - copiedAtEpochMs >= CLIPBOARD_AUTO_CLEAR_MS
}
