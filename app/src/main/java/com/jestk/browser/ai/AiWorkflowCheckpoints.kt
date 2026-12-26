package com.jestk.browser.ai

import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections
import java.util.LinkedHashMap

/** Persistent checkpoint for 50–100-step AI workflows so interrupted runs resume without repeating steps. */
data class AiWorkflowCheckpoint(
    val workflowId: String,
    val totalSteps: Int,
    val nextStepIndex: Int,
    val completedSteps: Int,
    val status: String,
    val lastTool: String?,
    val lastError: String?,
    val updatedAtMs: Long,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("workflowId", workflowId)
        .put("totalSteps", totalSteps)
        .put("nextStepIndex", nextStepIndex)
        .put("completedSteps", completedSteps)
        .put("status", status)
        .put("lastTool", lastTool ?: JSONObject.NULL)
        .put("lastError", lastError ?: JSONObject.NULL)
        .put("updatedAtMs", updatedAtMs)
}

/**
 * Bounded LRU checkpoint store supporting up to 100 steps per workflow and 20 recent workflows.
 * Safe for both pure-JVM unit tests and live Android process survival during reconnects.
 */
object AiWorkflowCheckpoints {

    const val MAX_WORKFLOW_STEPS = 100
    private const val MAX_CHECKPOINTS = 20

    private val checkpoints: MutableMap<String, AiWorkflowCheckpoint> = Collections.synchronizedMap(
        object : LinkedHashMap<String, AiWorkflowCheckpoint>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AiWorkflowCheckpoint>?): Boolean =
                size > MAX_CHECKPOINTS
        },
    )

    fun save(checkpoint: AiWorkflowCheckpoint) {
        checkpoints[checkpoint.workflowId] = checkpoint
    }

    fun get(workflowId: String): AiWorkflowCheckpoint? = checkpoints[workflowId]

    fun listRecent(): List<AiWorkflowCheckpoint> = synchronized(checkpoints) {
        checkpoints.values.toList().sortedByDescending { it.updatedAtMs }
    }

    fun summaryJson(): JSONArray {
        val arr = JSONArray()
        listRecent().take(5).forEach { arr.put(it.toJson()) }
        return arr
    }

    fun remove(workflowId: String) {
        checkpoints.remove(workflowId)
    }

    fun clear() {
        checkpoints.clear()
    }
}
