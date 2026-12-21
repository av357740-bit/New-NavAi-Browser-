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
            sendError(rawId, "unsupported_tool", "Unknown tool: $toolName", isBridgeCallId)
            return
        }

        pendingStatusClear?.cancel()
        pendingStatusClear = null

        val job = scope.launch {
            val appContext = AiBrowserBridge.appContext()
            AiAutomationService.acquireExecutionWakeLock(appContext, spec.timeoutMs + 5_000L)
            AiConnectorStore.beginWork()
            try {
                // Honor hold-not-fail Pause BEFORE running the tool.
                val resumed = AiRunPauseController.awaitIfPaused(idKey)
                if (!resumed) {
                    sendError(rawId, "timeout_$toolName", "Paused hold ceiling exceeded", isBridgeCallId)
                    return@launch
                }

                // Validate required arguments.
                for (req in spec.requiredArgs) {
                    if (!args.has(req) || args.isNull(req)) {
                        sendError(rawId, "invalid_arguments", "Missing required argument: $req", isBridgeCallId)
                        return@launch
                    }
                }

                val label = AiStepLabelTable.labelFor(spec.name, args.optString("label").ifBlank { args.optString("selector") })
                AiStepStatusController.updateStep(spec.name, label)

                val result = runWithPauseAwareTimeout(toolName, spec.timeoutMs) {
                    if (spec.requiresMainThread) {
                        withContext(Dispatchers.Main.immediate) {
                            spec.handler(rawId, args)
                        }
                    } else {
                        spec.handler(rawId, args)
                    }
                }
                sendResult(rawId, result, isBridgeCallId)
            } catch (e: ToolExecutionException) {
                sendError(rawId, e.code, e.message, isBridgeCallId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendError(rawId, "tool_error", e.message ?: e.javaClass.simpleName, isBridgeCallId)
            } finally {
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

    /**
     * Enforces [timeoutMs] of *active* (unpaused) execution time. While paused, the active timer
     * freezes and only the model-timeout hold ceiling ([AiProtocolConstants.MAX_PAUSE_HOLD_MS]) applies.
     */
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
                        throw ToolExecutionException("timeout_paused", "Paused hold ceiling exceeded")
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
            work.onAwait { res ->
                watcher.cancel()
                res
            }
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

    private fun sendResult(rawId: Any?, result: JSONObject, isBridgeCallId: Boolean) {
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
        val sent = AiBridgeClient.sendJson(frame)
        if (sent) AiBridgeClient.recordFrameAnswered(rawId?.toString())
    }

    private fun sendError(rawId: Any?, code: String, message: String, isBridgeCallId: Boolean) {
        val frame = if (isBridgeCallId) {
            // Bridge v1.4.0 needs ok=false + string error; otherwise it swallows the error into HTTP 200 ok=true.
            JSONObject()
                .put("type", "tool_result")
                .put("callId", rawId?.toString().orEmpty())
                .put("ok", false)
                .put("error", "$code: $message")
                .toString()
        } else {
            val err = JSONObject().put("code", code).put("message", message)
            JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", rawId ?: JSONObject.NULL)
                .put("error", err)
                .toString()
        }
        val sent = AiBridgeClient.sendJson(frame)
        if (sent) AiBridgeClient.recordFrameAnswered(rawId?.toString())
    }
}
