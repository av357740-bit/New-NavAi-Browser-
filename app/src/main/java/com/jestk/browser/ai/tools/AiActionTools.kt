package com.jestk.browser.ai.tools

import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiVisualTarget
import com.jestk.browser.ai.DomBridgeController
import com.jestk.browser.ai.HumanStepPause
import com.jestk.browser.ai.ToolExecutionException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

/** Tools 17..25: Scroll, click, type, forms, select, date/slider, press-key, wait-for-condition. */
internal object AiActionTools {

    suspend fun scrollPage(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val wv = AiToolHelpers.requireWebView(tabId)
        val to = args.optString("to").lowercase()
        val deltaY = args.optInt("deltaY", args.optInt("pixels", 500))
        val script = when (to) {
            "top" -> "(function(){window.scrollTo({top:0,behavior:'smooth'});return Math.round(window.scrollY||0);})();"
            "bottom" -> "(function(){var h=document.body?document.body.scrollHeight:0;window.scrollTo({top:h,behavior:'smooth'});return Math.round(window.scrollY||0);})();"
            else -> "(function(){window.scrollBy({top:$deltaY,behavior:'smooth'});return Math.round(window.scrollY||0);})();"
        }
        AiToolHelpers.evalJs(wv, script)
        delay(220L)
        val finalY = AiToolHelpers.evalJs(wv, "String(Math.round(window.scrollY||0))").toIntOrNull() ?: 0
        return JSONObject().put("scrollY", finalY)
    }

