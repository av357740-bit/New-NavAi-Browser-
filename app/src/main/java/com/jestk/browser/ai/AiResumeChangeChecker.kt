package com.jestk.browser.ai

import android.os.Handler
import android.os.Looper
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

data class PausePageSnapshot(
    val tabId: String,
    val url: String,
    val fields: Map<String, String>,
    val textHash: Int,
)

/**
 * Captures the page URL + form field values when AI pauses and diffs them when the owner
 * taps Play/Resume (V6 F10.4–F10.5). Preserves every owner-edited value and reports a
 * short one-line summary.
 */
object AiResumeChangeChecker {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _lastSummary = MutableStateFlow<String?>(null)
    val lastSummary: StateFlow<String?> = _lastSummary.asStateFlow()

    @Volatile
    private var snapshotAtPause: PausePageSnapshot? = null

    @Volatile
    private var pendingResumeDiff: String? = null

    fun consumePendingDiff(): String? {
        val value = pendingResumeDiff
        pendingResumeDiff = null
        return value
    }

    private const val READ_FIELDS_JS = """
        (function(){
          var map={};
          var els=document.querySelectorAll('input,select,textarea');
          for(var i=0;i<els.length&&i<80;i++){
            var el=els[i];
            var t=(el.type||'').toLowerCase();
            if(t==='password'||t==='file'||t==='hidden') continue;
            var key=el.name||el.id||el.getAttribute('aria-label')||el.placeholder||(el.tagName.toLowerCase()+'_'+i);
            var val=(t==='checkbox'||t==='radio')?(el.checked?'checked':'unchecked'):(el.value||'');
            map[key]=String(val).slice(0,120);
          }
          var bodyText=(document.body&&document.body.innerText||'').slice(0,8000);
          return JSON.stringify({url:location.href,fields:map,textLen:bodyText.length});
        })();
    """

    fun capturePauseSnapshot() {
        val tab = AiBrowserBridge.activeTab() ?: return
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val geckoUrl = AiBrowserBridge.geckoControllerFor(tab.id)?.currentUrl?.value.orEmpty().ifBlank { tab.url }
            snapshotAtPause = PausePageSnapshot(tabId = tab.id, url = geckoUrl, fields = emptyMap(), textHash = tab.title.hashCode())
            scope.launch {
                val res = AiGeckoBridgeHost.sendDomAction(tab.id, "page_summary", JSONObject().put("maxTextLength", 4000))
                res.getOrNull()?.let { raw ->
                    val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@let
                    snapshotAtPause = PausePageSnapshot(
                        tabId = tab.id,
                        url = obj.optString("url").ifBlank { geckoUrl },
                        fields = emptyMap(),
                        textHash = obj.optInt("length", obj.optString("text").length),
                    )
                }
            }
            return
        }
        runOnMain {
            wv.evaluateJavascript(READ_FIELDS_JS) { raw ->
                val obj = runCatching { JSONObject(cleanJs(raw)) }.getOrNull() ?: return@evaluateJavascript
                snapshotAtPause = PausePageSnapshot(
                    tabId = tab.id,
                    url = obj.optString("url"),
                    fields = parseFields(obj.optJSONObject("fields")),
                    textHash = obj.optInt("textLen", 0),
                )
            }
        }
    }

    fun checkAfterResume(onResult: ((String?) -> Unit)? = null) {
        val before = snapshotAtPause
        snapshotAtPause = null
        val tab = AiBrowserBridge.activeTab()
        if (before == null || tab == null) {
            onResult?.invoke(null)
            return
        }
        AiStepStatusController.updateStep("resume-check", AiStepLabelTable.labelFor("resume-check"))
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val afterUrl = AiBrowserBridge.geckoControllerFor(tab.id)?.currentUrl?.value.orEmpty().ifBlank { tab.url }
            val urlChanged = afterUrl != before.url && afterUrl.isNotBlank()
            val summary = if (urlChanged) "Page changed · पेज बदला, आपकी जाँच" else null
            if (summary != null) {
                pendingResumeDiff = "URL changed from ${before.url} to $afterUrl"
                _lastSummary.value = summary
            }
            onResult?.invoke(summary)
            return
        }
        runOnMain {
            wv.evaluateJavascript(READ_FIELDS_JS) { raw ->
                val obj = runCatching { JSONObject(cleanJs(raw)) }.getOrNull()
                if (obj == null) {
                    onResult?.invoke(null)
                    return@evaluateJavascript
                }
                val afterUrl = obj.optString("url")
                val afterFields = parseFields(obj.optJSONObject("fields"))
                val changedKeys = afterFields.entries
                    .filter { (k, v) -> before.fields[k] != v }
                    .map { it.key }
                val urlChanged = afterUrl != before.url && afterUrl.isNotBlank()
                val summary = when {
                    urlChanged -> "Page changed · पेज बदला"
                    changedKeys.isNotEmpty() -> {
                        val preview = changedKeys.take(2).joinToString(", ")
                        "Edited: $preview · बदलाव सुरक्षित"
                    }
                    else -> null
                }
                if (urlChanged) {
                    pendingResumeDiff = "URL changed from ${before.url} to $afterUrl"
                } else if (changedKeys.isNotEmpty()) {
                    pendingResumeDiff = "Owner edited fields during pause: ${changedKeys.joinToString(", ")}"
                }
                _lastSummary.value = summary
                if (urlChanged) {
                    scope.launch {
                        val answer = AiQuestionController.ask(
                            question = "Page changed while paused · पॉज़ के दौरान पेज बदल गया। How should NavAI continue?",
                            suggestions = listOf("Continue here", "Go back", "Pause here"),
                            placeholder = "Type your choice…",
                        )
                        when (answer?.lowercase()) {
                            "go back" -> AiBrowserBridge.dispatchEvent(BrowserUiEvent.HandleBackPress)
                            "pause here" -> AiRunPauseController.pause()
                        }
                    }
                }
                onResult?.invoke(summary)
            }
        }
    }

    fun clearSummary() {
        _lastSummary.value = null
    }

    private fun parseFields(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optString(k)
        }
        return out
    }

    private fun cleanJs(raw: String?): String {
        if (raw == null || raw == "null") return ""
        val trimmed = raw.trim()
        return if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            runCatching { JSONObject("{\"v\":$trimmed}").getString("v") }.getOrDefault("")
        } else {
            trimmed
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }
}
