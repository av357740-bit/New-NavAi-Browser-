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

    fun dispatch(
        rawId: Any?,
        toolName: String,
        args: JSONObject,
    ) {
        val idKey = rawId?.toString() ?: "no-id-${System.nanoTime()}"
        val spec = AiToolRegistry.lookup(toolName)
        if (spec == null) {
            sendError(rawId, "unsupported_tool", "Unknown tool: $toolName")
            return
        }

        val job = scope.launch {
            AiConnectorStore.beginWork()
            try {
                // Honor hold-not-fail Pause BEFORE running the tool.
                val resumed = AiRunPauseController.awaitIfPaused(idKey)
                if (!resumed) {
                    sendError(rawId, "timeout_$toolName", "Paused hold ceiling exceeded")
                    return@launch
                }

                // Validate required arguments.
                for (req in spec.requiredArgs) {
                    if (!args.has(req) || args.isNull(req)) {
                        sendError(rawId, "invalid_arguments", "Missing required argument: $req")
                        return@launch
                    }
                }

                val result = runWithPauseAwareTimeout(toolName, spec.timeoutMs) {
                    spec.handler(rawId, args)
                }
                sendResult(rawId, result)
            } catch (e: ToolExecutionException) {
                sendError(rawId, e.code, e.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendError(rawId, "tool_error", e.message ?: e.javaClass.simpleName)
            } finally {
                inFlight.remove(idKey)
                AiConnectorStore.endWork()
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
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
    }

    fun inFlightCount(): Int = inFlight.size

    private fun sendResult(rawId: Any?, result: JSONObject) {
        val frame = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", rawId ?: JSONObject.NULL)
            .put("result", result)
            .toString()
        val sent = AiBridgeClient.sendJson(frame)
        if (sent) AiBridgeClient.recordFrameAnswered(rawId?.toString())
    }

    private fun sendError(rawId: Any?, code: String, message: String) {
        val err = JSONObject()
            .put("code", code)
            .put("message", message)
        val frame = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", rawId ?: JSONObject.NULL)
            .put("error", err)
            .toString()
        val sent = AiBridgeClient.sendJson(frame)
        if (sent) AiBridgeClient.recordFrameAnswered(rawId?.toString())
    }
}
