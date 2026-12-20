package com.jestk.browser.ai

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

data class AiQuestionRequest(
    val id: Long,
    val question: String,
    val suggestions: List<String>,
    val placeholder: String = "",
)

/**
 * Coordinates the ask-the-user popup (V6 F8):
 * Shows 2–3 pre-filled suggestions plus a manual input field and pauses the AI until answered.
 */
object AiQuestionController {

    private val _activeQuestion = MutableStateFlow<AiQuestionRequest?>(null)
    val activeQuestion: StateFlow<AiQuestionRequest?> = _activeQuestion.asStateFlow()

    private var nextId = 1L
    private var answerDeferred: CompletableDeferred<String?>? = null

    suspend fun ask(
        question: String,
        suggestions: List<String>,
        placeholder: String = "",
        timeoutMs: Long = AiProtocolConstants.MAX_PAUSE_HOLD_MS,
    ): String? {
        val deferred = CompletableDeferred<String?>()
        answerDeferred = deferred
        _activeQuestion.value = AiQuestionRequest(
            id = nextId++,
            question = question.trim(),
            suggestions = suggestions.map { it.trim() }.filter { it.isNotEmpty() }.take(3),
            placeholder = placeholder.trim(),
        )
        return try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            if (_activeQuestion.value != null && answerDeferred === deferred) {
                answerDeferred = null
                _activeQuestion.value = null
            }
        }
    }

    fun submitAnswer(answer: String) {
        val d = answerDeferred ?: return
        answerDeferred = null
        _activeQuestion.value = null
        d.complete(answer.trim())
    }

    fun dismiss() {
        val d = answerDeferred ?: return
        answerDeferred = null
        _activeQuestion.value = null
        d.complete(null)
    }
}
