package com.jestk.browser.ai.tools

import com.jestk.browser.ai.AiActionBannerController
import com.jestk.browser.ai.AiAutomationSpeed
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
        val tab = AiToolHelpers.guardTab(tabId)
        val (to, deltaY) = AiOpenApiCompat.resolveScroll(args)
        val requestedDur = if (args.has("durationMs")) args.optInt("durationMs", -1).takeIf { it > 0 } else null
        val durMs = AiToolHelpers.smoothDurationMs(requestedDur)
        val bannerText = when {
            to == "top" -> "Scrolling up"
            to == "bottom" -> "Scrolling down"
            deltaY < 0 -> "Scrolling up"
            else -> "Scrolling down"
        }
        AiActionBannerController.show(bannerText)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val payload = JSONObject().put("to", to).put("deltaY", deltaY).put("durationMs", durMs)
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(tab.id, "scroll", payload)
                .getOrElse { err -> throw ToolExecutionException("gecko_bridge_unavailable", "GeckoView scroll unavailable: ${err.message}") }
            delay(durMs.toLong() + 100L)
            return runCatching { JSONObject(geckoRaw).put("engine", "geckoview") }
                .getOrElse { JSONObject().put("scrollY", 0).put("engine", "geckoview") }
        }
        val targetExpr = when (to) {
            "top" -> "0"
            "bottom" -> "(document.documentElement.scrollHeight||document.body.scrollHeight||0)"
            else -> "startY+($deltaY)"
        }
        AiToolHelpers.evalJs(wv, AiToolHelpers.smoothScrollToScript(targetExpr, durMs))
        delay(durMs.toLong() + 120L)
        val finalY = AiToolHelpers.evalJs(wv, "String(Math.round(window.pageYOffset||window.scrollY||0))").toIntOrNull() ?: 0
        return JSONObject().put("scrollY", finalY).put("engine", "webview")
    }

    suspend fun scrollToElement(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val rawSelector = AiOpenApiCompat.resolveSelector(args)
        val navaiId = AiOpenApiCompat.resolveNavaiId(args)
        val textMatch = AiOpenApiCompat.resolveTextMatch(args)
        if (rawSelector.isEmpty() && navaiId.isEmpty() && textMatch.isEmpty()) {
            throw ToolExecutionException("invalid_arguments", "Provide selector, navaiId, or textMatch")
        }
        val tab = AiToolHelpers.guardTab(tabId)
        val durMs = AiToolHelpers.smoothDurationMs(null)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val payload = JSONObject().put("durationMs", durMs)
            if (rawSelector.isNotEmpty()) payload.put("selector", rawSelector)
            if (navaiId.isNotEmpty()) payload.put("navaiId", navaiId)
            if (textMatch.isNotEmpty()) payload.put("textMatch", textMatch)
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(tab.id, "scroll", payload)
                .getOrElse { err -> throw ToolExecutionException(AiGeckoToolDispatch.classifyError(err), "GeckoView scroll failed: ${err.message}") }
            val obj = runCatching { JSONObject(geckoRaw) }.getOrElse { JSONObject() }
            AiActionBannerController.show(if (obj.optString("dir") == "up") "Scrolling up" else "Scrolling down")
            delay(durMs.toLong() + 60L)
            AiToolHelpers.publishTargetObject(obj.optJSONObject("target"), "Scrolling to element")
            return obj.put("engine", "geckoview")
        }
        val selector = AiToolHelpers.escapeJs(rawSelector)
        val escText = AiToolHelpers.escapeJs(textMatch.lowercase())
        val script = """
            (function(){
              var el='${selector}'?document.querySelector('${selector}'):null;
              if(!el&&'${escText}'){
                var cands=document.querySelectorAll('a,button,input,select,textarea,[role="button"],[role="link"],label,h1,h2,h3,h4');
                for(var i=0;i<cands.length;i++){ var t=(cands[i].innerText||cands[i].value||cands[i].placeholder||cands[i].getAttribute('aria-label')||'').toLowerCase(); if(t.indexOf('${escText}')!==-1){el=cands[i];break;} }
              }
              if(!el) return JSON.stringify({found:false});
              var r=el.getBoundingClientRect();
              var startY=window.pageYOffset||document.documentElement.scrollTop||0;
              var endY=Math.max(0,startY+r.top-((window.innerHeight||0)*0.42));
              var dur=$durMs;
              var t0=(window.performance&&performance.now)?performance.now():Date.now();
              function step(now){
                var cur=(now!==undefined)?now:((window.performance&&performance.now)?performance.now():Date.now());
                var p=Math.min(1,Math.max(0,(cur-t0)/dur));
                var e=p<0.5?4*p*p*p:1-Math.pow(-2*p+2,3)/2;
                window.scrollTo(0,startY+(endY-startY)*e);
                if(p<1) window.requestAnimationFrame(step);
              }
              if(window.requestAnimationFrame) window.requestAnimationFrame(step);
              else el.scrollIntoView({behavior:'smooth',block:'center'});
              return JSON.stringify({found:true,dir:endY<startY?'up':'down',rect:{x:Math.round(r.left),y:Math.round(r.top),w:Math.round(r.width),h:Math.round(r.height)}});
            })();
        """.trimIndent()
        val obj = runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)) }.getOrElse { JSONObject() }
        if (!obj.optBoolean("found", false)) {
            throw ToolExecutionException("selector_not_found", "Element not found: ${rawSelector.ifEmpty { navaiId.ifEmpty { textMatch } }}")
        }
        AiActionBannerController.show(if (obj.optString("dir") == "up") "Scrolling up" else "Scrolling down")
        delay(durMs.toLong() + 60L)
        if (rawSelector.isNotEmpty()) AiToolHelpers.publishElementTarget(wv, rawSelector, "Scrolling to element")
        return obj.put("engine", "webview")
    }

    suspend fun clickTarget(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val selector = AiOpenApiCompat.resolveSelector(args)
        val navaiId = AiOpenApiCompat.resolveNavaiId(args)
        val textMatch = AiOpenApiCompat.resolveTextMatch(args)
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            if (selector.isBlank() && navaiId.isBlank() && textMatch.isBlank()) {
                throw ToolExecutionException("invalid_arguments", "Provide selector, navaiId, or textMatch")
            }
            val payload = JSONObject().put("durationMs", AiToolHelpers.smoothDurationMs(null).coerceAtMost(420))
            if (selector.isNotBlank()) payload.put("selector", selector)
            if (navaiId.isNotBlank()) payload.put("navaiId", navaiId)
            if (textMatch.isNotBlank()) payload.put("textMatch", textMatch)
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(tab.id, "click", payload)
                .getOrElse { err -> throw ToolExecutionException(AiGeckoToolDispatch.classifyError(err), "GeckoView click failed: ${err.message}") }
            val obj = runCatching { JSONObject(geckoRaw) }.getOrElse { JSONObject() }
            AiToolHelpers.publishTargetObject(obj.optJSONObject("target"), "Clicking target")
            AiActionBannerController.show("Clicking")
            return JSONObject().put("clicked", true).put("selector", selector.ifBlank { navaiId.ifBlank { textMatch } }).put("engine", "geckoview")
        }
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
        if (selector.isNotBlank()) {
            val clicked = suspendCancellableCoroutine<Boolean> { cont ->
                DomBridgeController.clickElement(wv, selector) { ok -> if (cont.isActive) cont.resume(ok) }
            }
            if (!clicked) throw ToolExecutionException("selector_not_found", "Click failed or stopped on: $selector")
            return JSONObject().put("clicked", true).put("selector", selector).put("engine", "webview")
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
              var txt=((el.innerText||el.value||el.getAttribute('aria-label')||'')+'').toLowerCase().trim();
              var explicitType=(el.getAttribute('type')||'').toLowerCase();
              var inForm=!!(el.closest&&el.closest('form'));
              var payRe=/\b(pay now|make payment|proceed to pay|complete payment|checkout|buy now|place order|upi pay|card payment)\b/i;
              var paySafeRe=/\b(cancel|back|close|help|info|menu|summary|history|faq|policy|details|terms|refund|status)\b/i;
              var safeRe=/\b(next|prev|previous|back|skip|check|hint|option|answer|save|draft|search|filter|sort|clear|reset|close|cancel|menu|toggle|tab|expand|collapse|show|hide|ok|got it|continue|start|retry|mark|review|explain|solution)\b/i;
              var finalSubmitRe=/\b(final submit|submit application|submit form|place order|confirm order|confirm booking|complete purchase|register now|send message|apply now|finish\s*&\s*submit|submit test)\b/i;
              var isPayment=payRe.test(txt)&&!paySafeRe.test(txt);
              var isExplicitFormSubmit=inForm&&((tag==='input'&&explicitType==='submit')||(tag==='button'&&explicitType==='submit'));
              var isSubmit=finalSubmitRe.test(txt)||(isExplicitFormSubmit&&!safeRe.test(txt));
              if(isPayment)return 'needs_pause_payment';
              if(isSubmit)return 'needs_pause_submit';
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
        val selector = AiOpenApiCompat.resolveSelector(args)
        val navaiId = AiOpenApiCompat.resolveNavaiId(args)
        val textMatch = AiOpenApiCompat.resolveTextMatch(args)
        val text = args.optString("text")
        if (selector.isBlank() && navaiId.isBlank() && textMatch.isBlank()) {
            throw ToolExecutionException("invalid_arguments", "Provide selector, navaiId, or textMatch")
        }
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            AiActionBannerController.show("Filling field")
            val payload = JSONObject().put("value", text)
            if (selector.isNotBlank()) payload.put("selector", selector)
            if (navaiId.isNotBlank()) payload.put("navaiId", navaiId)
            if (textMatch.isNotBlank()) payload.put("textMatch", textMatch)
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(tab.id, "fill", payload)
                .getOrElse { err -> throw ToolExecutionException(AiGeckoToolDispatch.classifyError(err), "GeckoView fill failed: ${err.message}") }
            val obj = runCatching { JSONObject(geckoRaw) }.getOrElse { JSONObject().put("ok", true) }
            AiToolHelpers.publishTargetObject(
                obj.optJSONObject("target"),
                args.optString("label").ifBlank { "Typing" },
                previewText = text.take(60),
            )
            val waitMs = when (AiConnectorStore.automationSpeed.value) {
                AiAutomationSpeed.FAST -> 180L
                AiAutomationSpeed.NORMAL -> 360L
                AiAutomationSpeed.SLOW -> 600L
            }
            delay(waitMs)
            AiConnectorStore.visualTarget.value?.let { AiConnectorStore.updateVisualTarget(it.copy(previewText = null)) }
            return obj.put("ok", true).put("engine", "geckoview")
        }
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
        val escSel = AiToolHelpers.escapeJs(selector)
        val escTextMatch = AiToolHelpers.escapeJs(textMatch.lowercase())
        val escVal = AiToolHelpers.escapeJs(text)
        val checkScript = "(function(){var el='$escSel'?document.querySelector('$escSel'):null;if(!el&&'$escTextMatch'){var cs=document.querySelectorAll('input,textarea,[contenteditable]');for(var i=0;i<cs.length;i++){var lb=(cs[i].placeholder||cs[i].getAttribute('aria-label')||cs[i].name||'').toLowerCase();if(lb.indexOf('$escTextMatch')!==-1){el=cs[i];break;}}}if(!el)return 'missing';var t=(el.type||'').toLowerCase();if(t==='password')return 'password';if(t==='file')return 'file_upload';return 'ok';})();"
        when (AiToolHelpers.evalJs(wv, checkScript)) {
            "missing" -> throw ToolExecutionException("selector_not_found", "Element not found: ${selector.ifBlank { navaiId.ifBlank { textMatch } }}")
            "password", "file_upload" -> throw ToolExecutionException("needs_human", "Sensitive input requires user action")
        }
        AiToolHelpers.evalJs(
            wv,
            "(function(){var el='$escSel'?document.querySelector('$escSel'):null;if(!el)return;var r=el.getBoundingClientRect();var sy=window.pageYOffset||document.documentElement.scrollTop||0;var ey=Math.max(0,sy+r.top-((window.innerHeight||0)*0.42));var d=ey-sy;if(Math.abs(d)<16)return;var t0=(window.performance&&performance.now)?performance.now():Date.now();function st(n){var c=(n!==undefined)?n:((window.performance&&performance.now)?performance.now():Date.now());var p=Math.min(1,Math.max(0,(c-t0)/220));var e=p<0.5?4*p*p*p:1-Math.pow(-2*p+2,3)/2;window.scrollTo(0,sy+d*e);if(p<1)window.requestAnimationFrame(st);}if(window.requestAnimationFrame)window.requestAnimationFrame(st);else el.scrollIntoView({behavior:'smooth',block:'center'});})();",
        )
        delay(240L)
        if (selector.isNotBlank()) {
            AiToolHelpers.publishElementTarget(
                webView = wv,
                selector = selector,
                label = args.optString("label").ifBlank { "Typing" },
                previewText = text.take(60),
            )
        }
        AiActionBannerController.show("Filling field")
        val speed = AiConnectorStore.automationSpeed.value
        val previewWaitMs = when (speed) {
            AiAutomationSpeed.FAST -> 220L
            AiAutomationSpeed.NORMAL -> 360L
            AiAutomationSpeed.SLOW -> 600L
        }
        delay(previewWaitMs)
        val speedDelay = speed.typingDelayMs
        if (speedDelay > 0L) delay((speedDelay * text.length.coerceAtMost(8)).coerceAtMost(320L))
        val setScript = """
            (function(){
              var el='$escSel'?document.querySelector('$escSel'):null;
              if(!el&&'$escTextMatch'){var cs=document.querySelectorAll('input,textarea,[contenteditable]');for(var i=0;i<cs.length;i++){var lb=(cs[i].placeholder||cs[i].getAttribute('aria-label')||cs[i].name||'').toLowerCase();if(lb.indexOf('$escTextMatch')!==-1){el=cs[i];break;}}}
              if(!el)return JSON.stringify({ok:false});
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
        val result = runCatching { JSONObject(AiToolHelpers.evalJs(wv, setScript)) }.getOrElse { JSONObject().put("ok", false) }
        AiConnectorStore.visualTarget.value?.let { AiConnectorStore.updateVisualTarget(it.copy(previewText = null)) }
        return result.put("engine", "webview")
    }

    suspend fun fillFormSteps(rawId: Any?, args: JSONObject): JSONObject {
        AiToolHelpers.pausePoint(rawId)
        val tabId = args.optString("tabId").ifBlank { null }
        val stepsArr = AiOpenApiCompat.normalizeFormFields(args)
            ?: throw ToolExecutionException("invalid_arguments", "Provide fields or steps as a JSON array")
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) return AiGeckoToolDispatch.fillForm(tab.id, stepsArr)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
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
        val selector = AiOpenApiCompat.resolveSelector(args)
        val navaiId = AiOpenApiCompat.resolveNavaiId(args)
        val textMatch = AiOpenApiCompat.resolveTextMatch(args)
        val value = AiOpenApiCompat.resolveOptionValue(args)
        if ((selector.isBlank() && navaiId.isBlank() && textMatch.isBlank()) || value.isBlank()) {
            throw ToolExecutionException("invalid_arguments", "Provide selector/navaiId/textMatch and valueOrLabel/value")
        }
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) return AiGeckoToolDispatch.selectOption(tab.id, selector, navaiId, textMatch, value)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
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
        val rawSel = AiOpenApiCompat.resolveSelector(args)
        val navaiId = AiOpenApiCompat.resolveNavaiId(args)
        val textMatch = AiOpenApiCompat.resolveTextMatch(args)
        if (rawSel.isBlank() && navaiId.isBlank() && textMatch.isBlank()) {
            throw ToolExecutionException("invalid_arguments", "Provide selector, navaiId, or textMatch")
        }
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) return AiGeckoToolDispatch.setValue(tab.id, rawSel, navaiId, textMatch, args.optString("value"))
        val escSel = AiToolHelpers.escapeJs(rawSel)
        val escVal = AiToolHelpers.escapeJs(args.optString("value"))
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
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
        val rawSel = AiOpenApiCompat.resolveSelector(args)
        val navaiId = AiOpenApiCompat.resolveNavaiId(args)
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) return AiGeckoToolDispatch.pressKey(tab.id, args, rawSel, navaiId)
        val targetSel = AiToolHelpers.escapeJs(rawSel)
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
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
              var el=('$targetSel'?document.querySelector('$targetSel'):null)||document.activeElement||document.body;
              if(el&&el.focus) el.focus();
              var evs=['keydown','keypress','keyup'];
              for(var i=0;i<evs.length;i++){
                el.dispatchEvent(new KeyboardEvent(evs[i],{key:'$escKey',keyCode:$keyCode,which:$keyCode,ctrlKey:${args.optBoolean("ctrl", false)},shiftKey:${args.optBoolean("shift", false)},altKey:${args.optBoolean("alt", false)},bubbles:true,cancelable:true}));
              }
              if('$escKey'.toLowerCase()==='escape'&&el&&el.blur) el.blur();
              return JSON.stringify({ok:true,key:'$escKey',target:(el.tagName||'')});
            })();
        """.trimIndent()
        return runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)) }.getOrElse { JSONObject().put("ok", true) }
    }

    suspend fun waitForCondition(rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val rawSel = AiOpenApiCompat.resolveSelector(args)
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = com.jestk.browser.ai.AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) return AiGeckoToolDispatch.waitForCondition(rawId, tab.id, args, rawSel)
        val selector = AiToolHelpers.escapeJs(rawSel)
        val state = args.optString("state", "visible").lowercase()
        val textAppears = AiToolHelpers.escapeJs(args.optString("textAppears").ifBlank { args.optString("text") })
        val textDisappears = AiToolHelpers.escapeJs(args.optString("textDisappears"))
        val urlContains = AiToolHelpers.escapeJs(args.optString("urlContains"))
        val timeoutMs = args.optLong("timeoutMs", 15_000L).coerceIn(500L, 42_000L)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            AiToolHelpers.pausePoint(rawId)
            val check = when {
                textAppears.isNotBlank() -> "(function(){return ((document.body&&document.body.innerText||'').indexOf('$textAppears')!==-1)?'true':'false';})();"
                textDisappears.isNotBlank() -> "(function(){return ((document.body&&document.body.innerText||'').indexOf('$textDisappears')===-1)?'true':'false';})();"
                urlContains.isNotBlank() -> "(function(){return (location.href.indexOf('$urlContains')!==-1)?'true':'false';})();"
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
