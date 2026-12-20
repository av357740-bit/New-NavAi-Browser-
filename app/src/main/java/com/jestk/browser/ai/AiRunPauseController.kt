package com.jestk.browser.ai

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Coordinates hold-not-fail Pause & Resume for active AI tool runs:
 * - While paused, pending tool frames are HELD open (never answered with an error or timeout)
 *   up to the model's timeout (10 minutes+).
 * - Resume continues from the exact same frame id and step index.
 * - Going to the background auto-pauses after 3 s instead of dropping the socket.
 */
object AiRunPauseController {

    private const val PREFS_NAME = "navai_ai_preferences"
    private const val KEY_AUTO_RESUME = "ai_auto_resume_on_foreground"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(AiPauseSnapshot())
    val state: StateFlow<AiPauseSnapshot> = _state.asStateFlow()

    @Volatile
    private var resumeGate: CompletableDeferred<Unit>? = null
    private var pendingBgPause: Runnable? = null
    private var elapsedTicker: Runnable? = null
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val autoResume = prefs.getBoolean(KEY_AUTO_RESUME, false)
        _state.value = _state.value.copy(autoResumeOnForeground = autoResume)
        isInitialized = true
    }

    fun setAutoResumeOnForeground(context: Context, enabled: Boolean) {
        init(context)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_RESUME, enabled)
            .apply()
        _state.value = _state.value.copy(autoResumeOnForeground = enabled)
    }

    fun pause(frameId: String? = null) {
        cancelBgPause()
        val current = _state.value
        if (current.isPaused) {
            if (!frameId.isNullOrBlank() && current.pendingFrameId == null) {
                _state.value = current.copy(pendingFrameId = frameId)
            }
            return
        }
        AiResumeChangeChecker.capturePauseSnapshot()
        val gate = CompletableDeferred<Unit>()
        resumeGate = gate
        _state.value = current.copy(
            isPaused = true,
            pausedSinceMs = System.currentTimeMillis(),
            elapsedSeconds = 0L,
            pendingFrameId = frameId ?: current.pendingFrameId,
        )
        startTicker()
    }

    fun resume() {
        cancelBgPause()
        stopTicker()
        val wasPaused = _state.value.isPaused
        val gate = resumeGate
        resumeGate = null
        _state.value = _state.value.copy(
            isPaused = false,
            pausedSinceMs = null,
            elapsedSeconds = 0L,
            pendingFrameId = null,
        )
        if (wasPaused) AiResumeChangeChecker.checkAfterResume()
        gate?.complete(Unit)
    }

    fun toggle(frameId: String? = null) {
        if (_state.value.isPaused) resume() else pause(frameId)
    }

    /**
     * Suspends the caller while paused without sending any error or cancelling the tool frame.
     * Returns true if resumed cleanly, false only if the 10+ minute safety ceiling expired.
     */
    suspend fun awaitIfPaused(frameId: String?): Boolean {
        while (_state.value.isPaused) {
            if (!frameId.isNullOrBlank() && _state.value.pendingFrameId == null) {
                _state.value = _state.value.copy(pendingFrameId = frameId)
            }
            val gate = resumeGate ?: return true
            val resumed = withTimeoutOrNull(AiProtocolConstants.MAX_PAUSE_HOLD_MS) {
                gate.await()
                true
            } ?: false
            if (!resumed) return false
        }
        return true
    }

    fun onAppBackgrounded() {
        cancelBgPause()
        if (AiConnectorStore.sessionState.value !is AiSessionState.Working) return
        val task = Runnable {
            if (AiConnectorStore.sessionState.value is AiSessionState.Working && !_state.value.isPaused) {
                pause()
            }
        }
        pendingBgPause = task
        mainHandler.postDelayed(task, AiProtocolConstants.BACKGROUND_AUTO_PAUSE_MS)
    }

    fun onAppForegrounded() {
        cancelBgPause()
        if (_state.value.isPaused && _state.value.autoResumeOnForeground) {
            resume()
        }
    }

    private fun cancelBgPause() {
        pendingBgPause?.let { mainHandler.removeCallbacks(it) }
        pendingBgPause = null
    }

    private fun startTicker() {
        stopTicker()
        val ticker = object : Runnable {
            override fun run() {
                val cur = _state.value
                val start = cur.pausedSinceMs ?: return
                if (!cur.isPaused) return
                val elapsed = ((System.currentTimeMillis() - start) / 1000L).coerceAtLeast(0L)
                _state.value = cur.copy(elapsedSeconds = elapsed)
                mainHandler.postDelayed(this, 1_000L)
            }
        }
        elapsedTicker = ticker
        mainHandler.postDelayed(ticker, 1_000L)
    }

    private fun stopTicker() {
        elapsedTicker?.let { mainHandler.removeCallbacks(it) }
        elapsedTicker = null
    }
}
