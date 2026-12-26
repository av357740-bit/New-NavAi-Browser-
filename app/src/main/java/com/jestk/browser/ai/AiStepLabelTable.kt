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
import java.util.Locale

enum class AiLabelLanguage { EN, HI, HINGLISH }

/**
 * Single source of truth for top-strip narration labels across EN, HI, and Hinglish.
 * Contract: every label is strictly under 40 characters and never contains the banned word.
 */
object AiStepLabelTable {

    const val MAX_LABEL_LENGTH = 40

    private val table: Map<String, Triple<String, String, String>> = mapOf(
        "open-url" to Triple("Opening page", "पेज खुल रहा है", "Opening · पेज खुल रहा है"),
        "browser-back-forward" to Triple("Navigating history", "आगे-पीछे जा रहे हैं", "History · आगे-पीछे"),
        "reload-page" to Triple("Reloading page", "पेज रीलोड हो रहा है", "Reload · पेज रीलोड"),
        "list-tabs" to Triple("Checking tabs", "टैब देख रहे हैं", "Tabs · टैब देख रहे"),
        "open-tab" to Triple("Opening new tab", "नया टैब खुल रहा है", "New tab · नया टैब"),
        "switch-tab" to Triple("Switching tab", "टैब बदल रहे हैं", "Switch · टैब बदल रहे"),
        "close-tab" to Triple("Closing tab", "टैब बंद हो रहा है", "Close · टैब बंद"),
        "close-duplicate-tabs" to Triple("Cleaning extra tabs", "डुप्लिकेट टैब हट रहे", "Tabs · अतिरिक्त टैब हटाना"),
        "inspect-screen" to Triple("Reading screen layout", "स्क्रीन पढ़ रहे हैं", "Inspect · स्क्रीन जाँच"),
        "read-viewport" to Triple("Reading visible text", "स्क्रीन टेक्स्ट पढ़ रहे", "Read · स्क्रीन टेक्स्ट"),
        "read-full-page" to Triple("Reading full page", "पूरा पेज पढ़ रहे हैं", "Read · पूरा पेज"),
        "extract-table" to Triple("Reading table rows", "टेबल डेटा निकाल रहे", "Table · टेबल डेटा"),
        "extract-cards" to Triple("Scanning page items", "पेज कार्ड पढ़ रहे हैं", "Cards · पेज आइटम"),
        "extract-links-and-media" to Triple("Listing links & media", "लिंक व मीडिया देख रहे", "Links · लिंक व मीडिया"),
        "read-pdf-or-canvas" to Triple("Checking PDF content", "PDF जाँच रहे हैं", "PDF · सामग्री जाँच"),
        "get-page-diff" to Triple("Checking page changes", "पेज बदलाव जाँच रहे", "Diff · पेज बदलाव"),
        "scroll-page" to Triple("Scrolling page", "पेज स्क्रॉल हो रहा है", "Scroll · पेज स्क्रॉल"),
        "scroll-to-element" to Triple("Moving to field", "फ़ील्ड पर जा रहे हैं", "Move · फ़ील्ड पर"),
        "click-target" to Triple("Tapping control", "बटन दबा रहे हैं", "Click · बटन क्लिक"),
        "type-text" to Triple("Filling field", "फ़ील्ड भर रहे हैं", "Type · फ़ील्ड भर रहे"),
        "fill-form-steps" to Triple("Filling form steps", "फ़ॉर्म भर रहे हैं", "Form · फ़ॉर्म भर रहे"),
        "select-option" to Triple("Selecting option", "विकल्प चुन रहे हैं", "Select · विकल्प चयन"),
        "set-date-or-slider" to Triple("Setting value", "मान सेट हो रहा है", "Set · मान सेट"),
        "press-key" to Triple("Pressing key", "कुंजी दबा रहे हैं", "Key · कुंजी दबा रहे"),
        "wait-for-condition" to Triple("Waiting for page", "पेज का इंतज़ार है", "Wait · पेज इंतज़ार"),
        "control-media" to Triple("Updating media", "मीडिया बदल रहे हैं", "Media · मीडिया कंट्रोल"),
        "find-in-page" to Triple("Searching on page", "पेज में खोज रहे हैं", "Find · पेज में खोज"),
        "get-clock-and-locale" to Triple("Reading time & locale", "समय देख रहे हैं", "Clock · समय जाँच"),
        "get-bridge-health" to Triple("Checking link health", "कनेक्शन जाँच रहे हैं", "Health · कनेक्शन जाँच"),
        "request-human-step" to Triple("Waiting for your tap", "आपकी मंज़ूरी चाहिए", "Wait · आपकी मंज़ूरी"),
        "execute-step-plan" to Triple("Running step plan", "स्टेप प्लान चल रहा", "Plan · स्टेप प्लान"),
        "clear-highlights" to Triple("Clearing highlight", "हाइलाइट हटा रहे हैं", "Clear · हाइलाइट हटाना"),
        "ui-new-tab" to Triple("Opening browser tab", "नया टैब खोल रहे", "New tab · नया टैब"),
        "ui-open-search" to Triple("Opening search bar", "सर्च खोल रहे हैं", "Search · सर्च बार"),
        "ui-press-back" to Triple("Going back", "पीछे जा रहे हैं", "Back · पीछे जा रहे"),
        "ui-focus-address" to Triple("Focusing address bar", "पता बार खोल रहे", "Address · पता बार"),
        "ui-open-menu" to Triple("Opening browser menu", "मेनू खोल रहे हैं", "Menu · मेनू खोल रहे"),
        "page-zoom" to Triple("Adjusting page zoom", "पेज ज़ूम बदल रहे", "Zoom · पेज ज़ूम"),
        "resume-check" to Triple("Checking your edits", "आपके बदलाव जाँच रहे", "Resume · बदलाव जाँच"),
    )

