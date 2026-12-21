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
        if (type == "ping" || type == "pong" || type == "heartbeat" ||
            type == "heartbeat_ack" || type == "bridge_connected" ||
            type == "device_hello_ack" || type == "hello_ack" ||
            type == "connected" || type == "ready"
        ) {
            return false
        }

        val parsed = when {
            method == "tools/call" -> parseJsonRpc(json)
            type == "tool_call" || json.has("call") || json.has("callId") -> parseToolCallShape(json)
            json.has("tool") || json.has("toolName") || json.has("action") -> parseDirectToolShape(json)
            else -> null
        } ?: return false

        if (parsed.connectorId != null) {
            AiConnectorStore.markConnectorVerifiedWorking(parsed.connectorId)
        } else {
            AiConnectorStore.markActiveConnectorVerifiedWorking()
        }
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
        val params = extractObject(json, "params") ?: return null
        val name = extractName(params) ?: return null
        val args = extractArgs(params)
        val callId = extractCallId(json) ?: extractCallId(params)
        return ParsedCall(
            rawId = callId ?: extractId(json),
            name = name,
            args = args,
            isBridgeCallId = callId != null,
            connectorId = extractConnectorId(json) ?: extractConnectorId(params),
        )
    }

    private fun parseToolCallShape(json: JSONObject): ParsedCall? {
        val call = extractObject(json, "call") ?: json
        val name = extractName(call) ?: extractName(json) ?: return null
        val args = extractArgs(call).let { if (it.length() == 0 && call !== json) extractArgs(json) else it }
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
        val name = extractName(json) ?: return null
        val args = extractArgs(json)
        val callId = extractCallId(json)
        return ParsedCall(
            rawId = callId ?: extractId(json),
            name = name,
            args = args,
            isBridgeCallId = callId != null,
            connectorId = extractConnectorId(json),
        )
    }

    private fun extractName(obj: JSONObject): String? {
        val candidates = listOf("name", "tool", "toolName", "tool_name", "action")
        for (key in candidates) {
            val value = obj.optString(key).trim()
            if (value.isNotEmpty() && !value.equals("tool_call", ignoreCase = true)) return value
        }
        return null
    }

    private fun extractArgs(obj: JSONObject): JSONObject {
        val keys = listOf("arguments", "args", "params", "input", "payload")
        for (key in keys) {
            extractObject(obj, key)?.let { return it }
        }
        return JSONObject()
    }

    /** Parses either a JSONObject or a JSON-encoded string representing an object. */
    internal fun extractObject(obj: JSONObject, key: String): JSONObject? {
        if (!obj.has(key) || obj.isNull(key)) return null
        obj.optJSONObject(key)?.let { return it }
        val raw = obj.optString(key).trim()
        if (raw.startsWith("{") && raw.endsWith("}")) {
            return runCatching { JSONObject(raw) }.getOrNull()
        }
        return null
    }

    private fun extractConnectorId(json: JSONObject): String? {
        val value = json.optString("connectorId").trim()
        return value.ifBlank { null }
    }

    private fun extractCallId(json: JSONObject): String? {
        val value = json.optString("callId").ifBlank { json.optString("call_id") }.trim()
        return value.ifBlank { null }
    }

    private fun extractId(json: JSONObject): Any? {
        if (!json.has("id") || json.isNull("id")) return null
        return json.opt("id")
    }
}
