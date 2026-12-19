package com.jestk.browser.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware/OS-backed AES-256-GCM storage for the NavAI device identity, connector list,
 * and SHA-256 hashes of revoked tokens (prevents silent resurrection after revoke).
 * Zero extra dependencies; uses Android Keystore directly (minSdk 26+).
 */
internal object AiDeviceKeyStore {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "navai_ai_device_master_key"
    private const val PREFS_NAME = "navai_ai_device_secure"
    private const val KEY_DEVICE_ID = "device_id_enc"
    private const val KEY_DEVICE_SECRET = "device_secret_enc"
    private const val KEY_CONNECTORS = "connectors_enc"
    private const val KEY_REVOKED_HASHES = "revoked_token_hashes_enc"
    private const val GCM_TAG_BITS = 128
    private const val IV_SEPARATOR = ":"

    data class DeviceIdentity(
        val deviceId: String,
        val deviceSecret: String,
    )

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val encrypted = Base64.encodeToString(
            cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)),
            Base64.NO_WRAP,
        )
        return "$iv$IV_SEPARATOR$encrypted"
    }

    private fun decrypt(payload: String?): String? {
        if (payload.isNullOrBlank()) return null
        val parts = payload.split(IV_SEPARATOR, limit = 2)
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    fun hashToken(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun getOrCreateIdentity(context: Context): DeviceIdentity {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingId = decrypt(prefs.getString(KEY_DEVICE_ID, null))
        val existingSecret = decrypt(prefs.getString(KEY_DEVICE_SECRET, null))
        if (!existingId.isNullOrBlank() && !existingSecret.isNullOrBlank()) {
            return DeviceIdentity(existingId, existingSecret)
        }

        val random = SecureRandom()
        val idBytes = ByteArray(3)
        val secretBytes = ByteArray(16)
        random.nextBytes(idBytes)
        random.nextBytes(secretBytes)
        val newId = "navai-" + idBytes.joinToString("") { "%02x".format(it) }
        val newSecret = secretBytes.joinToString("") { "%02x".format(it) }

        runCatching {
            prefs.edit()
                .putString(KEY_DEVICE_ID, encrypt(newId))
                .putString(KEY_DEVICE_SECRET, encrypt(newSecret))
                .apply()
        }
        return DeviceIdentity(newId, newSecret)
    }

    fun saveConnectorsJson(context: Context, json: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        runCatching {
            prefs.edit().putString(KEY_CONNECTORS, encrypt(json)).apply()
        }
    }

    fun loadConnectorsJson(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return decrypt(prefs.getString(KEY_CONNECTORS, null))
    }

    fun saveRevokedTokenHashes(context: Context, hashes: Set<String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        runCatching {
            prefs.edit().putString(KEY_REVOKED_HASHES, encrypt(hashes.joinToString(","))).apply()
        }
    }

    fun loadRevokedTokenHashes(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = decrypt(prefs.getString(KEY_REVOKED_HASHES, null)).orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    fun clearAll(context: Context) {
        // Intentionally keeps KEY_REVOKED_HASHES so revoked tokens cannot resurrect.
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CONNECTORS)
            .apply()
    }
}
