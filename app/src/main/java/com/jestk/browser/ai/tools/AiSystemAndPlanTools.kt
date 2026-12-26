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
        val allowed = setOf("play", "pause", "toggle", "mute", "unmute", "volume", "speed", "seek", "forward", "backward", "status")
        if (action !in allowed) {
            throw ToolExecutionException("invalid_arguments", "Unsupported media action: $action")
        }
        val rawValue = if (args.has("value") && !args.isNull("value")) args.optDouble("value", -1.0) else -1.0
        val rawVolume = args.optDouble("volume", rawValue)
        val volume = if (rawVolume.isFinite()) rawVolume.coerceIn(0.0, 1.0) else -1.0
        val rawSeek = args.optDouble("positionSec", args.optDouble("time", args.optDouble("seek", rawValue)))
        val seekSec = if (rawSeek.isFinite() && rawSeek >= 0.0) rawSeek else -1.0
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            return AiGeckoToolDispatch.controlMedia(tab.id, action, volume, seekSec, rawValue)
        }
        val mutateScript = """
            (function(){
              var m=document.querySelector('video,audio');
              if(!m) return JSON.stringify({ok:false,error:'selector_not_found'});
              if('$action'==='play'){ var pr=m.play(); if(pr&&pr.catch) pr.catch(function(){}); }
              else if('$action'==='pause') m.pause();
              else if('$action'==='toggle'){ if(m.paused){var p2=m.play();if(p2&&p2.catch)p2.catch(function(){});} else m.pause(); }
              else if('$action'==='mute') m.muted=true;
              else if('$action'==='unmute') m.muted=false;
              else if('$action'==='volume'&&$volume>=0) m.volume=Math.min(1,Math.max(0,$volume));
              else if('$action'==='speed'&&$rawValue>0) m.playbackRate=Math.min(4,Math.max(0.25,$rawValue));
              else if('$action'==='forward') m.currentTime=Math.min(isFinite(m.duration)?m.duration:(m.currentTime+10),m.currentTime+($seekSec>0?$seekSec:10));
              else if('$action'==='backward') m.currentTime=Math.max(0,m.currentTime-($seekSec>0?$seekSec:10));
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
            val matchCount = withContext(Dispatchers.Main.immediate) { gecko.findAllWithCount(query) }
            return JSONObject()
                .put("query", query)
                .put("matchCount", matchCount ?: JSONObject.NULL)
                .put("pending", matchCount == null)
                .put("engine", "geckoview")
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
        val attached = com.jestk.browser.ai.AiBrowserBridge.isAttached()
        return JSONObject()
            .put("epochMs", now.time)
            .put("iso", iso)
            .put("timezone", tz.id)
            .put("locale", Locale.getDefault().toLanguageTag())
            .put("browserAttached", attached)
    }

    suspend fun getBridgeHealth(@Suppress("UNUSED_PARAMETER") rawId: Any?, @Suppress("UNUSED_PARAMETER") args: JSONObject): JSONObject {
        val activeId = AiConnectorStore.connectors.value.firstOrNull { it.isActive && it.enabled }?.id
        val snap = AiBridgeClient.healthSnapshot(activeId)
        val diag = com.jestk.browser.ai.AiReliabilityCore.diagnosticsJson()
        val obj = JSONObject()
            .put("ok", snap.readyForTools)
            .put("online", snap.socketState == "connected" && snap.browserAttached)
            .put("readyForTools", snap.readyForTools)
            .put("bridgeReachable", snap.bridgeReachable)
            .put("socketState", snap.socketState)
            .put("extensionState", snap.extensionState)
            .put("geckoBridgeConnected", com.jestk.browser.ai.AiGeckoBridgeHost.isConnected())
            .put("geckoBridgeError", com.jestk.browser.ai.AiGeckoBridgeHost.lastEnsureError ?: JSONObject.NULL)
            .put("appState", snap.appState)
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
            .put("screenOn", com.jestk.browser.ai.AiReliabilityCore.isScreenOn())
            .put("activeEngine", snap.activeEngine)
            .put("capabilities", com.jestk.browser.ai.AiReliabilityCore.capabilitiesJson(snap.activeEngine))
            .put("activeTabId", snap.activeTabId ?: JSONObject.NULL)
            .put("tabCount", snap.tabCount)
            .put("recentCheckpoints", com.jestk.browser.ai.AiWorkflowCheckpoints.summaryJson())
        val dropDiag = AiBridgeClient.lastDropDiagnostics()
        dropDiag.keys().forEach { k -> obj.put(k, dropDiag.get(k)) }
        diag.keys().forEach { k -> obj.put(k, diag.get(k)) }
        return obj
    }

    suspend fun requestHumanStep(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val reason = HumanStepPause.PauseReason.fromTag(args.optString("reason"))
        val label = args.optString("label").ifBlank { args.optString("message") }.ifBlank { reason.tag }
        val selector = AiOpenApiCompat.resolveSelector(args).ifBlank { null }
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
        val steps = AiOpenApiCompat.normalizeStepPlan(args)
            ?: throw ToolExecutionException("invalid_arguments", "Provide steps or fill/dropdowns/clickNextId/clickNextText/actions")
        val maxSteps = steps.length().coerceAtMost(com.jestk.browser.ai.AiWorkflowCheckpoints.MAX_WORKFLOW_STEPS)
        val workflowId = args.optString("workflowId").ifBlank { "wf-${System.currentTimeMillis()}" }
        val existing = if (args.optBoolean("resume", false)) com.jestk.browser.ai.AiWorkflowCheckpoints.get(workflowId) else null
        val startIndex = existing?.nextStepIndex?.coerceIn(0, maxSteps)
            ?: args.optInt("startFromStep", 0).coerceIn(0, maxSteps)
        val results = JSONArray()
        for (i in startIndex until maxSteps) {
            AiToolHelpers.pausePoint(rawId)
            val step = steps.optJSONObject(i) ?: continue
            val toolName = step.optString("tool").ifBlank { step.optString("name").ifBlank { step.optString("action") } }
            val stepArgs = com.jestk.browser.ai.AiToolRouter.extractObject(step, "arguments")
                ?: com.jestk.browser.ai.AiToolRouter.extractObject(step, "args")
                ?: com.jestk.browser.ai.AiToolRouter.extractObject(step, "params")
                ?: JSONObject()
            val spec = AiToolRegistry.lookup(toolName)
                ?: return saveFailedCheckpoint(workflowId, maxSteps, i, toolName, "unsupported_tool: Unknown tool: $toolName", results)
            val missing = spec.requiredArgs.firstOrNull { !stepArgs.has(it) || stepArgs.isNull(it) }
            if (missing != null) {
                results.put(JSONObject().put("step", i).put("tool", toolName).put("ok", false).put("code", "invalid_arguments").put("message", "Missing required argument: $missing"))
                return saveFailedCheckpoint(workflowId, maxSteps, i, toolName, "invalid_arguments:$missing", results)
            }
            try {
                val res = spec.handler(rawId, stepArgs)
                results.put(JSONObject().put("step", i).put("tool", toolName).put("ok", true).put("result", res))
                com.jestk.browser.ai.AiWorkflowCheckpoints.save(
                    com.jestk.browser.ai.AiWorkflowCheckpoint(
                        workflowId = workflowId, totalSteps = maxSteps, nextStepIndex = i + 1,
                        completedSteps = i + 1, status = "running", lastTool = toolName,
                        lastError = null, updatedAtMs = System.currentTimeMillis(),
                    ),
                )
            } catch (e: ToolExecutionException) {
                results.put(JSONObject().put("step", i).put("tool", toolName).put("ok", false).put("code", e.code).put("message", e.message))
                return saveFailedCheckpoint(workflowId, maxSteps, i, toolName, "${e.code}:${e.message}", results)
            }
        }
        com.jestk.browser.ai.AiWorkflowCheckpoints.save(
            com.jestk.browser.ai.AiWorkflowCheckpoint(
                workflowId = workflowId, totalSteps = maxSteps, nextStepIndex = maxSteps,
                completedSteps = maxSteps, status = "completed", lastTool = null,
                lastError = null, updatedAtMs = System.currentTimeMillis(),
            ),
        )
        return JSONObject()
            .put("completed", true)
            .put("workflowId", workflowId)
            .put("resumedFromStep", startIndex)
            .put("totalSteps", maxSteps)
            .put("results", results)
    }

    private fun saveFailedCheckpoint(
        workflowId: String,
        totalSteps: Int,
        failedIndex: Int,
        toolName: String,
        error: String,
        results: JSONArray,
    ): JSONObject {
        com.jestk.browser.ai.AiWorkflowCheckpoints.save(
            com.jestk.browser.ai.AiWorkflowCheckpoint(
                workflowId = workflowId, totalSteps = totalSteps, nextStepIndex = failedIndex,
                completedSteps = failedIndex, status = "interrupted", lastTool = toolName,
                lastError = error, updatedAtMs = System.currentTimeMillis(),
            ),
        )
        return JSONObject()
            .put("completed", false)
            .put("workflowId", workflowId)
            .put("failedStep", failedIndex)
            .put("nextStepIndex", failedIndex)
            .put("error", error)
            .put("results", results)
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
