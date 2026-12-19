package com.jestk.browser.ai

import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import com.jestk.browser.engine.JestkWebViewClient
import org.json.JSONArray

/**
 * Coordinates DOM scanning, safe prototype-level field filling, dropdown selection,
 * and multi-layered safety gates for NavAI AI Form Automation.
 */
object DomBridgeController {

    /**
     * Extracts visible interactive elements on the page without reading sensitive values.
     * Elements requiring human intervention (passwords, OTP, CAPTCHA, file inputs)
     * are flagged as `manualOnly`.
     */
    fun getScreenState(
        webView: WebView,
        onResult: (String) -> Unit,
    ) {
        val currentUrl = webView.url.orEmpty()
        if (JestkWebViewClient.isSecurityChallengePage(currentUrl, webView.title)) {
            onResult("{\"error\":\"Security challenge active\"}")
            return
        }
        AiConnectorStore.beginWork()

        val script = """
            (function() {
                try {
                    var isVisible = function(el) {
                        if (!el) return false;
                        var style = window.getComputedStyle(el);
                        return style.display !== 'none' && style.visibility !== 'hidden' && style.opacity !== '0' && el.offsetWidth > 0 && el.offsetHeight > 0;
                    };

                    var isCaptchaOrOtp = function(str) {
                        if (!str) return false;
                        var s = str.toLowerCase();
                        return s.indexOf('otp') !== -1 || s.indexOf('captcha') !== -1 || s.indexOf('turnstile') !== -1 || s.indexOf('token') !== -1 || s.indexOf('passcode') !== -1;
                    };

                    var items = [];
                    var nodes = document.querySelectorAll('input, select, textarea, button, [role=button]');
                    for (var i = 0; i < nodes.length; i++) {
                        var node = nodes[i];
                        if (!isVisible(node)) continue;

                        var tag = node.tagName.toLowerCase();
                        var type = (node.type || '').toLowerCase();
                        var id = node.id || '';
                        var name = node.name || '';
                        var placeholder = node.placeholder || '';
                        var text = (node.innerText || node.textContent || '').trim().slice(0, 50);

                        var manualOnly = false;
                        var reason = '';

                        if (type === 'password') {
                            manualOnly = true;
                            reason = 'password';
                        } else if (type === 'file') {
                            manualOnly = true;
                            reason = 'file_upload';
                        } else if (isCaptchaOrOtp(id) || isCaptchaOrOtp(name) || isCaptchaOrOtp(placeholder) || isCaptchaOrOtp(node.getAttribute('aria-label') || '')) {
                            manualOnly = true;
                            reason = 'otp';
                        } else if (node.closest('.g-recaptcha, .h-captcha, .cf-turnstile, [class*="captcha" i]')) {
                            manualOnly = true;
                            reason = 'captcha';
                        }

                        var item = {
                            index: i,
                            tag: tag,
                            type: type,
                            id: id,
                            name: name,
                            placeholder: placeholder,
                            text: text,
                            manualOnly: manualOnly,
                            reason: reason
                        };

                        if (tag === 'select') {
                            var opts = [];
                            for (var j = 0; j < node.options.length; j++) {
                                opts.push({ value: node.options[j].value, text: node.options[j].text });
                            }
                            item.options = opts;
                        }

                        items.push(item);
                    }

                    return JSON.stringify({
                        title: document.title || '',
                        url: location.href || '',
                        elements: items
                    });
                } catch(e) {
                    return JSON.stringify({ error: e.message || 'scan_error' });
                }
            })();
        """.trimIndent()

        webView.evaluateJavascript(script) { result ->
            try {
                val unquoted = cleanJsResult(result)
                onResult(unquoted)
            } finally {
                AiConnectorStore.endWork()
            }
        }
    }