    fun allEntries(): Map<String, Triple<String, String, String>> = table

    /** Never uses Hinglish: defaults to clean English + Hindi Devanagari mix. */
    fun defaultLanguage(): AiLabelLanguage = when (Locale.getDefault().language.lowercase(Locale.ROOT)) {
        "hi" -> AiLabelLanguage.HI
        else -> AiLabelLanguage.HINGLISH
    }

    fun labelFor(
        toolName: String,
        stepHint: String? = null,
        language: AiLabelLanguage = defaultLanguage(),
    ): String {
        val key = toolName.trim().lowercase(Locale.ROOT).removePrefix("navai_").replace('_', '-')
        val entry = table[key]
        val base = when (language) {
            AiLabelLanguage.EN -> entry?.first ?: "Working on page"
            AiLabelLanguage.HI -> entry?.second ?: "पेज पर काम जारी"
            AiLabelLanguage.HINGLISH -> entry?.third ?: "Working · काम जारी"
        }
        val cleanHint = stepHint?.trim().orEmpty()
        val combined = if (cleanHint.isNotEmpty() && cleanHint.length <= 14 && !cleanHint.contains(Regex("[.#\\[\\]>]"))) {
            "$base: $cleanHint"
        } else {
            base
        }
        return if (combined.length >= MAX_LABEL_LENGTH) combined.take(MAX_LABEL_LENGTH - 1) else combined
    }
}

/** Debounces rapid step label changes (~150 ms) so multi-field fills do not flicker. */
object AiStepStatusController {

    private const val DEBOUNCE_MS = 150L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var debounceJob: Job? = null

    private val _stepLabel = MutableStateFlow("")
    val stepLabel: StateFlow<String> = _stepLabel.asStateFlow()

    private val _stepVersion = MutableStateFlow(0L)
    val stepVersion: StateFlow<Long> = _stepVersion.asStateFlow()

    fun updateStep(@Suppress("UNUSED_PARAMETER") toolName: String, label: String) {
        val clean = label.trim().take(AiStepLabelTable.MAX_LABEL_LENGTH - 1)
        if (clean.isEmpty()) return
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(DEBOUNCE_MS)
            _stepLabel.value = clean
            _stepVersion.value = _stepVersion.value + 1L
        }
    }

    fun clear() {
        debounceJob?.cancel()
        debounceJob = null
        _stepLabel.value = ""
    }
}
