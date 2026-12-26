package com.jestk.browser.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class ToolExecutionException(
    val code: String,
    override val message: String,
) : Exception(message)

/**
 * Runs tool handlers concurrently so a slow tool never delays replies to later frames.
 * Always responds with the exact same JSON-RPC `id` (number or string) and honors
 * hold-not-fail Pause/Resume (timeout clock freezes while paused, up to MAX_PAUSE_HOLD_MS).
 */
internal object AiToolExecutor {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Job>()
    @Volatile private var pendingStatusClear: Job? = null

    fun dispatch(
        rawId: Any?,
        toolName: String,
        args: JSONObject,
        isBridgeCallId: Boolean = false,
    ) {
        val idKey = rawId?.toString() ?: "no-id-${System.nanoTime()}"
        val spec = AiToolRegistry.lookup(toolName)
        if (spec == null) {
            sendError(rawId, AiReliabilityCore.ERR_UNSUPPORTED_TOOL, "Unknown tool: $toolName", isBridgeCallId)
            return
        }

        // Prevent duplicate side-effect execution when a caller or bridge retries the same callId.
        if (rawId != null) {
            val cached = AiReliabilityCore.reserveOrGetCached(idKey)
            if (cached != null) {
                if (cached == "__IN_PROGRESS__") {
                    sendError(rawId, AiReliabilityCore.ERR_DUPLICATE_IN_PROGRESS, "Request $idKey is already executing", isBridgeCallId)
                } else {
                    AiBridgeClient.sendJson(cached)
                    AiBridgeClient.recordFrameAnswered(idKey)
                }
                return
            }
        }

        val corrId = AiReliabilityCore.nextCorrelationId()
        val policy = AiReliabilityCore.policyFor(spec.name, spec.timeoutMs)
        pendingStatusClear?.cancel()
        pendingStatusClear = null

        val job = scope.launch {
            val startedAtMs = System.currentTimeMillis()
            var succeeded = false
            val appContext = AiBrowserBridge.appContext()
            AiAutomationService.acquireExecutionWakeLock(appContext, spec.timeoutMs + 5_000L)
            AiConnectorStore.beginWork()
            try {
                val appState = AiReliabilityCore.appLifecycleState()
                if (appState == AiAppLifecycleState.CLOSED || appState == AiAppLifecycleState.CLOSING) {
                    sendError(rawId, AiReliabilityCore.ERR_APP_CLOSED, "NavAI Browser is closed", isBridgeCallId, corrId)
                    return@launch
                }
                if (appState == AiAppLifecycleState.SCREEN_OFF) {
                    sendError(rawId, AiReliabilityCore.ERR_APP_CLOSED, "Device screen is off; NavAI Browser is unavailable", isBridgeCallId, corrId)
                    return@launch
                }
                val engine = AiBrowserBridge.activeEngineName()
                if (engine == "geckoview" && !policy.supportsGeckoView) {
                    sendError(
                        rawId,
                        AiReliabilityCore.ERR_UNSUPPORTED_ON_ENGINE,
                        "Tool ${spec.name} is not supported on geckoview engine yet",
                        isBridgeCallId,
                        corrId,
                    )
                    return@launch
                }

                // Honor hold-not-fail Pause BEFORE running the tool.
                val resumed = AiRunPauseController.awaitIfPaused(idKey)
                if (!resumed) {
                    sendError(rawId, AiReliabilityCore.ERR_TIMEOUT_PAUSED, "Paused hold ceiling exceeded", isBridgeCallId, corrId)
                    return@launch
                }

                for (req in spec.requiredArgs) {
                    if (!args.has(req) || args.isNull(req)) {
                        sendError(rawId, AiReliabilityCore.ERR_INVALID_ARGUMENTS, "Missing required argument: $req", isBridgeCallId, corrId)
                        return@launch
                    }
                }

                val label = AiStepLabelTable.labelFor(spec.name, args.optString("label").ifBlank { args.optString("selector") })
                AiStepStatusController.updateStep(spec.name, label)

                val result = executeWithSafeRetry(spec, rawId, args, policy)
                AiResumeChangeChecker.consumePendingDiff()?.let { diffNote ->
                    result.put("ownerEditedDuringPause", diffNote)
                    result.put("resumePriorityNote", "Owner modified the page while paused. Respect and inspect these changes first before continuing.")
                }
                result.put("corrId", corrId)
                result.put("appState", AiReliabilityCore.appLifecycleState().tag)
                val frame = sendResult(rawId, result, isBridgeCallId)
                if (rawId != null) AiReliabilityCore.completeCached(idKey, frame)
                AiConnectorStore.incrementActiveCallCount()
                succeeded = true
            } catch (e: ToolExecutionException) {
                if (rawId != null) AiReliabilityCore.releaseInProgress(idKey)
                sendError(rawId, e.code, e.message, isBridgeCallId, corrId)
            } catch (e: CancellationException) {
                if (rawId != null) AiReliabilityCore.releaseInProgress(idKey)
                throw e
            } catch (e: Exception) {
                if (rawId != null) AiReliabilityCore.releaseInProgress(idKey)
                sendError(rawId, AiReliabilityCore.ERR_TOOL_ERROR, e.message ?: e.javaClass.simpleName, isBridgeCallId, corrId)
            } finally {
                AiReliabilityCore.recordToolOutcome(spec.name, succeeded, System.currentTimeMillis() - startedAtMs)
                inFlight.remove(idKey)
                AiConnectorStore.endWork()
                AiAutomationService.releaseExecutionWakeLock()
                if (inFlight.isEmpty()) {
                    AiConnectorStore.scheduleClearVisualTarget()
                    pendingStatusClear?.cancel()
                    pendingStatusClear = scope.launch {
                        delay(1_200L)
                        if (inFlight.isEmpty()) AiStepStatusController.clear()
                    }
                }
            }
        }

        inFlight[idKey] = job
    }