    /**
     * Fills form fields using native prototype setters and synthetic input/change events.
     * Verifies filling through state signals, never by persisting values.
     */
    fun fillFields(
        webView: WebView,
        fieldsJson: String,
        onComplete: (Boolean, String) -> Unit,
    ) {
        val currentUrl = webView.url.orEmpty()
        if (JestkWebViewClient.isSecurityChallengePage(currentUrl, webView.title)) {
            onComplete(false, "Security challenge active")
            return
        }
        AiConnectorStore.beginWork()

        try {
            val jsonArray = JSONArray(fieldsJson)
            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.getJSONObject(i)
                val isManual = item.optBoolean("manualOnly", false)
                val reasonTag = item.optString("reason", "")
                val selector = item.optString("selector", "")
                val label = item.optString("label", selector)

                if (isManual) {
                    val reason = HumanStepPause.PauseReason.fromTag(reasonTag)
                    HumanStepPause.triggerPause(
                        reason = reason,
                        selector = selector,
                        label = label,
                        onAllow = {
                            webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                            AiConnectorStore.endWork()
                            onComplete(true, "User authorized manual step")
                        },
                        onStop = {
                            webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                            AiConnectorStore.endWork()
                            onComplete(false, "Operation halted by user")
                        },
                    )
                    webView.evaluateJavascript(HumanStepPause.buildHighlightScript(selector), null)
                    return
                }
            }
        } catch (_: Exception) {
            // Non-JSON or standard map
        }

