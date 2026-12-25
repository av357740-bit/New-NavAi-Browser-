package com.jestk.browser.ai.tools

import com.jestk.browser.ai.AiBridgeClient
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiToolRegistry
import com.jestk.browser.ai.HumanStepPause
import com.jestk.browser.ai.ToolExecutionException
import com.jestk.browser.ai.AiProtocolConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

/** Tools 26..32: Media control, find-in-page, clock/locale, health, human pause, step plan, clear highlights. */
internal object AiSystemAndPlanTools {

    suspend fun controlMedia(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val action = args.optString("action").lowercase()
        val allowed = setOf("play", "pause", "mute", "unmute", "volume", "seek", "status")
        if (action !in allowed) {
            throw ToolExecutionException("invalid_arguments", "Unsupported media action: $action")
        }
        val rawVolume = args.optDouble("volume", -1.0)
        val volume = if (rawVolume.isFinite()) rawVolume.coerceIn(0.0, 1.0) else -1.0
        val rawSeek = args.optDouble("positionSec", args.optDouble("time", args.optDouble("seek", -1.0)))
        val seekSec = if (rawSeek.isFinite() && rawSeek >= 0.0) rawSeek else -1.0
        val wv = AiToolHelpers.requireWebView(tabId)
        val mutateScript = """
            (function(){
              var m=document.querySelector('video,audio');
              if(!m) return JSON.stringify({ok:false,error:'selector_not_found'});
              if('$action'==='play'){ var pr=m.play(); if(pr&&pr.catch) pr.catch(function(){}); }
              else if('$action'==='pause') m.pause();
              else if('$action'==='mute') m.muted=true;
              else if('$action'==='unmute') m.muted=false;
              else if('$action'==='volume'&&$volume>=0) m.volume=Math.min(1,Math.max(0,$volume));
              else if('$action'==='seek'&&$seekSec>=0) m.currentTime=Math.max(0,isFinite(m.duration)?Math.min(m.duration,$seekSec):$seekSec);
              return JSON.stringify({ok:true});
            })();
        """.trimIndent()
        val initRes = runCatching { JSONObject(AiToolHelpers.evalJs(wv, mutateScript)) }.getOrElse { JSONObject() }
        if (!initRes.optBoolean("ok", false)) throw ToolExecutionException("selector_not_found", "No active media element found")
        if (action != "status") delay(80L)
        val readScript = """
            (function(){
              var m=document.querySelector('video,audio');
              if(!m) return JSON.stringify({ok:false,error:'selector_not_found'});
              return JSON.stringify({
                ok:true,
                action:'$action',
                status:m.paused?'paused':'playing',
                paused:m.paused,
                muted:m.muted,
                volume:Math.round((m.volume||0)*1000)/1000,
                currentTime:Math.round((m.currentTime||0)*100)/100,
                duration:isFinite(m.duration)?Math.round(m.duration*100)/100:null
              });
            })();
        """.trimIndent()
        return runCatching { JSONObject(AiToolHelpers.evalJs(wv, readScript)) }
            .getOrElse { throw ToolExecutionException("tool_error", "Could not read media state") }
    }

