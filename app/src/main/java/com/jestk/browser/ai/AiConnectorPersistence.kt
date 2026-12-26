package com.jestk.browser.ai

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Serializes and deserializes connector profiles for encrypted Keystore storage.
 * Enforces strict revoke semantics:
 * - REVOKED rows are preserved with an empty token so the UI shows them as grey rows.
 * - Any token whose SHA-256 hash is in `revokedHashes` is forced to REVOKED and wiped.
 */
internal object AiConnectorPersistence {

    fun serialize(list: List<AiConnectorProfile>): String {
        val arr = JSONArray()
        list.forEach { item ->
            val safeToken = if (item.state == AiConnectorLifecycleState.REVOKED) "" else item.token
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("providerLabel", item.providerLabel)
                    .put("token", safeToken)
                    .put("bridgeConnectorId", item.bridgeConnectorId ?: "")
                    .put("state", item.state.tag)
                    .put("lastUsedAtMs", item.lastUsedAtMs ?: -1L)
                    .put("enabled", item.enabled && item.state != AiConnectorLifecycleState.REVOKED)
                    .put("isActive", item.isActive && item.state != AiConnectorLifecycleState.REVOKED)
                    .put("callCount", item.callCount.coerceAtLeast(0L)),
            )
        }
        return arr.toString()
    }

    fun parse(raw: String?, revokedHashes: Set<String>): List<AiConnectorProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawState = AiConnectorLifecycleState.fromTag(obj.optString("state"))
                    val rawToken = obj.optString("token")
                    val used = obj.optLong("lastUsedAtMs", -1L).takeIf { it > 0L }
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val name = obj.optString("name", "Connector")
                    val provider = obj.optString("providerLabel", "Custom AI")
                    val bridgeId = obj.optString("bridgeConnectorId").ifBlank { null }
                    val callCount = obj.optLong("callCount", 0L).coerceAtLeast(0L)

                    val isHashRevoked = rawToken.isNotBlank() &&
                        revokedHashes.contains(AiDeviceKeyStore.hashToken(rawToken))

                    if (rawState == AiConnectorLifecycleState.REVOKED || isHashRevoked) {
                        add(
                            AiConnectorProfile(
                                id = id,
                                name = name,
                                providerLabel = provider,
                                token = "",
                                bridgeConnectorId = bridgeId,
                                state = AiConnectorLifecycleState.REVOKED,
                                lastUsedAtMs = used,
                                enabled = false,
                                isActive = false,
                                callCount = callCount,
                            ),
                        )
                        continue
                    }

                    if (!AiProtocolConstants.isValidBridgeToken(rawToken)) continue
                    add(
                        AiConnectorProfile(
                            id = id,
                            name = name,
                            providerLabel = provider,
                            token = rawToken,
                            bridgeConnectorId = bridgeId,
                            state = rawState,
                            lastUsedAtMs = used,
                            enabled = obj.optBoolean("enabled", true),
                            isActive = obj.optBoolean("isActive", false),
                            callCount = callCount,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
