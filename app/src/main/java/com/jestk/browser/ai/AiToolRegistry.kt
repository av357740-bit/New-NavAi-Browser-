package com.jestk.browser.ai

import com.jestk.browser.ai.tools.AiActionTools
import com.jestk.browser.ai.tools.AiNavAndTabTools
import com.jestk.browser.ai.tools.AiReadAndExtractTools
import com.jestk.browser.ai.tools.AiSystemAndPlanTools
import com.jestk.browser.ai.tools.AiUiTools
import org.json.JSONObject

data class AiToolSpec(
    val name: String,
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    val requiredArgs: List<String> = emptyList(),
    val requiresMainThread: Boolean = false,
    val handler: suspend (rawId: Any?, args: JSONObject) -> JSONObject,
) {
    companion object {
        const val DEFAULT_TIMEOUT_MS = 15_000L
        const val READ_FULL_PAGE_TIMEOUT_MS = 30_000L
        const val WAIT_FOR_CONDITION_TIMEOUT_MS = 45_000L
    }
}

/** Registry of all 38 NavAI browser automation tools (32 bridge + 6 UI controls). */
internal object AiToolRegistry {

    private val specs: Map<String, AiToolSpec> by lazy {
        listOf(
            // 1..8 Navigation & Tab management
            AiToolSpec("open-url", requiredArgs = listOf("url"), requiresMainThread = true, handler = AiNavAndTabTools::openUrl),
            AiToolSpec("browser-back-forward", requiredArgs = listOf("direction"), requiresMainThread = true, handler = AiNavAndTabTools::backForward),
            AiToolSpec("reload-page", requiresMainThread = true, handler = AiNavAndTabTools::reloadPage),
            AiToolSpec("list-tabs", handler = AiNavAndTabTools::listTabs),
            AiToolSpec("open-tab", requiresMainThread = true, handler = AiNavAndTabTools::openTab),
            AiToolSpec("switch-tab", requiredArgs = listOf("tabId"), requiresMainThread = true, handler = AiNavAndTabTools::switchTab),
            AiToolSpec("close-tab", requiredArgs = listOf("tabId"), requiresMainThread = true, handler = AiNavAndTabTools::closeTab),
            AiToolSpec("close-duplicate-tabs", requiresMainThread = true, handler = AiNavAndTabTools::closeDuplicateTabs),

            // 9..16 Reading & Extraction
            AiToolSpec("inspect-screen", requiresMainThread = true, handler = AiReadAndExtractTools::inspectScreen),
            AiToolSpec("read-viewport", requiresMainThread = true, handler = AiReadAndExtractTools::readViewport),
            AiToolSpec("read-full-page", timeoutMs = AiToolSpec.READ_FULL_PAGE_TIMEOUT_MS, requiresMainThread = true, handler = AiReadAndExtractTools::readFullPage),
            AiToolSpec("extract-table", requiresMainThread = true, handler = AiReadAndExtractTools::extractTable),
            AiToolSpec("extract-cards", requiresMainThread = true, handler = AiReadAndExtractTools::extractCards),
            AiToolSpec("extract-links-and-media", requiresMainThread = true, handler = AiReadAndExtractTools::extractLinksAndMedia),
            AiToolSpec("read-pdf-or-canvas", requiresMainThread = true, handler = AiReadAndExtractTools::readPdfOrCanvas),
            AiToolSpec("get-page-diff", requiresMainThread = true, handler = AiReadAndExtractTools::getPageDiff),

            // 17..25 Actions & Forms
            AiToolSpec("scroll-page", requiresMainThread = true, handler = AiActionTools::scrollPage),
            AiToolSpec("scroll-to-element", requiredArgs = listOf("selector"), requiresMainThread = true, handler = AiActionTools::scrollToElement),
            AiToolSpec("click-target", requiresMainThread = true, handler = AiActionTools::clickTarget),
            AiToolSpec("type-text", requiredArgs = listOf("selector", "text"), requiresMainThread = true, handler = AiActionTools::typeText),
            AiToolSpec("fill-form-steps", requiredArgs = listOf("steps"), requiresMainThread = true, handler = AiActionTools::fillFormSteps),
            AiToolSpec("select-option", requiredArgs = listOf("selector", "value"), requiresMainThread = true, handler = AiActionTools::selectOption),
            AiToolSpec("set-date-or-slider", requiredArgs = listOf("selector", "value"), requiresMainThread = true, handler = AiActionTools::setDateOrSlider),
            AiToolSpec("press-key", requiredArgs = listOf("key"), requiresMainThread = true, handler = AiActionTools::pressKey),
            AiToolSpec("wait-for-condition", timeoutMs = AiToolSpec.WAIT_FOR_CONDITION_TIMEOUT_MS, requiresMainThread = true, handler = AiActionTools::waitForCondition),

            // 26..32 Media, System, Health, Human Pause, Plan, Highlights
            AiToolSpec("control-media", requiredArgs = listOf("action"), requiresMainThread = true, handler = AiSystemAndPlanTools::controlMedia),
            AiToolSpec("find-in-page", requiresMainThread = true, handler = AiSystemAndPlanTools::findInPage),
            AiToolSpec("get-clock-and-locale", handler = AiSystemAndPlanTools::getClockAndLocale),
            AiToolSpec("get-bridge-health", handler = AiSystemAndPlanTools::getBridgeHealth),
            AiToolSpec("request-human-step", timeoutMs = AiProtocolConstants.MAX_PAUSE_HOLD_MS, requiredArgs = listOf("reason"), requiresMainThread = true, handler = AiSystemAndPlanTools::requestHumanStep),
            AiToolSpec("execute-step-plan", timeoutMs = AiToolSpec.WAIT_FOR_CONDITION_TIMEOUT_MS, requiredArgs = listOf("steps"), requiresMainThread = true, handler = AiSystemAndPlanTools::executeStepPlan),
            AiToolSpec("clear-highlights", requiresMainThread = true, handler = AiSystemAndPlanTools::clearHighlights),

            // 33..37 Browser UI Controls (V6 F9)
            AiToolSpec("ui-new-tab", requiresMainThread = true, handler = AiUiTools::uiNewTab),
            AiToolSpec("ui-open-search", requiresMainThread = true, handler = AiUiTools::uiOpenSearch),
            AiToolSpec("ui-press-back", requiresMainThread = true, handler = AiUiTools::uiPressBack),
            AiToolSpec("ui-focus-address", requiresMainThread = true, handler = AiUiTools::uiFocusAddress),
            AiToolSpec("ui-open-menu", requiresMainThread = true, handler = AiUiTools::uiOpenMenu),
            AiToolSpec("page-zoom", requiresMainThread = true, handler = AiUiTools::pageZoom),
        ).associateBy { it.name }
    }

    private val camelBoundaryRegex = Regex("([a-z0-9])([A-Z])")

    fun normalizeToolName(name: String): String {
        val trimmed = name.trim()
        val kebab = trimmed.replace(camelBoundaryRegex, "$1-$2").lowercase()
            .replace('_', '-')
            .replace(' ', '-')
        return kebab
            .removePrefix("navai-")
            .removePrefix("browser-")
            .trim('-')
    }

    fun lookup(name: String): AiToolSpec? {
        val direct = name.trim().lowercase()
        specs[direct]?.let { return it }
        val normalized = normalizeToolName(name)
        specs[normalized]?.let { return it }
        // Keep compatibility if a caller sends "browser-back-forward" (prefix stripped -> "back-forward").
        val rawKebab = name.trim().replace(camelBoundaryRegex, "$1-$2").lowercase()
            .replace('_', '-')
            .replace(' ', '-')
            .removePrefix("navai-")
            .trim('-')
        return specs[rawKebab]
    }

    fun allToolNames(): List<String> = specs.keys.toList()
}
