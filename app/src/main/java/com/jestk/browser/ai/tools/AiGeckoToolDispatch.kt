package com.jestk.browser.ai.tools

import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiGeckoBridgeHost
import com.jestk.browser.ai.ToolExecutionException
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared GeckoView `navai-bridge` dispatch helpers for form/input/media/wait tools.
 * Always preserves real error classes (`gecko_bridge_unavailable` is NEVER disguised as `selector_not_found`).
 */
internal object AiGeckoToolDispatch {

    fun classifyError(err: Throwable, fallbackCode: String = "selector_not_found"): String {
        val msg = err.message.orEmpty().lowercase()
        return when {
            msg.contains("gecko_bridge_unavailable") ||
                msg.contains("bridge_not_connected") ||
                msg.contains("bridge_disconnected") ||
                msg.contains("bridge_detached") ||
                msg.contains("bridge_timeout") ||
                msg.contains("port_connect_timeout") -> "gecko_bridge_unavailable"
            msg.contains("challenge_page_blocked") || msg.contains("sensitive") -> "needs_human"
            msg.contains("element_not_found") || msg.contains("option_not_found") -> "selector_not_found"
            else -> fallbackCode
        }
    }

    suspend fun fillForm(tabId: String, fields: JSONArray): JSONObject {
        AiActionBannerController.show("Filling form")
        val payload = JSONObject().put("fields", fields)
        val raw = AiGeckoBridgeHost.sendDomAction(tabId, "fill_form", payload).getOrElse { err ->
            throw ToolExecutionException(classifyError(err, "tool_error"), "GeckoView form fill failed: ${err.message}")
        }
        val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("filled", 0) }
        AiToolHelpers.publishTargetObject(obj.optJSONObject("target"), "Filling form")
        return obj.put("success", true).put("engine", "geckoview")
    }

    suspend fun selectOption(tabId: String, selector: String, navaiId: String, textMatch: String, value: String): JSONObject {
        val payload = JSONObject().put("valueOrLabel", value)
        if (selector.isNotBlank()) payload.put("selector", selector)
        if (navaiId.isNotBlank()) payload.put("navaiId", navaiId)
        if (textMatch.isNotBlank()) payload.put("textMatch", textMatch)
        val raw = AiGeckoBridgeHost.sendDomAction(tabId, "select_option", payload).getOrElse { err ->
            throw ToolExecutionException(classifyError(err), "GeckoView select failed: ${err.message}")
        }
        val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        AiToolHelpers.publishTargetObject(obj.optJSONObject("target"), "Selecting option")
        return obj.put("engine", "geckoview")
    }

    suspend fun setValue(tabId: String, selector: String, navaiId: String, textMatch: String, value: String): JSONObject {
        val payload = JSONObject().put("value", value)
        if (selector.isNotBlank()) payload.put("selector", selector)
        if (navaiId.isNotBlank()) payload.put("navaiId", navaiId)
        if (textMatch.isNotBlank()) payload.put("textMatch", textMatch)
        val raw = AiGeckoBridgeHost.sendDomAction(tabId, "set_value", payload).getOrElse { err ->
            throw ToolExecutionException(classifyError(err), "GeckoView set value failed: ${err.message}")
        }
        val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        AiToolHelpers.publishTargetObject(obj.optJSONObject("target"), "Setting value")
        return obj.put("engine", "geckoview")
    }

    suspend fun pressKey(tabId: String, args: JSONObject, selector: String, navaiId: String): JSONObject {
        val payload = JSONObject()
            .put("key", args.optString("key"))
            .put("ctrl", args.optBoolean("ctrl", false))
            .put("shift", args.optBoolean("shift", false))
            .put("alt", args.optBoolean("alt", false))
        if (selector.isNotBlank()) payload.put("selector", selector)
        if (navaiId.isNotBlank()) payload.put("navaiId", navaiId)
        val raw = AiGeckoBridgeHost.sendDomAction(tabId, "press_key", payload).getOrElse { err ->
            throw ToolExecutionException(classifyError(err, "tool_error"), "GeckoView press key failed: ${err.message}")
        }
        return runCatching { JSONObject(raw).put("engine", "geckoview") }
            .getOrElse { JSONObject().put("ok", true).put("engine", "geckoview") }
    }

    suspend fun waitForCondition(rawId: Any?, tabId: String, args: JSONObject, selector: String): JSONObject {
        val state = args.optString("state", "visible").lowercase()
        val textAppears = args.optString("textAppears").ifBlank { args.optString("text") }
        val textDisappears = args.optString("textDisappears")
        val urlContains = args.optString("urlContains")
        val timeoutMs = args.optLong("timeoutMs", 15_000L).coerceIn(500L, 42_000L)
        val payload = JSONObject().put("state", state)
        if (selector.isNotBlank()) payload.put("selector", selector)
        if (textAppears.isNotBlank()) payload.put("textAppears", textAppears)
        if (textDisappears.isNotBlank()) payload.put("textDisappears", textDisappears)
        if (urlContains.isNotBlank()) payload.put("urlContains", urlContains)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            AiToolHelpers.pausePoint(rawId)
            val raw = AiGeckoBridgeHost.sendDomAction(tabId, "check_condition", payload).getOrElse { err ->
                throw ToolExecutionException(classifyError(err, "gecko_bridge_unavailable"), "GeckoView wait failed: ${err.message}")
            }
            if (runCatching { JSONObject(raw).optBoolean("matched", false) }.getOrDefault(false)) {
                return JSONObject().put("matched", true).put("state", state).put("engine", "geckoview")
            }
            delay(300L)
        }
        throw ToolExecutionException("timeout_wait-for-condition", "Condition not met within ${timeoutMs}ms")
    }

    suspend fun controlMedia(tabId: String, action: String, volume: Double, seekSec: Double, rawValue: Double): JSONObject {
        val payload = JSONObject().put("action", action)
        if (rawValue.isFinite() && rawValue >= 0.0) payload.put("value", rawValue)
        if (volume >= 0.0) payload.put("volume", volume)
        if (seekSec >= 0.0) payload.put("seek", seekSec)
        val raw = AiGeckoBridgeHost.sendDomAction(tabId, "control_media", payload).getOrElse { err ->
            throw ToolExecutionException(classifyError(err), "GeckoView media control failed: ${err.message}")
        }
        return runCatching { JSONObject(raw).put("engine", "geckoview") }
            .getOrElse { JSONObject().put("ok", true).put("engine", "geckoview") }
    }
}
