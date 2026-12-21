package com.jestk.browser.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight controller for the thin glowing action banner that slides in from
 * the right/left edge (slightly above vertical center, below the top bar), holds
 * for 5 seconds, and slides cleanly back out.
 */
object AiActionBannerController {

    const val DISPLAY_DURATION_MS = 5_000L

    data class BannerEvent(
        val id: Long,
        val text: String,
        val fromRight: Boolean,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val seq = AtomicLong(0L)
    private var autoHideJob: Job? = null

    private val _currentBanner = MutableStateFlow<BannerEvent?>(null)
    val currentBanner: StateFlow<BannerEvent?> = _currentBanner.asStateFlow()

    // Sticky run presence: keeps arrow, play/pause button, and bottom glow continuously
    // visible during multi-step tasks instead of blinking out between individual tool calls.
    private val _isRunActive = MutableStateFlow(false)
    val isRunActive: StateFlow<Boolean> = _isRunActive.asStateFlow()
    private var runIdleJob: Job? = null

    fun markWorkStarted() {
        runIdleJob?.cancel()
        runIdleJob = null
        _isRunActive.value = true
    }

    fun scheduleRunIdle(graceMs: Long = AiProtocolConstants.RUN_IDLE_GRACE_MS) {
        runIdleJob?.cancel()
        runIdleJob = scope.launch {
            delay(graceMs)
            _isRunActive.value = false
        }
    }

    fun forceIdle() {
        runIdleJob?.cancel()
        runIdleJob = null
        _isRunActive.value = false
        clear()
    }

    fun show(text: String) {
        val clean = text.trim().take(28)
        if (clean.isEmpty()) return
        val id = seq.incrementAndGet()
        val fromRight = (id % 2L == 1L)
        autoHideJob?.cancel()
        _currentBanner.value = BannerEvent(id = id, text = clean, fromRight = fromRight)
        autoHideJob = scope.launch {
            delay(DISPLAY_DURATION_MS)
            if (_currentBanner.value?.id == id) {
                _currentBanner.value = null
            }
        }
    }

    fun clear() {
        autoHideJob?.cancel()
        autoHideJob = null
        _currentBanner.value = null
    }
}