    suspend fun findInPage(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val query = args.optString("query").ifBlank { args.optString("text") }
        if (query.isBlank()) {
            throw ToolExecutionException("invalid_arguments", "Missing required argument: query (or text)")
        }
        val tab = AiToolHelpers.resolveTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val gecko = com.jestk.browser.ai.AiBrowserBridge.geckoControllerFor(tab.id)
                ?: throw ToolExecutionException("tab_missing", "No live WebView or GeckoView session for tab: ${tab.id}")
            withContext(Dispatchers.Main.immediate) { gecko.findAll(query) }
            return JSONObject().put("query", query).put("matchCount", -1).put("engine", "geckoview")
        }
        val count = withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Int> { cont ->
                wv.setFindListener { _, numberOfMatches, isDoneCounting ->
                    if (isDoneCounting && cont.isActive) {
                        wv.setFindListener(null)
                        cont.resume(numberOfMatches)
                    }
                }
                cont.invokeOnCancellation {
                    wv.post { wv.setFindListener(null) }
                }
                wv.findAllAsync(query)
            }
        }
        return JSONObject().put("query", query).put("matchCount", count).put("engine", "webview")
    }

    suspend fun getClockAndLocale(@Suppress("UNUSED_PARAMETER") rawId: Any?, @Suppress("UNUSED_PARAMETER") args: JSONObject): JSONObject {
        val now = Date()
        val tz = TimeZone.getDefault()
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply { timeZone = tz }.format(now)
        return JSONObject()
            .put("epochMs", now.time)
            .put("iso", iso)
            .put("timezone", tz.id)
            .put("locale", Locale.getDefault().toLanguageTag())
    }

    suspend fun getBridgeHealth(@Suppress("UNUSED_PARAMETER") rawId: Any?, @Suppress("UNUSED_PARAMETER") args: JSONObject): JSONObject {
        val activeId = AiConnectorStore.connectors.value.firstOrNull { it.isActive && it.enabled }?.id
        val snap = AiBridgeClient.healthSnapshot(activeId)
        return JSONObject()
            .put("socketState", snap.socketState)
            .put("isStale", snap.isStale)
            .put("lastFrameAtMs", snap.lastFrameAtMs ?: JSONObject.NULL)
            .put("lastFrameId", snap.lastFrameId ?: JSONObject.NULL)
            .put("lastRoundTripMs", snap.lastRoundTripMs ?: JSONObject.NULL)
            .put("framesReceived", snap.framesReceived)
            .put("framesAnswered", snap.framesAnswered)
            .put("activeConnectorId", snap.activeConnectorId ?: JSONObject.NULL)
            .put("uptimeMs", snap.uptimeMs)
            .put("reconnectAttempt", snap.reconnectAttempt)
            .put("totalReconnects", snap.totalReconnects)
            .put("totalDrops", snap.totalDrops)
            .put("browserAttached", snap.browserAttached)
            .put("activeEngine", snap.activeEngine)
            .put("activeTabId", snap.activeTabId ?: JSONObject.NULL)
            .put("tabCount", snap.tabCount)
    }

    suspend fun requestHumanStep(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val reason = HumanStepPause.PauseReason.fromTag(args.optString("reason"))
        val label = args.optString("label").ifBlank { reason.tag }
        val selector = args.optString("selector").ifBlank { null }
        val wv = runCatching { AiToolHelpers.requireWebView(args.optString("tabId").ifBlank { null }) }.getOrNull()
        val allowed = withTimeoutOrNull(AiProtocolConstants.MAX_PAUSE_HOLD_MS) {
            suspendCancellableCoroutine<Boolean> { cont ->
                HumanStepPause.triggerPause(
                    reason = reason,
                    selector = selector,
                    label = label,
                    onAllow = {
                        if (wv != null) wv.post { wv.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null) }
                        if (cont.isActive) cont.resume(true)
                    },
                    onStop = {
                        if (wv != null) wv.post { wv.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null) }
                        if (cont.isActive) cont.resume(false)
                    },
                )
                if (wv != null && !selector.isNullOrBlank()) {
                    wv.post { wv.evaluateJavascript(HumanStepPause.buildHighlightScript(selector), null) }
                }
            }
        }
        if (allowed == null) {
            if (wv != null) wv.post { wv.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null) }
            throw ToolExecutionException("needs_human", "Timed out waiting for owner approval: $label")
        }
        if (!allowed) throw ToolExecutionException("needs_human", "Owner declined human step: $label")
        return JSONObject().put("approved", true).put("reason", reason.tag)
    }

    suspend fun executeStepPlan(rawId: Any?, args: JSONObject): JSONObject {
        val steps = args.optJSONArray("steps") ?: throw ToolExecutionException("invalid_arguments", "steps must be an array")
        val results = JSONArray()
        for (i in 0 until steps.length()) {
            AiToolHelpers.pausePoint(rawId)
            val step = steps.optJSONObject(i) ?: continue
            val toolName = step.optString("tool").ifBlank { step.optString("name").ifBlank { step.optString("action") } }
            val stepArgs = com.jestk.browser.ai.AiToolRouter.extractObject(step, "arguments")
                ?: com.jestk.browser.ai.AiToolRouter.extractObject(step, "args")
                ?: com.jestk.browser.ai.AiToolRouter.extractObject(step, "params")
                ?: JSONObject()
            val spec = AiToolRegistry.lookup(toolName)
                ?: return JSONObject()
                    .put("completed", false)
                    .put("failedStep", i)
                    .put("error", "unsupported_tool")
                    .put("message", "Unknown tool: $toolName")
                    .put("results", results)
            val missing = spec.requiredArgs.firstOrNull { !stepArgs.has(it) || stepArgs.isNull(it) }
            if (missing != null) {
                results.put(JSONObject().put("step", i).put("tool", toolName).put("ok", false).put("code", "invalid_arguments").put("message", "Missing required argument: $missing"))
                return JSONObject().put("completed", false).put("failedStep", i).put("results", results)
            }
            try {
                val res = spec.handler(rawId, stepArgs)
                results.put(JSONObject().put("step", i).put("tool", toolName).put("ok", true).put("result", res))
            } catch (e: ToolExecutionException) {
                results.put(JSONObject().put("step", i).put("tool", toolName).put("ok", false).put("code", e.code).put("message", e.message))
                return JSONObject().put("completed", false).put("failedStep", i).put("results", results)
            }
        }
        return JSONObject().put("completed", true).put("results", results)
    }

    suspend fun clearHighlights(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val wv = runCatching { AiToolHelpers.requireWebView(args.optString("tabId").ifBlank { null }) }.getOrNull()
        if (wv != null) {
            AiToolHelpers.evalJs(wv, HumanStepPause.buildRemoveHighlightScript())
        }
        AiConnectorStore.clearVisualTarget()
        return JSONObject().put("cleared", true)
    }
}
