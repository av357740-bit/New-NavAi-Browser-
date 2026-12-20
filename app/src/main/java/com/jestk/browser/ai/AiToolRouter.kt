package com.jestk.browser.ai

import org.json.JSONObject

/**
 * Parses incoming WebSocket frames in all supported shapes, prioritizing the live
 * NavAI Cloudflare Bridge v1.4.0 protocol:
 * 1) `{ "type": "tool_call", "callId": "...", "name": "navai_...", "arguments": {...} }`
 * 2) `{ "id": ..., "tool": "...", "arguments": {...} }`
 * 3) JSON-RPC `{ "jsonrpc": "2.0", "id": ..., "method": "tools/call", "params": { "name": "...", "arguments": {...} } }`
 *
 * Returns true if the frame was recognized and dispatched as a tool call.
 */
internal object AiToolRouter {

    fun handle(rawFrame: String): Boolean {
        val json = runCatching { JSONObject(rawFrame) }.getOrNull() ?: return false
        val type = json.optString("type").lowercase()
        val method = json.optString("method").lowercase()

        // Ignore non-tool control frames already handled by AiBridgeClient.
        if (type == "ping" || type == "pong" || type == "heartbeat" || type == "bridge_connected" || type == "device_hello_ack") {
            return false
        }

        val parsed = when {
            method == "tools/call" -> parseJsonRpc(json)
            type == "tool_call" || json.has("call") || json.has("callId") -> parseToolCallShape(json)
            json.has("tool") -> parseDirectToolShape(json)
            else -> null
        } ?: return false

        parsed.connectorId?.let { AiConnectorStore.markConnectorVerifiedWorking(it) }
        AiToolExecutor.dispatch(
            rawId = parsed.rawId,
            toolName = parsed.name,
            args = parsed.args,
            isBridgeCallId = parsed.isBridgeCallId,
        )
        return true
    }

    private data class ParsedCall(
        val rawId: Any?,
        val name: String,
        val args: JSONObject,
        val isBridgeCallId: Boolean,
        val connectorId: String? = null,
    )

    private fun parseJsonRpc(json: JSONObject): ParsedCall? {
        val params = json.optJSONObject("params") ?: return null
        val name = params.optString("name").ifBlank { params.optString("tool") }
        if (name.isBlank()) return null
        val args = params.optJSONObject("arguments") ?: params.optJSONObject("args") ?: JSONObject()
        val callId = extractCallId(json)
        return ParsedCall(
            rawId = callId ?: extractId(json),
            name = name,
            args = args,
            isBridgeCallId = callId != null,
        )
    }

    private fun parseToolCallShape(json: JSONObject): ParsedCall? {
        val call = json.optJSONObject("call") ?: json
        val name = call.optString("name").ifBlank { call.optString("tool") }
        if (name.isBlank()) return null
        val args = call.optJSONObject("arguments")
            ?: call.optJSONObject("args")
            ?: call.optJSONObject("params")
            ?: JSONObject()
        val callId = extractCallId(json) ?: extractCallId(call)
        val fallbackId = extractId(json) ?: extractId(call)
        val connectorId = extractConnectorId(json) ?: extractConnectorId(call)
        return ParsedCall(
            rawId = callId ?: fallbackId,
            name = name,
            args = args,
            isBridgeCallId = callId != null,
            connectorId = connectorId,
        )
    }

    private fun parseDirectToolShape(json: JSONObject): ParsedCall? {
        val name = json.optString("tool")
        if (name.isBlank()) return null
        val args = json.optJSONObject("arguments")
            ?: json.optJSONObject("args")
            ?: json.optJSONObject("params")
            ?: JSONObject()
        val callId = extractCallId(json)
        return ParsedCall(
            rawId = callId ?: extractId(json),
            name = name,
            args = args,
            isBridgeCallId = callId != null,
            connectorId = extractConnectorId(json),
        )
    }

    private fun extractConnectorId(json: JSONObject): String? {
        val value = json.optString("connectorId").trim()
        return value.ifBlank { null }
    }

    private fun extractCallId(json: JSONObject): String? {
        val value = json.optString("callId").trim()
        return value.ifBlank { null }
    }

    private fun extractId(json: JSONObject): Any? {
        if (!json.has("id") || json.isNull("id")) return null
        return json.opt("id")
    }
}
