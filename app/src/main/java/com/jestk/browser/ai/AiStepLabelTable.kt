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
        "open-url" to Triple("Opening page", "पेज खुल रहा है", "Page khul raha hai"),
        "browser-back-forward" to Triple("Navigating history", "आगे-पीछे जा रहे हैं", "History badal rahi hai"),
        "reload-page" to Triple("Reloading page", "पेज रीलोड हो रहा है", "Page reload ho raha hai"),
        "list-tabs" to Triple("Checking tabs", "टैब देख रहे हैं", "Tabs dekh rahe hain"),
        "open-tab" to Triple("Opening new tab", "नया टैब खुल रहा है", "Naya tab khul raha hai"),
        "switch-tab" to Triple("Switching tab", "टैब बदल रहे हैं", "Tab badal rahe hain"),
        "close-tab" to Triple("Closing tab", "टैब बंद हो रहा है", "Tab band ho raha hai"),
        "close-duplicate-tabs" to Triple("Cleaning extra tabs", "डुप्लिकेट टैब हट रहे", "Extra tabs hat rahe"),
        "inspect-screen" to Triple("Reading screen layout", "स्क्रीन पढ़ रहे हैं", "Screen padh rahe hain"),
        "read-viewport" to Triple("Reading visible text", "स्क्रीन टेक्स्ट पढ़ रहे", "Visible text padh rahe"),
        "read-full-page" to Triple("Reading full page", "पूरा पेज पढ़ रहे हैं", "Poora page padh rahe"),
        "extract-table" to Triple("Reading table rows", "टेबल डेटा निकाल रहे", "Table data nikal rahe"),
        "extract-cards" to Triple("Scanning page items", "पेज कार्ड पढ़ रहे हैं", "Page items scan ho rahe"),
        "extract-links-and-media" to Triple("Listing links & media", "लिंक व मीडिया देख रहे", "Links aur media mil rahe"),
        "read-pdf-or-canvas" to Triple("Checking PDF content", "PDF जाँच रहे हैं", "PDF check ho raha hai"),
        "get-page-diff" to Triple("Checking page changes", "पेज बदलाव जाँच रहे", "Page change check"),
        "scroll-page" to Triple("Scrolling page", "पेज स्क्रॉल हो रहा है", "Page scroll ho raha hai"),
        "scroll-to-element" to Triple("Moving to field", "फ़ील्ड पर जा रहे हैं", "Field par ja rahe hain"),
        "click-target" to Triple("Tapping control", "बटन दबा रहे हैं", "Button daba rahe hain"),
        "type-text" to Triple("Filling field", "फ़ील्ड भर रहे हैं", "Field bhar rahe hain"),
        "fill-form-steps" to Triple("Filling form steps", "फ़ॉर्म भर रहे हैं", "Form bhar rahe hain"),
        "select-option" to Triple("Selecting option", "विकल्प चुन रहे हैं", "Option chun rahe hain"),
        "set-date-or-slider" to Triple("Setting value", "मान सेट हो रहा है", "Value set ho rahi hai"),
        "press-key" to Triple("Pressing key", "कुंजी दबा रहे हैं", "Key daba rahe hain"),
        "wait-for-condition" to Triple("Waiting for page", "पेज का इंतज़ार है", "Page ka intezaar hai"),
        "control-media" to Triple("Updating media", "मीडिया बदल रहे हैं", "Media control ho raha"),
        "find-in-page" to Triple("Searching on page", "पेज में खोज रहे हैं", "Page me khoj rahe hain"),
        "get-clock-and-locale" to Triple("Reading time & locale", "समय देख रहे हैं", "Time check ho raha hai"),
        "get-bridge-health" to Triple("Checking link health", "कनेक्शन जाँच रहे हैं", "Link check ho raha hai"),
        "request-human-step" to Triple("Waiting for your tap", "आपकी मंज़ूरी चाहिए", "Aapki permission chahiye"),
        "execute-step-plan" to Triple("Running step plan", "स्टेप प्लान चल रहा", "Step plan chal raha hai"),
        "clear-highlights" to Triple("Clearing highlight", "हाइलाइट हटा रहे हैं", "Highlight hat raha hai"),
        "ui-new-tab" to Triple("Opening browser tab", "नया टैब खोल रहे", "Naya tab khol rahe"),
        "ui-open-search" to Triple("Opening search bar", "सर्च खोल रहे हैं", "Search khol rahe hain"),
        "ui-press-back" to Triple("Going back", "पीछे जा रहे हैं", "Peeche ja rahe hain"),
        "ui-focus-address" to Triple("Focusing address bar", "पता बार खोल रहे", "Address bar khul raha"),
        "ui-open-menu" to Triple("Opening browser menu", "मेनू खोल रहे हैं", "Menu khul raha hai"),
        "page-zoom" to Triple("Adjusting page zoom", "पेज ज़ूम बदल रहे", "Page zoom badal raha"),
        "resume-check" to Triple("Checking your edits", "आपके बदलाव जाँच रहे", "Aapke edits check"),
    )

    fun allEntries(): Map<String, Triple<String, String, String>> = table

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
            AiLabelLanguage.HINGLISH -> entry?.third ?: "Page par kaam jari"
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