    suspend fun scrollToElement(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val selector = AiToolHelpers.escapeJs(args.optString("selector"))
        val wv = AiToolHelpers.requireWebView(tabId)
        val script = """
            (function(){
              var el=document.querySelector('$selector');
              if(!el) return JSON.stringify({found:false});
              el.scrollIntoView({behavior:'smooth',block:'center'});
              var r=el.getBoundingClientRect();
              return JSON.stringify({found:true,rect:{x:Math.round(r.left),y:Math.round(r.top),w:Math.round(r.width),h:Math.round(r.height)}});
            })();
        """.trimIndent()
        val rawSelector = args.optString("selector")
        val obj = runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)) }.getOrElse { JSONObject() }
        if (!obj.optBoolean("found", false)) {
            throw ToolExecutionException("selector_not_found", "Element not found: $rawSelector")
        }
        delay(220L)
        AiToolHelpers.publishElementTarget(wv, rawSelector, "Scrolling to element")
        return obj
    }

    suspend fun clickTarget(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val wv = AiToolHelpers.requireWebView(tabId)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tabId)
        val selector = args.optString("selector")
        if (selector.isNotBlank()) {
            val clicked = suspendCancellableCoroutine<Boolean> { cont ->
                DomBridgeController.clickElement(wv, selector) { ok -> if (cont.isActive) cont.resume(ok) }
            }
            if (!clicked) throw ToolExecutionException("selector_not_found", "Click failed or stopped on: $selector")
            return JSONObject().put("clicked", true).put("selector", selector)
        }
        val x = args.optDouble("x", Double.NaN)
        val y = args.optDouble("y", Double.NaN)
        if (x.isNaN() || y.isNaN()) throw ToolExecutionException("invalid_arguments", "Provide selector or x,y coordinates")
        val vpRaw = AiToolHelpers.evalJs(wv, "JSON.stringify({w:Math.max(window.innerWidth||1,1),h:Math.max(window.innerHeight||1,1)})")
        val vp = runCatching { JSONObject(vpRaw) }.getOrElse { JSONObject() }
        val vw = vp.optDouble("w", 1.0).coerceAtLeast(1.0)
        val vh = vp.optDouble("h", 1.0).coerceAtLeast(1.0)
        AiConnectorStore.updateVisualTarget(
            AiVisualTarget(
                centerXFraction = (x / vw).toFloat().coerceIn(0f, 1f),
                centerYFraction = (y / vh).toFloat().coerceIn(0f, 1f),
                leftFraction = ((x - 16.0) / vw).toFloat().coerceIn(0f, 1f),
                topFraction = ((y - 16.0) / vh).toFloat().coerceIn(0f, 1f),
                widthFraction = (32.0 / vw).toFloat().coerceIn(0f, 1f),
                heightFraction = (32.0 / vh).toFloat().coerceIn(0f, 1f),
                label = "Clicking target",
                isVisible = true,
            ),
        )
        val coordScript = """
            (function(){
              var el=document.elementFromPoint($x,$y);
              if(!el)return 'missing';
              var tag=(el.tagName||'').toLowerCase();
              var isSubmit=el.type==='submit'||(tag==='button'&&(!el.type||el.type==='submit'));
              var isPayment=(el.innerText||'').toLowerCase().indexOf('pay')!==-1;
              if(isSubmit||isPayment)return isPayment?'needs_pause_payment':'needs_pause_submit';
              el.click();
              return 'clicked:'+tag;
            })();
        """.trimIndent()
        val raw = AiToolHelpers.evalJs(wv, coordScript)
        if (raw == "needs_pause_submit" || raw == "needs_pause_payment") {
            val isPay = raw == "needs_pause_payment"
            val allowed = suspendCancellableCoroutine<Boolean> { cont ->
                HumanStepPause.triggerPause(
                    reason = if (isPay) HumanStepPause.PauseReason.PAYMENT else HumanStepPause.PauseReason.FINAL_SUBMIT,
                    selector = null,
                    label = if (isPay) "Make Payment" else "Submit Form",
                    onAllow = { if (cont.isActive) cont.resume(true) },
                    onStop = { if (cont.isActive) cont.resume(false) },
                )
            }
            if (!allowed) throw ToolExecutionException("needs_human", "Click stopped by user")
            AiToolHelpers.evalJs(wv, "(function(){var el=document.elementFromPoint($x,$y);if(el)el.click();})();")
            return JSONObject().put("clicked", true).put("approved", true)
        }
        if (!raw.startsWith("clicked")) throw ToolExecutionException("selector_not_found", "No element at ($x,$y)")
        return JSONObject().put("clicked", true).put("target", raw)
    }

    suspend fun typeText(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val selector = args.optString("selector")
        val text = args.optString("text")
        val wv = AiToolHelpers.requireWebView(tabId)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tabId)
        val escSel = AiToolHelpers.escapeJs(selector)
        val escVal = AiToolHelpers.escapeJs(text)
        val checkScript = "(function(){var el=document.querySelector('$escSel');if(!el)return 'missing';var t=(el.type||'').toLowerCase();if(t==='password')return 'password';if(t==='file')return 'file_upload';return 'ok';})();"
        when (AiToolHelpers.evalJs(wv, checkScript)) {
            "missing" -> throw ToolExecutionException("selector_not_found", "Element not found: $selector")
            "password", "file_upload" -> throw ToolExecutionException("needs_human", "Sensitive input requires user action")
        }
        AiToolHelpers.evalJs(
            wv,
            "(function(){var el=document.querySelector('$escSel');if(el)el.scrollIntoView({behavior:'smooth',block:'center'});})();",
        )
        delay(300L)
        AiToolHelpers.publishElementTarget(wv, selector, args.optString("label").ifBlank { "Typing text" })
        val speedDelay = AiConnectorStore.automationSpeed.value.typingDelayMs
        if (speedDelay > 0L) delay((speedDelay * text.length.coerceAtMost(12)).coerceAtMost(600L))
        val setScript = """
            (function(){
              var el=document.querySelector('$escSel'); if(!el)return JSON.stringify({ok:false});
              el.focus();
              var proto=Object.getPrototypeOf(el);
              var d=Object.getOwnPropertyDescriptor(proto,'value')||Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value')||Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value');
              if(d&&d.set) d.set.call(el,'$escVal'); else el.value='$escVal';
              if(el._valueTracker) el._valueTracker.setValue('$escVal');
              el.dispatchEvent(new Event('input',{bubbles:true}));
              el.dispatchEvent(new Event('change',{bubbles:true}));
              return JSON.stringify({ok:true,length:(el.value||'').length});
            })();
        """.trimIndent()
        return runCatching { JSONObject(AiToolHelpers.evalJs(wv, setScript)) }.getOrElse { JSONObject().put("ok", false) }
    }

    suspend fun fillFormSteps(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val wv = AiToolHelpers.requireWebView(tabId)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tabId)
        val stepsArr = args.optJSONArray("steps") ?: throw ToolExecutionException("invalid_arguments", "steps must be a JSON array")
        val (ok, msg) = suspendCancellableCoroutine<Pair<Boolean, String>> { cont ->
            DomBridgeController.fillFields(wv, stepsArr.toString()) { success, message ->
                if (cont.isActive) cont.resume(success to message)
            }
        }
        if (!ok) throw ToolExecutionException("needs_human", msg)
        return runCatching { JSONObject(msg) }.getOrElse { JSONObject().put("success", true).put("message", msg) }
    }

    suspend fun selectOption(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val selector = args.optString("selector")
        val value = args.optString("value")
        val wv = AiToolHelpers.requireWebView(tabId)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tabId)
        val ok = suspendCancellableCoroutine<Boolean> { cont ->
            DomBridgeController.selectDropdown(wv, selector, value) { res ->
                if (cont.isActive) cont.resume(res)
            }
        }
        if (!ok) throw ToolExecutionException("selector_not_found", "Option '$value' not found for $selector")
        return JSONObject().put("selected", true).put("selector", selector).put("value", value)
    }

    suspend fun setDateOrSlider(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val escSel = AiToolHelpers.escapeJs(args.optString("selector"))
        val escVal = AiToolHelpers.escapeJs(args.optString("value"))
        val wv = AiToolHelpers.requireWebView(tabId)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tabId)
        val script = """
            (function(){
              var el=document.querySelector('$escSel'); if(!el) return JSON.stringify({ok:false});
              var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');
              if(d&&d.set) d.set.call(el,'$escVal'); else el.value='$escVal';
              el.dispatchEvent(new Event('input',{bubbles:true}));
              el.dispatchEvent(new Event('change',{bubbles:true}));
              return JSON.stringify({ok:true,value:el.value});
            })();
        """.trimIndent()
        val rawSel = args.optString("selector")
        val obj = runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)) }.getOrElse { JSONObject() }
        if (!obj.optBoolean("ok", false)) throw ToolExecutionException("selector_not_found", "Element not found: $rawSel")
        AiToolHelpers.publishElementTarget(wv, rawSel, "Setting value")
        return obj
    }

    suspend fun pressKey(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val key = args.optString("key")
        val escKey = AiToolHelpers.escapeJs(key)
        val wv = AiToolHelpers.requireWebView(tabId)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tabId)
        val keyCode = when (key.lowercase()) {
            "enter" -> 13
            "escape", "esc" -> 27
            "tab" -> 9
            "backspace" -> 8
            "space", " " -> 32
            "arrowdown" -> 40
            "arrowup" -> 38
            "arrowleft" -> 37
            "arrowright" -> 39
            else -> 0
        }
        val script = """
            (function(){
              var el=document.activeElement||document.body;
              var evs=['keydown','keypress','keyup'];
              for(var i=0;i<evs.length;i++){
                el.dispatchEvent(new KeyboardEvent(evs[i],{key:'$escKey',keyCode:$keyCode,which:$keyCode,bubbles:true,cancelable:true}));
              }
              if('$escKey'.toLowerCase()==='escape'&&el&&el.blur) el.blur();
              return JSON.stringify({ok:true,key:'$escKey',target:(el.tagName||'')});
            })();
        """.trimIndent()
        return runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)) }.getOrElse { JSONObject().put("ok", true) }
    }

    suspend fun waitForCondition(rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val wv = AiToolHelpers.requireWebView(tabId)
        val selector = AiToolHelpers.escapeJs(args.optString("selector"))
        val state = args.optString("state", "visible").lowercase()
        val textContains = AiToolHelpers.escapeJs(args.optString("text"))
        val timeoutMs = args.optLong("timeoutMs", 15_000L).coerceIn(500L, 42_000L)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            AiToolHelpers.pausePoint(rawId)
            val check = when {
                textContains.isNotBlank() -> "(function(){return ((document.body&&document.body.innerText||'').indexOf('$textContains')!==-1)?'true':'false';})();"
                selector.isNotBlank() && state == "hidden" -> "(function(){var el=document.querySelector('$selector');if(!el)return 'true';var s=getComputedStyle(el);return (s.display==='none'||s.visibility==='hidden'||el.offsetWidth===0)?'true':'false';})();"
                selector.isNotBlank() -> "(function(){var el=document.querySelector('$selector');if(!el)return 'false';var s=getComputedStyle(el);return (s.display!=='none'&&s.visibility!=='hidden'&&el.offsetWidth>0)?'true':'false';})();"
                else -> "true"
            }
            if (AiToolHelpers.evalJs(wv, check) == "true") {
                return JSONObject().put("matched", true).put("state", state)
            }
            delay(250L)
        }
        throw ToolExecutionException("timeout_wait-for-condition", "Condition not met within ${timeoutMs}ms")
    }
}
