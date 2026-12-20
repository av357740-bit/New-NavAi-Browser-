package com.jestk.browser.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * HTTP REST helpers for the deployed NavAI Cloudflare bridge:
 * - GET /api/device/ping
 * - POST /api/device/connectors/create
 * - GET /api/device/connectors/list
 * - DELETE /api/device/connectors/{id}
 * - POST /api/v1/browser/list-tabs
 */
internal object AiBridgeHttp {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun pairDevice(identity: AiDeviceKeyStore.DeviceIdentity): AiBridgeClient.BridgeResult<Boolean> {
        val request = Request.Builder()
            .url(AiProtocolConstants.CONNECTOR_ENDPOINT + AiProtocolConstants.PING_PATH)
            .header("X-Device-Id", identity.deviceId)
            .header("X-Device-Secret", identity.deviceSecret)
            .get()
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val preview = response.body?.string().orEmpty().take(400)
                if (response.isSuccessful) {
                    AiBridgeClient.BridgeResult.Success(true, response.code, preview)
                } else {
                    AiBridgeClient.BridgeResult.Failure(mapHttpError(response.code, preview), response.code, preview)
                }
            }
        } catch (e: IOException) {
            AiBridgeClient.BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    fun createConnector(
        identity: AiDeviceKeyStore.DeviceIdentity,
        label: String,
        providerLabel: String,
    ): AiBridgeClient.BridgeResult<AiBridgeClient.CreatedConnector> {
        val ping = pairDevice(identity)
        if (ping is AiBridgeClient.BridgeResult.Failure) return ping

        val payload = JSONObject()
            .put("label", label.ifBlank { "NavAI Connector" })
            .put("provider", providerLabel.ifBlank { "custom" })
            .toString()

        val request = Request.Builder()
            .url(AiProtocolConstants.CONNECTOR_ENDPOINT + AiProtocolConstants.CONNECTORS_CREATE_PATH)
            .header("X-Device-Id", identity.deviceId)
            .header("X-Device-Secret", identity.deviceSecret)
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                // Read and parse the FULL body before any diagnostic truncation.
                val fullBody = response.body?.string().orEmpty()
                if (!response.isSuccessful && response.code != 201) {
                    val preview = fullBody.take(600)
                    return AiBridgeClient.BridgeResult.Failure(mapHttpError(response.code, preview), response.code, preview)
                }
                val json = runCatching { JSONObject(fullBody) }.getOrNull()
                    ?: return AiBridgeClient.BridgeResult.Failure(AiBridgeErrorKind.UNKNOWN, response.code, fullBody.take(600))
                val nested = json.optJSONObject("connector") ?: json
                val token = nested.optString("token")
                    .ifBlank { nested.optString("bearerToken") }
                    .ifBlank { json.optString("token") }
                if (!AiProtocolConstants.isValidBridgeToken(token)) {
                    return AiBridgeClient.BridgeResult.Failure(
                        AiBridgeErrorKind.TOKEN_REJECTED,
                        response.code,
                        sanitizeBody(fullBody, token).take(600),
                    )
                }
                val connectorId = nested.optString("id")
                    .ifBlank { nested.optString("connectorId") }
                    .ifBlank { null }
                val stateTag = nested.optString("state").ifBlank { nested.optString("status", "active") }
                val state = AiConnectorLifecycleState.fromTag(stateTag)
                AiBridgeClient.BridgeResult.Success(
                    AiBridgeClient.CreatedConnector(bridgeConnectorId = connectorId, token = token, state = state),
                    response.code,
                    sanitizeBody(fullBody, token).take(600),
                )
            }
        } catch (e: IOException) {
            AiBridgeClient.BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    fun listConnectors(identity: AiDeviceKeyStore.DeviceIdentity): AiBridgeClient.BridgeResult<List<JSONObject>> {
        val request = Request.Builder()
            .url(AiProtocolConstants.CONNECTOR_ENDPOINT + AiProtocolConstants.CONNECTORS_LIST_PATH)
            .header("X-Device-Id", identity.deviceId)
            .header("X-Device-Secret", identity.deviceSecret)
            .get()
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val fullBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val preview = fullBody.take(400)
                    return AiBridgeClient.BridgeResult.Failure(mapHttpError(response.code, preview), response.code, preview)
                }
                val array = runCatching {
                    val trimmed = fullBody.trim()
                    if (trimmed.startsWith("[")) JSONArray(trimmed)
                    else JSONObject(trimmed).optJSONArray("connectors") ?: JSONArray()
                }.getOrNull() ?: return AiBridgeClient.BridgeResult.Failure(
                    AiBridgeErrorKind.UNKNOWN,
                    response.code,
                    fullBody.take(400),
                )
                val items = buildList {
                    for (i in 0 until array.length()) array.optJSONObject(i)?.let(::add)
                }
                AiBridgeClient.BridgeResult.Success(items, response.code, fullBody.take(400))
            }
        } catch (e: IOException) {
            AiBridgeClient.BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    fun revokeConnector(
        identity: AiDeviceKeyStore.DeviceIdentity,
        bridgeConnectorId: String?,
    ): AiBridgeClient.BridgeResult<Boolean> {
        if (bridgeConnectorId.isNullOrBlank()) return AiBridgeClient.BridgeResult.Success(true, 200, "")
        val encodedId = URLEncoder.encode(bridgeConnectorId, "UTF-8")
        val request = Request.Builder()
            .url("${AiProtocolConstants.CONNECTOR_ENDPOINT}${AiProtocolConstants.CONNECTORS_PATH}/$encodedId")
            .header("X-Device-Id", identity.deviceId)
            .header("X-Device-Secret", identity.deviceSecret)
            .delete()
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(300)
                if (response.isSuccessful || response.code == 404) {
                    AiBridgeClient.BridgeResult.Success(true, response.code, body)
                } else {
                    AiBridgeClient.BridgeResult.Failure(mapHttpError(response.code, body), response.code, body)
                }
            }
        } catch (e: IOException) {
            AiBridgeClient.BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    /** Real authenticated probe: calls POST /api/v1/browser/list-tabs with {}. */
    fun testAuthenticatedConnection(token: String?): AiBridgeClient.BridgeResult<String> {
        if (token.isNullOrBlank()) return AiBridgeClient.BridgeResult.Failure(AiBridgeErrorKind.NO_TOKEN)
        if (!AiProtocolConstants.isValidBridgeToken(token)) {
            return AiBridgeClient.BridgeResult.Failure(AiBridgeErrorKind.TOKEN_REJECTED, rawBody = "Token format mismatch")
        }
        val request = Request.Builder()
            .url(AiProtocolConstants.CONNECTOR_ENDPOINT + AiProtocolConstants.LIST_TABS_PATH)
            .header("Authorization", "Bearer ${token.trim()}")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val fullBody = response.body?.string().orEmpty()
                val sanitized = sanitizeBody(fullBody, token).take(500)
                if (response.isSuccessful) {
                    AiBridgeClient.BridgeResult.Success(sanitized, response.code, sanitized)
                } else {
                    AiBridgeClient.BridgeResult.Failure(mapHttpError(response.code, sanitized), response.code, sanitized)
                }
            }
        } catch (e: IOException) {
            AiBridgeClient.BridgeResult.Failure(AiBridgeErrorKind.NETWORK_ERROR, rawBody = e.javaClass.simpleName)
        }
    }

    fun mapHttpError(statusCode: Int, body: String): AiBridgeErrorKind {
        val lower = body.lowercase()
        return when {
            statusCode == 401 || statusCode == 403 -> {
                if (lower.contains("revoked")) AiBridgeErrorKind.TOKEN_REVOKED
                else if (lower.contains("unpaired") || lower.contains("device")) AiBridgeErrorKind.DEVICE_NOT_PAIRED
                else AiBridgeErrorKind.TOKEN_REJECTED
            }
            statusCode == 502 || statusCode == 503 || statusCode == 504 -> AiBridgeErrorKind.PHONE_OFFLINE
            lower.contains("not connected") || lower.contains("offline") -> AiBridgeErrorKind.PHONE_OFFLINE
            else -> AiBridgeErrorKind.UNKNOWN
        }
    }

    private fun sanitizeBody(body: String, token: String): String =
        if (token.isNotBlank()) body.replace(token, "[redacted]") else body
}
