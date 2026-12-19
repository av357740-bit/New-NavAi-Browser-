package com.jestk.browser.ai

import org.json.JSONObject

/**
 * Parses incoming WebSocket frames in all three supported shapes:
 * 1) `{ "id": ..., "tool": "...", "arguments": {...} }`
 * 2) `{ "type": "tool_call", "id": ..., "name": "...", "arguments": {...} }`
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
            type == "tool_call" || json.has("call") -> parseToolCallShape(json)
            json.has("tool") -> parseDirectToolShape(json)
            else -> null
        } ?: return false

        AiToolExecutor.dispatch(parsed.rawId, parsed.name, parsed.args)
        return true
    }

    private data class ParsedCall(val rawId: Any?, val name: String, val args: JSONObject)

    private fun parseJsonRpc(json: JSONObject): ParsedCall? {
        val params = json.optJSONObject("params") ?: return null
        val name = params.optString("name").ifBlank { params.optString("tool") }
        if (name.isBlank()) return null
        val args = params.optJSONObject("arguments") ?: params.optJSONObject("args") ?: JSONObject()
        val id = extractId(json)
        return ParsedCall(id, name, args)
    }

    private fun parseToolCallShape(json: JSONObject): ParsedCall? {
        val call = json.optJSONObject("call") ?: json
        val name = call.optString("name").ifBlank { call.optString("tool") }
        if (name.isBlank()) return null
        val args = call.optJSONObject("arguments")
            ?: call.optJSONObject("args")
            ?: call.optJSONObject("params")
            ?: JSONObject()
        val id = extractId(json) ?: extractId(call)
        return ParsedCall(id, name, args)
    }

    private fun parseDirectToolShape(json: JSONObject): ParsedCall? {
        val name = json.optString("tool")
        if (name.isBlank()) return null
        val args = json.optJSONObject("arguments")
            ?: json.optJSONObject("args")
            ?: json.optJSONObject("params")
            ?: JSONObject()
        return ParsedCall(extractId(json), name, args)
    }

    private fun extractId(json: JSONObject): Any? {
        if (!json.has("id") || json.isNull("id")) return null
        return json.opt("id")
    }
}
