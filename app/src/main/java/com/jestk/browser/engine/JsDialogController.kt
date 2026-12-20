package com.jestk.browser.engine

import android.os.Handler
import android.os.Looper
import android.webkit.JsPromptResult
import android.webkit.JsResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class JsDialogKind { ALERT, CONFIRM, PROMPT }

/** Plain UI-safe representation of a parked WebView JavaScript dialog. */
data class JsDialogRequest(
    val id: Long,
    val tabId: String,
    val kind: JsDialogKind,
    val origin: String,
    val message: String,
    val defaultPromptValue: String = "",
)

/**
 * Parks WebView `JsResult` / `JsPromptResult` instances safely off the composable tree:
 * - Publishes plain immutable state for Compose rendering.
 * - Resolves each dialog **at most once** on the UI thread (avoids Chromium IllegalStateException).
 * - Enforces a 60 s watchdog that cancels stale parked dialogs so JS cannot freeze forever.
 */
object JsDialogController {

    private const val WATCHDOG_MS = 60_000L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _activeDialog = MutableStateFlow<JsDialogRequest?>(null)
    val activeDialog: StateFlow<JsDialogRequest?> = _activeDialog.asStateFlow()

    private var nextId = 1L
    private var parkedResult: JsResult? = null
    private var parkedPromptResult: JsPromptResult? = null
    private var resolvedFlag: AtomicBoolean? = null
    private var watchdogTask: Runnable? = null

    fun showAlert(tabId: String, origin: String, message: String, result: JsResult): Boolean =
        enqueue(tabId, JsDialogKind.ALERT, origin, message, "", result, null)

    fun showConfirm(tabId: String, origin: String, message: String, result: JsResult): Boolean =
        enqueue(tabId, JsDialogKind.CONFIRM, origin, message, "", result, null)

    fun showPrompt(
        tabId: String,
        origin: String,
        message: String,
        defaultValue: String,
        result: JsPromptResult,
    ): Boolean = enqueue(tabId, JsDialogKind.PROMPT, origin, message, defaultValue, result, result)

    fun confirm(promptInput: String = "") {
        runOnMain {
            val current = _activeDialog.value ?: return@runOnMain
            val flag = resolvedFlag ?: return@runOnMain
            if (!flag.compareAndSet(false, true)) return@runOnMain
            cancelWatchdog()
            if (current.kind == JsDialogKind.PROMPT) {
                runCatching { parkedPromptResult?.confirm(promptInput) }
            } else {
                runCatching { parkedResult?.confirm() }
            }
            clearLocked()
        }
    }

    fun cancel() {
        runOnMain {
            val flag = resolvedFlag ?: return@runOnMain
            if (!flag.compareAndSet(false, true)) return@runOnMain
            cancelWatchdog()
            runCatching { (parkedPromptResult ?: parkedResult)?.cancel() }
            clearLocked()
        }
    }

    fun cancelForTab(tabId: String) {
        runOnMain {
            if (_activeDialog.value?.tabId == tabId) {
                cancel()
            }
        }
    }

    private fun enqueue(
        tabId: String,
        kind: JsDialogKind,
        origin: String,
        message: String,
        defaultValue: String,
        result: JsResult,
        promptResult: JsPromptResult?,
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runCatching { result.cancel() }
            return true
        }
        // Only one dialog can suspend a page safely; cancel any stale prior dialog first.
        if (parkedResult != null) cancel()
        val id = nextId++
        val flag = AtomicBoolean(false)
        parkedResult = result
        parkedPromptResult = promptResult
        resolvedFlag = flag
        _activeDialog.value = JsDialogRequest(
            id = id,
            tabId = tabId,
            kind = kind,
            origin = origin,
            message = message,
            defaultPromptValue = defaultValue,
        )
        val watchdog = Runnable {
            if (_activeDialog.value?.id == id && flag.compareAndSet(false, true)) {
                runCatching { (promptResult ?: result).cancel() }
                clearLocked()
            }
        }
        watchdogTask = watchdog
        mainHandler.postDelayed(watchdog, WATCHDOG_MS)
        return true
    }

    private fun cancelWatchdog() {
        watchdogTask?.let { mainHandler.removeCallbacks(it) }
        watchdogTask = null
    }

    private fun clearLocked() {
        parkedResult = null
        parkedPromptResult = null
        resolvedFlag = null
        _activeDialog.value = null
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }
}
