package com.jestk.browser.core.crypto

import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Versioned zero-knowledge encrypted envelope safe to store on any untrusted ₹0 sync backend.
 * Pure Kotlin / standard JVM APIs only — zero `android.*` imports for future Windows `.exe` reuse.
 */
data class EncryptedEnvelope(
    val version: Int = NavAiCrypto.ENVELOPE_VERSION,
    val kdfAlgorithm: String = NavAiCrypto.KDF_PBKDF2_SHA256,
    val kdfIterations: Int = NavAiCrypto.DEFAULT_PBKDF2_ITERATIONS,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String,
) {
    /** Compact wire string (`v1:alg:iter:salt:iv:cipher`) that avoids platform JSON dependencies. */
    fun encode(): String =
        listOf(
            "v$version",
            kdfAlgorithm,
            kdfIterations.toString(),
            saltBase64,
            ivBase64,
            ciphertextBase64,
        ).joinToString(":")

    companion object {
        fun decode(raw: String): EncryptedEnvelope {
            val parts = raw.split(':')
            require(parts.size == 6 && parts[0].startsWith("v")) { "Invalid encrypted envelope format" }
            val version = parts[0].removePrefix("v").toIntOrNull()
                ?: throw IllegalArgumentException("Invalid envelope version")
            val iterations = parts[2].toIntOrNull()?.takeIf { it >= NavAiCrypto.MIN_PBKDF2_ITERATIONS }
                ?: throw IllegalArgumentException("Invalid KDF iterations")
            return EncryptedEnvelope(
                version = version,
                kdfAlgorithm = parts[1],
                kdfIterations = iterations,
                saltBase64 = parts[3],
                ivBase64 = parts[4],
                ciphertextBase64 = parts[5],
            )
        }
    }
}

/**
 * Pure Kotlin AES-256-GCM + PBKDF2-HMAC-SHA256 cryptographic core shared by Android and future
 * desktop builds (Phase 13 / Phase 15 foundation). Zero paid SDKs, zero telemetry.
 */
object NavAiCrypto {
    const val ENVELOPE_VERSION = 1
    const val KDF_PBKDF2_SHA256 = "PBKDF2WithHmacSHA256"
    const val KEY_LENGTH_BYTES = 32
    const val GCM_IV_LENGTH_BYTES = 12
    const val GCM_TAG_LENGTH_BITS = 128
    const val SALT_LENGTH_BYTES = 16
    const val DEFAULT_PBKDF2_ITERATIONS = 120_000
    const val MIN_PBKDF2_ITERATIONS = 10_000

    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    fun generateSalt(lengthBytes: Int = SALT_LENGTH_BYTES): ByteArray {
        require(lengthBytes >= SALT_LENGTH_BYTES) { "Salt must be at least $SALT_LENGTH_BYTES bytes" }
        return ByteArray(lengthBytes).also { secureRandom.nextBytes(it) }
    }

    /** Derives a 256-bit symmetric key from a user passphrase and random salt. */
    fun deriveKey(
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    ): ByteArray {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        require(salt.size >= SALT_LENGTH_BYTES) { "Salt must be at least $SALT_LENGTH_BYTES bytes" }
        require(iterations >= MIN_PBKDF2_ITERATIONS) { "Iterations must be >= $MIN_PBKDF2_ITERATIONS" }
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_LENGTH_BYTES * 8)
        return try {
            SecretKeyFactory.getInstance(KDF_PBKDF2_SHA256).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Encrypts [plaintext] using AES-256-GCM with a fresh random 12-byte IV on every call. */
    fun encryptAesGcm(
        plaintext: ByteArray,
        key: ByteArray,
        salt: ByteArray = ByteArray(SALT_LENGTH_BYTES),
        aad: ByteArray = ByteArray(0),
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    ): EncryptedEnvelope {
        require(key.size == KEY_LENGTH_BYTES) { "Key must be $KEY_LENGTH_BYTES bytes (AES-256)" }
        val iv = ByteArray(GCM_IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv),
        )
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintext)
        val encoder = Base64.getEncoder()
        return EncryptedEnvelope(
            version = ENVELOPE_VERSION,
            kdfAlgorithm = KDF_PBKDF2_SHA256,
            kdfIterations = iterations,
            saltBase64 = encoder.encodeToString(salt),
            ivBase64 = encoder.encodeToString(iv),
            ciphertextBase64 = encoder.encodeToString(ciphertext),
        )
    }

    /** Decrypts and authenticates [envelope]. Throws on wrong key, modified AAD, or tampered bytes. */
    fun decryptAesGcm(
        envelope: EncryptedEnvelope,
        key: ByteArray,
        aad: ByteArray = ByteArray(0),
    ): ByteArray {
        require(key.size == KEY_LENGTH_BYTES) { "Key must be $KEY_LENGTH_BYTES bytes (AES-256)" }
        require(envelope.version == ENVELOPE_VERSION) { "Unsupported envelope version: ${envelope.version}" }
        val decoder = Base64.getDecoder()
        val iv = decoder.decode(envelope.ivBase64)
        require(iv.size == GCM_IV_LENGTH_BYTES) { "Invalid GCM IV length" }
        val ciphertext = decoder.decode(envelope.ciphertextBase64)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv),
        )
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }

    /** Encrypts a UTF-8 JSON/text payload into a compact wire-safe string. */
    fun encryptString(plaintext: String, key: ByteArray, salt: ByteArray, aad: String = ""): String =
        encryptAesGcm(
            plaintext = plaintext.toByteArray(StandardCharsets.UTF_8),
            key = key,
            salt = salt,
            aad = aad.toByteArray(StandardCharsets.UTF_8),
        ).encode()

    /** Decrypts a compact wire-safe string produced by [encryptString]. */
    fun decryptString(encodedEnvelope: String, key: ByteArray, aad: String = ""): String =
        String(
            decryptAesGcm(
                envelope = EncryptedEnvelope.decode(encodedEnvelope),
                key = key,
                aad = aad.toByteArray(StandardCharsets.UTF_8),
            ),
            StandardCharsets.UTF_8,
        )

    /** Generates a human-printable 8x4 recovery key (32 chars from unambiguous alphabet). */
    fun generateRecoveryKey(): String {
        val raw = buildString(32) {
            repeat(32) {
                append(RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.length)])
            }
        }
        return raw.chunked(4).joinToString("-")
    }
}