    private suspend fun executeWithSafeRetry(
        spec: AiToolSpec,
        rawId: Any?,
        args: JSONObject,
        policy: AiToolPolicy,
    ): JSONObject {
        var attempt = 0
        while (true) {
            try {
                return runWithPauseAwareTimeout(spec.name, policy.timeoutMs) {
                    if (spec.requiresMainThread) {
                        withContext(Dispatchers.Main.immediate) { spec.handler(rawId, args) }
                    } else {
                        spec.handler(rawId, args)
                    }
                }
            } catch (e: ToolExecutionException) {
                val retryable = policy.idempotentReadOnly &&
                    attempt < policy.maxTransientRetries &&
                    (e.code == AiReliabilityCore.ERR_DEVICE_OFFLINE || e.code == AiReliabilityCore.ERR_GECKO_BRIDGE_UNAVAILABLE)
                if (!retryable) throw e
                attempt++
                delay(250L)
            }
        }
    }

    private suspend fun <T> runWithPauseAwareTimeout(
        toolName: String,
        timeoutMs: Long,
        block: suspend () -> T,
    ): T = coroutineScope {
        val work = async { block() }
        val watcher = async {
            var activeElapsed = 0L
            var pausedElapsed = 0L
            var lastTick = System.currentTimeMillis()
            while (!work.isCompleted) {
                delay(200L)
                val now = System.currentTimeMillis()
                val delta = (now - lastTick).coerceAtLeast(0L)
                lastTick = now
                if (AiRunPauseController.state.value.isPaused) {
                    pausedElapsed += delta
                    if (pausedElapsed >= AiProtocolConstants.MAX_PAUSE_HOLD_MS) {
                        work.cancel(CancellationException("paused_hold_ceiling"))
                        throw ToolExecutionException(AiReliabilityCore.ERR_TIMEOUT_PAUSED, "Paused hold ceiling exceeded")
                    }
                } else {
                    pausedElapsed = 0L
                    activeElapsed += delta
                    if (activeElapsed >= timeoutMs) {
                        work.cancel(CancellationException("active_timeout"))
                        throw ToolExecutionException("timeout_$toolName", "Tool $toolName timed out after ${timeoutMs}ms")
                    }
                }
            }
            work.await()
        }
        select {
            work.onAwait { res -> watcher.cancel(); res }
            watcher.onAwait { res -> res }
        }
    }

    fun cancelAll() {
        pendingStatusClear?.cancel()
        pendingStatusClear = null
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
        AiStepStatusController.clear()
    }

    fun inFlightCount(): Int = inFlight.size

    private fun sendResult(rawId: Any?, result: JSONObject, isBridgeCallId: Boolean): String {
        val frame = if (isBridgeCallId) {
            JSONObject()
                .put("type", "tool_result")
                .put("callId", rawId?.toString().orEmpty())
                .put("ok", true)
                .put("result", result)
                .toString()
        } else {
            JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", rawId ?: JSONObject.NULL)
                .put("result", result)
                .toString()
        }
        if (AiBridgeClient.sendJson(frame)) AiBridgeClient.recordFrameAnswered(rawId?.toString())
        return frame
    }

    private fun sendError(rawId: Any?, code: String, message: String, isBridgeCallId: Boolean, corrId: String? = null) {
        val suffix = if (corrId != null) " [$corrId]" else ""
        val frame = if (isBridgeCallId) {
            JSONObject()
                .put("type", "tool_result")
                .put("callId", rawId?.toString().orEmpty())
                .put("ok", false)
                .put("error", "$code: $message$suffix")
                .toString()
        } else {
            val err = JSONObject().put("code", code).put("message", "$message$suffix")
            JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", rawId ?: JSONObject.NULL)
                .put("error", err)
                .toString()
        }
        if (AiBridgeClient.sendJson(frame)) AiBridgeClient.recordFrameAnswered(rawId?.toString())
    }
}
