package com.jestk.browser.ai

import android.webkit.JavascriptInterface

/**
 * Narrow JavaScriptInterface bridge between WebView DOM execution and NavAI browser engine.
 * Never stores or exposes user input data.
 */
class AiBridge(
    private val onScreenStateReceived: ((String) -> Unit)? = null,
    private val onStepFinished: ((String, Boolean, String) -> Unit)? = null,
    private val onPauseRequested: ((String, String, String) -> Unit)? = null,
    private val onSubmitPrevented: ((String) -> Unit)? = null,
) {

    @JavascriptInterface
    fun onScreenState(stateJson: String) {
        onScreenStateReceived?.invoke(stateJson)
    }

    @JavascriptInterface
    fun onStepComplete(stepId: String, success: Boolean, message: String) {
        onStepFinished?.invoke(stepId, success, message)
    }

    @JavascriptInterface
    fun onHumanPause(reason: String, selector: String, label: String) {
        onPauseRequested?.invoke(reason, selector, label)
    }

    @JavascriptInterface
    fun onFormSubmitPrevented(formSelector: String): Boolean {
        onSubmitPrevented?.invoke(formSelector)
        return true
    }
}
