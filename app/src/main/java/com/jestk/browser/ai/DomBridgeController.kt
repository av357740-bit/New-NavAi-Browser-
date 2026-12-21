package com.jestk.browser.ai

import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import com.jestk.browser.engine.JestkWebViewClient
import org.json.JSONArray
import org.json.JSONObject

/**
 * Coordinates DOM scanning, scroll-into-view checks, visible AI cursor/highlight updates,
 * speed-aware field filling, cascading dropdown polling, and human-step safety gates.
 */
object DomBridgeController {

    private val mainHandler = Handler(Looper.getMainLooper())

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
                        if (type === 'password') { manualOnly = true; reason = 'password'; }
                        else if (type === 'file') { manualOnly = true; reason = 'file_upload'; }
                        else if (isCaptchaOrOtp(id) || isCaptchaOrOtp(name) || isCaptchaOrOtp(placeholder) || isCaptchaOrOtp(node.getAttribute('aria-label') || '')) {
                            manualOnly = true; reason = 'otp';
                        } else if (node.closest('.g-recaptcha, .h-captcha, .cf-turnstile, [class*="captcha" i]')) {
                            manualOnly = true; reason = 'captcha';
                        }
                        var item = { index: i, tag: tag, type: type, id: id, name: name, placeholder: placeholder, text: text, manualOnly: manualOnly, reason: reason };
                        if (tag === 'select') {
                            var opts = [];
                            for (var j = 0; j < node.options.length; j++) opts.push({ value: node.options[j].value, text: node.options[j].text });
                            item.options = opts;
                        }
                        items.push(item);
                    }
                    return JSON.stringify({ title: document.title || '', url: location.href || '', elements: items });
                } catch(e) {
                    return JSON.stringify({ error: e.message || 'scan_error' });
                }
            })();
        """.trimIndent()

        webView.evaluateJavascript(script) { result ->
            try {
                val raw = cleanJsResult(result)
                val enriched = runCatching {
                    val obj = JSONObject(raw)
                    obj.put("automationSpeed", AiConnectorStore.automationSpeed.value.tag)
                    val instruction = AiConnectorStore.speedInstruction.value.trim()
                    if (instruction.isNotEmpty()) obj.put("speedInstruction", instruction)
                    obj.toString()
                }.getOrDefault(raw)
                onResult(enriched)
            } finally {
                AiConnectorStore.endWork()
            }
        }
    }

    /**
     * Fills form fields sequentially with speed control (Fast/Normal/Slow), auto-scroll into view,
     * visible cursor/ring overlay, and pause-on-invisible safety guard.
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
        val items = runCatching { JSONArray(fieldsJson) }.getOrNull()
        if (items == null || items.length() == 0) {
            onComplete(false, "Invalid or empty actions JSON")
            return
        }

        AiConnectorStore.beginWork()
        runStep(webView, items, index = 0, filledCount = 0, onComplete = onComplete)
    }

    private fun runStep(
        webView: WebView,
        items: JSONArray,
        index: Int,
        filledCount: Int,
        onComplete: (Boolean, String) -> Unit,
    ) {
        if (index >= items.length()) {
            finishRun(webView, true, "{\"success\":true,\"count\":$filledCount}", onComplete)
            return
        }

        val item = items.optJSONObject(index) ?: run {
            runStep(webView, items, index + 1, filledCount, onComplete)
            return
        }

        val selector = resolveSelector(item)
        val label = item.optString("label").ifBlank {
            val name = item.optString("name").ifBlank { item.optString("id", selector) }
            "Filling $name"
        }

        if (item.optBoolean("manualOnly", false)) {
            val reason = HumanStepPause.PauseReason.fromTag(item.optString("reason", ""))
            scrollAndMeasure(webView, selector, label) { target ->
                if (target != null) AiConnectorStore.updateVisualTarget(target)
                HumanStepPause.triggerPause(
                    reason = reason,
                    selector = selector,
                    label = label,
                    onAllow = {
                        webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                        runStep(webView, items, index + 1, filledCount, onComplete)
                    },
                    onStop = {
                        finishRun(webView, false, "Operation halted by user", onComplete)
                    },
                )
                webView.evaluateJavascript(HumanStepPause.buildHighlightScript(selector), null)
            }
            return
        }

        scrollAndMeasure(webView, selector, label) { target ->
            if (target == null || !target.isVisible) {
                AiConnectorStore.updateVisualTarget(target)
                HumanStepPause.triggerPause(
                    reason = HumanStepPause.PauseReason.FINAL_SUBMIT,
                    selector = selector,
                    label = "$label (not visible in viewport)",
                    onAllow = { runStep(webView, items, index + 1, filledCount, onComplete) },
                    onStop = { finishRun(webView, false, "Target element not visible", onComplete) },
                )
                return@scrollAndMeasure
            }

            AiConnectorStore.updateVisualTarget(target)
            val value = item.optString("value", "")
            val speed = AiConnectorStore.automationSpeed.value
            applyFieldValue(webView, selector, value, speed.typingDelayMs) { ok ->
                val nextCount = if (ok) filledCount + 1 else filledCount
                val delayMs = AiConnectorStore.automationSpeed.value.delayMs
                if (delayMs > 0L && index + 1 < items.length()) {
                    mainHandler.postDelayed({ runStep(webView, items, index + 1, nextCount, onComplete) }, delayMs)
                } else {
                    runStep(webView, items, index + 1, nextCount, onComplete)
                }
            }
        }
    }

    private fun finishRun(
        webView: WebView,
        success: Boolean,
        message: String,
        onComplete: (Boolean, String) -> Unit,
    ) {
        webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
        AiConnectorStore.scheduleClearVisualTarget()
        AiConnectorStore.endWork()
        onComplete(success, message)
    }

    private fun applyFieldValue(
        webView: WebView,
        selector: String,
        value: String,
        typingDelayMs: Long,
        onDone: (Boolean) -> Unit,
    ) {
        val escSel = escapeJs(selector)
        val escVal = escapeJs(value)
        val script = """
            (function() {
                try {
                    var el = document.querySelector('$escSel');
                    if (!el) return false;
                    var proto = Object.getPrototypeOf(el);
                    var desc = Object.getOwnPropertyDescriptor(proto, 'value')
                        || (el.tagName === 'INPUT' ? Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value') : null)
                        || (el.tagName === 'TEXTAREA' ? Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value') : null);
                    if (desc && desc.set) desc.set.call(el, '$escVal'); else el.value = '$escVal';
                    if (el._valueTracker) el._valueTracker.setValue('$escVal');
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                    el.dispatchEvent(new Event('blur', { bubbles: true }));
                    return true;
                } catch(e) { return false; }
            })();
        """.trimIndent()
        val fire = { webView.evaluateJavascript(script) { res -> onDone(res?.trim() == "true") } }
        if (typingDelayMs > 0L) {
            mainHandler.postDelayed({ fire() }, (typingDelayMs * value.length.coerceAtMost(12)).coerceAtMost(600L))
        } else {
            fire()
        }
    }

    /** Smoothly scrolls target into the center of the viewport and returns normalized coordinates. */
    private fun scrollAndMeasure(
        webView: WebView,
        selector: String,
        label: String,
        onMeasured: (AiVisualTarget?) -> Unit,
    ) {
        val escSel = escapeJs(selector)
        val scrollScript = """
            (function() {
                var el = document.querySelector('$escSel');
                if (!el) return false;
                el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' });
                return true;
            })();
        """.trimIndent()
        webView.evaluateJavascript(scrollScript) { exists ->
            if (exists?.trim() != "true") {
                onMeasured(null)
                return@evaluateJavascript
            }
            mainHandler.postDelayed({
                val measureScript = """
                    (function() {
                        var el = document.querySelector('$escSel');
                        if (!el) return '';
                        var r = el.getBoundingClientRect();
                        var vw = Math.max(window.innerWidth || 1, 1);
                        var vh = Math.max(window.innerHeight || 1, 1);
                        var vis = r.width > 0 && r.height > 0 && r.bottom > 0 && r.top < vh && r.right > 0 && r.left < vw;
                        return JSON.stringify({
                            cx: (r.left + r.width / 2) / vw,
                            cy: (r.top + r.height / 2) / vh,
                            l: r.left / vw,
                            t: r.top / vh,
                            w: r.width / vw,
                            h: r.height / vh,
                            vis: vis
                        });
                    })();
                """.trimIndent()
                webView.evaluateJavascript(measureScript) { raw ->
                    val obj = runCatching { JSONObject(cleanJsResult(raw)) }.getOrNull()
                    if (obj == null) {
                        onMeasured(null)
                    } else {
                        onMeasured(
                            AiVisualTarget(
                                centerXFraction = obj.optDouble("cx", 0.5).toFloat().coerceIn(0f, 1f),
                                centerYFraction = obj.optDouble("cy", 0.5).toFloat().coerceIn(0f, 1f),
                                leftFraction = obj.optDouble("l", 0.0).toFloat().coerceIn(0f, 1f),
                                topFraction = obj.optDouble("t", 0.0).toFloat().coerceIn(0f, 1f),
                                widthFraction = obj.optDouble("w", 0.0).toFloat().coerceIn(0f, 1f),
                                heightFraction = obj.optDouble("h", 0.0).toFloat().coerceIn(0f, 1f),
                                label = label,
                                isVisible = obj.optBoolean("vis", false),
                            ),
                        )
                    }
                }
            }, 220L)
        }
    }

    /** Polls cascading dropdown options up to 3s; refuses to guess if the exact option is absent. */
    fun selectDropdown(
        webView: WebView,
        selector: String,
        targetValueOrText: String,
        maxAttempts: Int = 12,
        pollIntervalMs: Long = 250L,
        onComplete: (Boolean) -> Unit,
    ) {
        val escSel = escapeJs(selector)
        val escTarget = escapeJs(targetValueOrText)
        val script = """
            (function() {
                try {
                    var select = document.querySelector('$escSel');
                    if (!select || select.tagName.toLowerCase() !== 'select') return false;
                    var target = '$escTarget'.toLowerCase().trim();
                    for (var i = 0; i < select.options.length; i++) {
                        var opt = select.options[i];
                        if (opt.value.toLowerCase().trim() === target || opt.text.toLowerCase().trim() === target) {
                            select.selectedIndex = i;
                            select.dispatchEvent(new Event('change', { bubbles: true }));
                            return true;
                        }
                    }
                    return false;
                } catch(e) { return false; }
            })();
        """.trimIndent()

        AiConnectorStore.beginWork()
        scrollAndMeasure(webView, selector, "Choosing $targetValueOrText") { target ->
            AiConnectorStore.updateVisualTarget(target)
            var attempts = 0
            fun attemptSelect() {
                attempts++
                webView.evaluateJavascript(script) { res ->
                    if (res?.trim() == "true") {
                        AiConnectorStore.scheduleClearVisualTarget()
                        AiConnectorStore.endWork()
                        onComplete(true)
                    } else if (attempts < maxAttempts) {
                        mainHandler.postDelayed({ attemptSelect() }, pollIntervalMs)
                    } else {
                        AiConnectorStore.scheduleClearVisualTarget()
                        AiConnectorStore.endWork()
                        onComplete(false)
                    }
                }
            }
            attemptSelect()
        }
    }

    fun clickElement(
        webView: WebView,
        selector: String,
        onComplete: (Boolean) -> Unit,
    ) {
        AiConnectorStore.beginWork()
        val escSel = escapeJs(selector)
        scrollAndMeasure(webView, selector, "Clicking element") { target ->
            AiConnectorStore.updateVisualTarget(target)
            val script = """
                (function() {
                    try {
                        var el = document.querySelector('$escSel');
                        if (!el) return 'not_found';
                        var isSubmit = el.type === 'submit' || (el.tagName.toLowerCase() === 'button' && (!el.type || el.type === 'submit'));
                        var isPayment = (el.innerText || '').toLowerCase().indexOf('pay') !== -1;
                        if (isSubmit || isPayment) return isPayment ? 'needs_pause_payment' : 'needs_pause_submit';
                        el.click();
                        return 'clicked';
                    } catch(e) { return 'error'; }
                })();
            """.trimIndent()

            webView.evaluateJavascript(script) { result ->
                when (cleanJsResult(result)) {
                    "needs_pause_submit", "needs_pause_payment" -> {
                        val isPay = cleanJsResult(result) == "needs_pause_payment"
                        HumanStepPause.triggerPause(
                            reason = if (isPay) HumanStepPause.PauseReason.PAYMENT else HumanStepPause.PauseReason.FINAL_SUBMIT,
                            selector = selector,
                            label = if (isPay) "Make Payment" else "Submit Form",
                            onAllow = {
                                webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                                webView.evaluateJavascript("(function(){var el=document.querySelector('$escSel');if(el)el.click();})();", null)
                                AiConnectorStore.scheduleClearVisualTarget()
                                AiConnectorStore.endWork()
                                onComplete(true)
                            },
                            onStop = {
                                webView.evaluateJavascript(HumanStepPause.buildRemoveHighlightScript(), null)
                                AiConnectorStore.scheduleClearVisualTarget()
                                AiConnectorStore.endWork()
                                onComplete(false)
                            },
                        )
                        webView.evaluateJavascript(HumanStepPause.buildHighlightScript(selector), null)
                    }
                    "clicked" -> {
                        AiConnectorStore.scheduleClearVisualTarget()
                        AiConnectorStore.endWork()
                        onComplete(true)
                    }
                    else -> {
                        AiConnectorStore.scheduleClearVisualTarget()
                        AiConnectorStore.endWork()
                        onComplete(false)
                    }
                }
            }
        }
    }

    fun installFormSubmitGuard(webView: WebView) {
        val script = """
            (function() {
                try {
                    if (window.navaiFormGuardInstalled) return;
                    window.navaiFormGuardInstalled = true;
                    document.addEventListener('submit', function(e) {
                        if (!e.isTrusted) { e.preventDefault(); e.stopImmediatePropagation(); }
                    }, true);
                    HTMLFormElement.prototype.submit = function() {};
                } catch(e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    private fun resolveSelector(item: JSONObject): String {
        val sel = item.optString("selector")
        if (sel.isNotBlank()) return sel
        val id = item.optString("id")
        if (id.isNotBlank()) return "#$id"
        val name = item.optString("name")
        if (name.isNotBlank()) return "[name=\"$name\"]"
        return ""
    }

    private fun escapeJs(raw: String): String =
        raw.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "")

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
