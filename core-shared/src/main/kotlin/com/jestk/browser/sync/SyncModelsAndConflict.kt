package com.jestk.browser.sync

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Individually toggleable zero-knowledge sync data buckets (Phase 13 / Q27). */
enum class SyncDataType {
    BOOKMARKS,
    WORKSPACES,
    HISTORY,
    SITE_ZOOM,
    SETTINGS,
    SEARCH_ENGINES,
    EXTENSIONS,
    PASSWORD_VAULT,
}

/** Pluggable ₹0 cloud sync backends (user-owned, zero telemetry). */
enum class SyncBackendType(val key: String) {
    CLOUDFLARE_FREE("cloudflare"),
    WEBDAV("webdav"),
    GOOGLE_DRIVE_APPDATA("gdrive_appdata"),
    ;

    companion object {
        fun fromKey(raw: String?): SyncBackendType =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: CLOUDFLARE_FREE
    }
}

/** Encrypted record with tombstone delete support for conflict-free multi-device sync (Q27). */
data class SyncRecord(
    val id: String,
    val type: SyncDataType,
    val encryptedPayload: String,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val deviceId: String,
) {
    val isDeleted: Boolean get() = deletedAt != null && deletedAt >= updatedAt
    val effectiveTimestamp: Long get() = maxOf(updatedAt, deletedAt ?: Long.MIN_VALUE)
}

/** Outcome of merging local and remote encrypted sync records. */
data class SyncMergeResult(
    val merged: List<SyncRecord>,
    val toUpload: List<SyncRecord>,
    val toApplyLocally: List<SyncRecord>,
    val conflictsResolved: Int,
)

/**
 * Pure Kotlin deterministic Last-Write-Wins conflict resolver with tombstone delete propagation.
 * Ties break lexicographically by `deviceId` so Android and Windows `.exe` always converge identically.
 */
object SyncConflictResolver {
    fun merge(
        local: List<SyncRecord>,
        remote: List<SyncRecord>,
    ): SyncMergeResult {
        val localMap = local.associateBy { it.key() }
        val remoteMap = remote.associateBy { it.key() }
        val allKeys = (localMap.keys + remoteMap.keys).sorted()

        val merged = ArrayList<SyncRecord>(allKeys.size)
        val toUpload = mutableListOf<SyncRecord>()
        val toApplyLocally = mutableListOf<SyncRecord>()
        var conflicts = 0

        for (key in allKeys) {
            val l = localMap[key]
            val r = remoteMap[key]
            when {
                l != null && r == null -> {
                    merged.add(l)
                    toUpload.add(l)
                }
                l == null && r != null -> {
                    merged.add(r)
                    toApplyLocally.add(r)
                }
                l != null && r != null -> {
                    val winner = pickWinner(l, r)
                    merged.add(winner)
                    if (l != r) {
                        conflicts++
                        if (winner === l) toUpload.add(l) else toApplyLocally.add(r)
                    }
                }
            }
        }
        return SyncMergeResult(
            merged = merged,
            toUpload = toUpload,
            toApplyLocally = toApplyLocally,
            conflictsResolved = conflicts,
        )
    }

    private fun pickWinner(local: SyncRecord, remote: SyncRecord): SyncRecord {
        val lTime = local.effectiveTimestamp
        val rTime = remote.effectiveTimestamp
        return when {
            lTime > rTime -> local
            rTime > lTime -> remote
            local.deviceId >= remote.deviceId -> local
            else -> remote
        }
    }

    private fun SyncRecord.key(): String = "${type.name}:$id"
}

/** Pluggable ₹0 backend contract storing only opaque ciphertext envelopes. */
interface SyncBackendClient {
    val backendType: SyncBackendType
    suspend fun pushRecords(records: List<SyncRecord>): Result<Int>
    suspend fun pullRecordsSince(sinceEpochMs: Long): Result<List<SyncRecord>>
}

/**
 * QR device-pairing payload linking Android and future Windows `.exe`.
 * NEVER carries a raw passphrase or decryption key — only HTTPS endpoint + short-lived pairing hash.
 */
data class DevicePairingPayload(
    val backend: SyncBackendType,
    val endpointUrl: String,
    val pairingTokenHash: String,
    val expiresAtEpochMs: Long,
) {
    fun isExpired(nowEpochMs: Long): Boolean = nowEpochMs >= expiresAtEpochMs

    fun toQrUri(): String {
        require(endpointUrl.startsWith("https://", ignoreCase = true)) {
            "Sync endpoint must use HTTPS"
        }
        require(pairingTokenHash.isNotBlank()) { "Pairing token hash must not be blank" }
        val encodedEndpoint = URLEncoder.encode(endpointUrl, StandardCharsets.UTF_8.name())
        val encodedHash = URLEncoder.encode(pairingTokenHash, StandardCharsets.UTF_8.name())
        return "navai-sync://pair?backend=${backend.key}&endpoint=$encodedEndpoint&hash=$encodedHash&exp=$expiresAtEpochMs"
    }

    companion object {
        fun parseQrUri(uri: String): Result<DevicePairingPayload> = runCatching {
            require(uri.startsWith("navai-sync://pair?")) { "Invalid pairing scheme" }
            val params = uri.substringAfter("?").split("&").associate { pair ->
                val idx = pair.indexOf('=')
                require(idx > 0) { "Malformed pairing parameter" }
                val k = pair.substring(0, idx)
                val v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                k to v
            }
            val endpoint = params["endpoint"].orEmpty()
            require(endpoint.startsWith("https://", ignoreCase = true)) {
                "Sync endpoint must use HTTPS"
            }
            val hash = params["hash"].orEmpty()
            require(hash.isNotBlank()) { "Missing pairing token hash" }
            val exp = params["exp"]?.toLongOrNull()
                ?: throw IllegalArgumentException("Missing pairing expiry")
            DevicePairingPayload(
                backend = SyncBackendType.fromKey(params["backend"]),
                endpointUrl = endpoint,
                pairingTokenHash = hash,
                expiresAtEpochMs = exp,
            )
        }
    }
}
