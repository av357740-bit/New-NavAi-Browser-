package com.jestk.browser.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Human Step Pause mechanism: strictly pauses automation whenever sensitive interactions
 * (CAPTCHA, OTP, Passwords, File uploads, Payments, Final form submit) are encountered.
 * Displays a pause banner with green element outline until the user explicitly permits or cancels.
 */
object HumanStepPause {

    enum class PauseReason(val tag: String) {
        CAPTCHA("captcha"),
        OTP("otp"),
        PASSWORD("password"),
        FILE_UPLOAD("file_upload"),
        PAYMENT("payment"),
        FINAL_SUBMIT("final_submit");

        companion object {
            fun fromTag(tag: String?): PauseReason {
                val normalized = tag?.trim()?.lowercase().orEmpty()
                entries.firstOrNull { it.tag.equals(normalized, ignoreCase = true) }?.let { return it }
                return when {
                    normalized.contains("captcha") -> CAPTCHA
                    normalized.contains("otp") || normalized.contains("aadhaar") || normalized.contains("biometric") -> OTP
                    normalized.contains("pass") -> PASSWORD
                    normalized.contains("upload") || normalized.contains("file") -> FILE_UPLOAD
                    normalized.contains("pay") -> PAYMENT
                    else -> FINAL_SUBMIT
                }
            }
        }
    }

    data class PauseState(
        val reason: PauseReason,
        val selector: String?,
        val label: String?,
        val onAllow: () -> Unit,
        val onStop: () -> Unit,
    )

    private val _currentPause = MutableStateFlow<PauseState?>(null)
    val currentPause: StateFlow<PauseState?> = _currentPause.asStateFlow()

    fun triggerPause(
        reason: PauseReason,
        selector: String?,
        label: String?,
        onAllow: () -> Unit,
        onStop: () -> Unit,
    ) {
        _currentPause.value = PauseState(
            reason = reason,
            selector = selector,
            label = label,
            onAllow = {
                _currentPause.value = null
                onAllow()
            },
            onStop = {
                _currentPause.value = null
                onStop()
            },
        )
    }

    fun dismissPause() {
        val current = _currentPause.value
        _currentPause.value = null
        current?.onStop?.invoke()
    }

    /**
     * JavaScript snippet to scroll to the target element and apply a high-visibility green border.
     */
    fun buildHighlightScript(selector: String): String {
        val cleanSelector = selector.replace("'", "\\'")
        return """
            (function() {
                try {
                    var prev = document.querySelectorAll('.navai-highlighted-element');
                    for (var i = 0; i < prev.length; i++) {
                        prev[i].classList.remove('navai-highlighted-element');
                        prev[i].style.outline = '';
                        prev[i].style.boxShadow = '';
                    }
                    var el = document.querySelector('$cleanSelector');
                    if (el) {
                        el.classList.add('navai-highlighted-element');
                        el.style.outline = '3px solid #00E676';
                        el.style.outlineOffset = '2px';
                        el.style.boxShadow = '0 0 12px rgba(0, 230, 118, 0.6)';
                        el.scrollIntoView({ behavior: 'smooth', block: 'center' });
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * JavaScript snippet to remove any applied green highlights.
     */
    fun buildRemoveHighlightScript(): String {
        return """
            (function() {
                try {
                    var prev = document.querySelectorAll('.navai-highlighted-element');
                    for (var i = 0; i < prev.length; i++) {
                        prev[i].classList.remove('navai-highlighted-element');
                        prev[i].style.outline = '';
                        prev[i].style.boxShadow = '';
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
