package com.jestk.browser.ai.tools

import org.json.JSONArray
import org.json.JSONObject

/**
 * Normalizes OpenAPI v1.4.0 request shapes (navaiId, textMatch, valueOrLabel, fields,
 * fill/dropdowns/clickNextId/clickNextText/actions, direction/amountPx) alongside legacy
 * selector/steps/value arguments so neither ChatGPT/Claude nor REST clients hit schema mismatches.
 */
internal object AiOpenApiCompat {

    /** Resolves an element selector from `selector` or `navaiId` (returns empty string if only textMatch is given). */
    fun resolveSelector(args: JSONObject): String {
        val direct = args.optString("selector").trim()
        if (direct.isNotEmpty()) return direct
        val navaiId = args.optString("navaiId").trim()
        if (navaiId.isNotEmpty()) {
            return if (navaiId.startsWith("#") || navaiId.startsWith(".") || navaiId.startsWith("[")) {
                navaiId
            } else {
                "[data-navai-id=\"$navaiId\"], #$navaiId"
            }
        }
        return ""
    }

    fun resolveNavaiId(args: JSONObject): String = args.optString("navaiId").trim()

    fun resolveTextMatch(args: JSONObject): String =
        args.optString("textMatch").ifBlank { args.optString("matchText") }.trim()

    fun hasAnyTarget(args: JSONObject): Boolean =
        resolveSelector(args).isNotEmpty() || resolveNavaiId(args).isNotEmpty() || resolveTextMatch(args).isNotEmpty()

    /** Resolves scroll parameters from either OpenAPI (`direction`, `amountPx`) or legacy (`to`, `deltaY`, `pixels`). */
    fun resolveScroll(args: JSONObject): Pair<String, Int> {
        val direction = args.optString("direction").trim().lowercase()
        val toLegacy = args.optString("to").trim().lowercase()
        val amount = args.optInt("amountPx", args.optInt("deltaY", args.optInt("pixels", 500)))
        val absAmount = kotlin.math.abs(amount).takeIf { it > 0 } ?: 500
        return when {
            toLegacy == "top" || direction == "top" -> "top" to 0
            toLegacy == "bottom" || direction == "bottom" -> "bottom" to 0
            direction == "up" -> "" to -absAmount
            direction == "down" -> "" to absAmount
            else -> "" to amount
        }
    }

    /** Resolves dropdown value from `valueOrLabel`, `value`, or first entry of `multiValues`. */
    fun resolveOptionValue(args: JSONObject): String {
        val direct = args.optString("valueOrLabel").ifBlank { args.optString("value") }.trim()
        if (direct.isNotEmpty()) return direct
        val multi = args.optJSONArray("multiValues")
        if (multi != null && multi.length() > 0) return multi.optString(0).trim()
        return ""
    }

    /** Extracts form fill array from OpenAPI `fields` or legacy `steps`, normalizing target keys. */
    fun normalizeFormFields(args: JSONObject): JSONArray? {
        val raw = args.optJSONArray("fields") ?: args.optJSONArray("steps") ?: return null
        val out = JSONArray()
        for (i in 0 until raw.length()) {
            val item = raw.optJSONObject(i) ?: continue
            val copy = JSONObject(item.toString())
            if (!copy.has("selector") || copy.optString("selector").isBlank()) {
                val sel = resolveSelector(copy)
                if (sel.isNotEmpty()) copy.put("selector", sel)
            }
            out.put(copy)
        }
        return out
    }

    /**
     * Converts OpenAPI `execute-step-plan` payload (`fill`, `dropdowns`, `clickNextId`,
     * `clickNextText`, `actions`) into a normalized ordered `steps` array when `steps` is omitted.
     */
    fun normalizeStepPlan(args: JSONObject): JSONArray? {
        args.optJSONArray("steps")?.let { return it }
        val steps = JSONArray()
        args.optJSONArray("fill")?.let { fillArr ->
            for (i in 0 until fillArr.length()) {
                val f = fillArr.optJSONObject(i) ?: continue
                val stepArgs = JSONObject(f.toString()).apply {
                    if (!has("text") && has("value")) put("text", optString("value"))
                }
                steps.put(JSONObject().put("tool", "type-text").put("arguments", stepArgs))
            }
        }
        args.optJSONArray("dropdowns")?.let { ddArr ->
            for (i in 0 until ddArr.length()) {
                val dd = ddArr.optJSONObject(i) ?: continue
                steps.put(JSONObject().put("tool", "select-option").put("arguments", JSONObject(dd.toString())))
            }
        }
        args.optJSONArray("actions")?.let { actArr ->
            for (i in 0 until actArr.length()) {
                val act = actArr.optJSONObject(i) ?: continue
                val rawType = act.optString("type").ifBlank { act.optString("tool").ifBlank { act.optString("action") } }
                val mappedTool = when (rawType.trim().lowercase()) {
                    "fill", "type", "type-text" -> "type-text"
                    "click", "tap", "click-target" -> "click-target"
                    "select", "dropdown", "select-option" -> "select-option"
                    "scroll", "scroll-page" -> "scroll-page"
                    "scroll-to", "scroll-to-element" -> "scroll-to-element"
                    "key", "press", "press-key" -> "press-key"
                    "wait", "wait-for-condition" -> "wait-for-condition"
                    else -> rawType
                }
                val stepArgs = act.optJSONObject("arguments") ?: JSONObject(act.toString()).apply {
                    if (mappedTool == "type-text" && !has("text") && has("value")) put("text", optString("value"))
                    if (mappedTool == "select-option" && !has("valueOrLabel") && has("option")) put("valueOrLabel", optString("option"))
                }
                steps.put(JSONObject().put("tool", mappedTool).put("arguments", stepArgs))
            }
        }
        val clickNextId = args.optString("clickNextId").trim()
        val clickNextText = args.optString("clickNextText").trim()
        if (clickNextId.isNotEmpty() || clickNextText.isNotEmpty()) {
            val clickArgs = JSONObject()
            if (clickNextId.isNotEmpty()) clickArgs.put("navaiId", clickNextId)
            if (clickNextText.isNotEmpty()) clickArgs.put("textMatch", clickNextText)
            steps.put(JSONObject().put("tool", "click-target").put("arguments", clickArgs))
        }
        val hasAnyPlanKey = args.has("fill") || args.has("dropdowns") || args.has("actions") ||
            args.has("clickNextId") || args.has("clickNextText")
        return if (steps.length() > 0 || hasAnyPlanKey) steps else null
    }
}