        val escapedJson = fieldsJson.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "")
        val script = """
            (function() {
                try {
                    var actions = JSON.parse("$escapedJson");
                    var setNativeValue = function(element, value) {
                        var prototype = Object.getPrototypeOf(element);
                        var descriptor = Object.getOwnPropertyDescriptor(prototype, 'value');
                        if (!descriptor && element.tagName === 'INPUT') {
                            descriptor = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                        } else if (!descriptor && element.tagName === 'TEXTAREA') {
                            descriptor = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value');
                        }
                        if (descriptor && descriptor.set) {
                            descriptor.set.call(element, value);
                        } else {
                            element.value = value;
                        }
                        var tracker = element._valueTracker;
                        if (tracker) tracker.setValue(value);
                        element.dispatchEvent(new Event('input', { bubbles: true }));
                        element.dispatchEvent(new Event('change', { bubbles: true }));
                        element.dispatchEvent(new Event('blur', { bubbles: true }));
                    };

                    var successCount = 0;
                    for (var i = 0; i < actions.length; i++) {
                        var act = actions[i];
                        var el = null;
                        if (act.selector) el = document.querySelector(act.selector);
                        if (!el && act.id) el = document.getElementById(act.id);
                        if (!el && act.name) el = document.querySelector('[name="' + CSS.escape(act.name) + '"]');

                        if (el && act.value !== undefined) {
                            setNativeValue(el, act.value);
                            successCount++;
                        }
                    }
                    return JSON.stringify({ success: true, count: successCount });
                } catch(e) {
                    return JSON.stringify({ success: false, error: e.message });
                }
            })();
        """.trimIndent()

        webView.evaluateJavascript(script) { result ->
            try {
                val unquoted = cleanJsResult(result)
                val isSuccess = unquoted.contains("\"success\":true")
                onComplete(isSuccess, unquoted)
            } finally {
                AiConnectorStore.endWork()
            }
        }
    }

    /**
     * Selects an exact option in a dropdown (e.g. State -> District cascading selects).
     * Polls for up to 3 seconds so asynchronously populated options can appear, and refuses
     * to pick an incorrect fallback if the requested option never appears.
     */
    fun selectDropdown(
        webView: WebView,
        selector: String,
        targetValueOrText: String,
        maxAttempts: Int = 12,
        pollIntervalMs: Long = 250L,
        onComplete: (Boolean) -> Unit,
    ) {
        val cleanSelector = selector.replace("'", "\\'")
        val cleanTarget = targetValueOrText.replace("'", "\\'")

        val script = """
            (function() {
                try {
                    var select = document.querySelector('$cleanSelector');
                    if (!select || select.tagName.toLowerCase() !== 'select') return false;

                    var target = '$cleanTarget'.toLowerCase().trim();
                    var foundIndex = -1;

                    for (var i = 0; i < select.options.length; i++) {
                        var opt = select.options[i];
                        if (opt.value.toLowerCase().trim() === target || opt.text.toLowerCase().trim() === target) {
                            foundIndex = i;
                            break;
                        }
                    }

                    if (foundIndex === -1) return false;

                    select.selectedIndex = foundIndex;
                    select.dispatchEvent(new Event('change', { bubbles: true }));
                    return true;
                } catch(e) {
                    return false;
                }
            })();
        """.trimIndent()

        AiConnectorStore.beginWork()
        val handler = Handler(Looper.getMainLooper())
        var attempts = 0
        fun attemptSelect() {
            attempts++
            webView.evaluateJavascript(script) { res ->
                if (res?.trim() == "true") {
                    AiConnectorStore.endWork()
                    onComplete(true)
                } else if (attempts < maxAttempts) {
                    handler.postDelayed({ attemptSelect() }, pollIntervalMs)
                } else {
                    AiConnectorStore.endWork()
                    onComplete(false)
                }
            }
        }
        attemptSelect()
    }

    /**
     * Executes safe click actions. Intercepts submit and payment buttons to mandate human approval.
     */
    fun clickElement(
        webView: WebView,
        selector: String,
        onComplete: (Boolean) -> Unit,
    ) {
        AiConnectorStore.beginWork()
        val cleanSelector = selector.replace("'", "\\'")
        val script = """
            (function() {
                try {
                    var el = document.querySelector('$cleanSelector');
                    if (!el) return 'not_found';

                    var isSubmit = el.type === 'submit' || (el.tagName.toLowerCase() === 'button' && (!el.type || el.type === 'submit'));
                    var isPayment = (el.innerText || '').toLowerCase().indexOf('pay') !== -1;

                    if (isSubmit || isPayment) {
                        return isPayment ? 'needs_pause_payment' : 'needs_pause_submit';
                    }

                    el.click();
                    return 'clicked';
                } catch(e) {
                    return 'error';
                }
            })();
        """.trimIndent()

        webView.evaluateJavascript(script) { result ->
            val res = cleanJsResult(result)
            when (res) {
                "needs_pause_submit" -> {
                    HumanStepPause.triggerPause(
                        reason = HumanStepPause.PauseReason.FINAL_SUBMIT,
                        selector = selector,
                        label = "Submit Form",
                        onAllow = {
                            webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                            webView.evaluateJavascript("document.querySelector('$cleanSelector')?.click();", null)
                            AiConnectorStore.endWork()
                            onComplete(true)
                        },
                        onStop = {
                            webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                            AiConnectorStore.endWork()
                            onComplete(false)
                        },
                    )
                    webView.evaluateJavascript(HumanStepPause.buildHighlightScript(selector), null)
                }
                "needs_pause_payment" -> {
                    HumanStepPause.triggerPause(
                        reason = HumanStepPause.PauseReason.PAYMENT,
                        selector = selector,
                        label = "Make Payment",
                        onAllow = {
                            webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                            webView.evaluateJavascript("document.querySelector('$cleanSelector')?.click();", null)
                            AiConnectorStore.endWork()
                            onComplete(true)
                        },
                        onStop = {
                            webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                            AiConnectorStore.endWork()
                            onComplete(false)
                        },
                    )
                    webView.evaluateJavascript(HumanStepPause.buildHighlightScript(selector), null)
                }
                "clicked" -> {
                    AiConnectorStore.endWork()
                    onComplete(true)
                }
                else -> {
                    AiConnectorStore.endWork()
                    onComplete(false)
                }
            }
        }
    }

    /**
     * Layered Safety Gate 1: In-page guard preventing unprompted script form submissions.
     */
    fun installFormSubmitGuard(webView: WebView) {
        val script = """
            (function() {
                try {
                    if (window.navaiFormGuardInstalled) return;
                    window.navaiFormGuardInstalled = true;

                    document.addEventListener('submit', function(e) {
                        if (!e.isTrusted) {
                            e.preventDefault();
                            e.stopImmediatePropagation();
                        }
                    }, true);

                    var originalSubmit = HTMLFormElement.prototype.submit;
                    HTMLFormElement.prototype.submit = function() {
                        // Suppressed automated programmatic submit
                    };
                } catch(e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    private fun cleanJsResult(raw: String?): String {
        if (raw == null || raw == "null") return ""
        val trimmed = raw.trim()
        return if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            trimmed.substring(1, trimmed.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
        } else {
            trimmed
        }
    }
}
