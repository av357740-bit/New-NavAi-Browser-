package com.jestk.browser.ai

import com.jestk.browser.ai.tools.AiActionTools
import com.jestk.browser.ai.tools.AiNavAndTabTools
import com.jestk.browser.ai.tools.AiReadAndExtractTools
import com.jestk.browser.ai.tools.AiSystemAndPlanTools
import org.json.JSONObject

data class AiToolSpec(
    val name: String,
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    val requiredArgs: List<String> = emptyList(),
    val handler: suspend (rawId: Any?, args: JSONObject) -> JSONObject,
) {
    companion object {
        const val DEFAULT_TIMEOUT_MS = 15_000L
        const val READ_FULL_PAGE_TIMEOUT_MS = 30_000L
        const val WAIT_FOR_CONDITION_TIMEOUT_MS = 45_000L
    }
}

/** Registry of all 32 NavAI browser automation tools with per-tool timeouts and schemas. */
internal object AiToolRegistry {

    private val specs: Map<String, AiToolSpec> by lazy {
        listOf(
            // 1..8 Navigation & Tab management
            AiToolSpec("open-url", requiredArgs = listOf("url"), handler = AiNavAndTabTools::openUrl),
            AiToolSpec("browser-back-forward", requiredArgs = listOf("direction"), handler = AiNavAndTabTools::backForward),
            AiToolSpec("reload-page", handler = AiNavAndTabTools::reloadPage),
            AiToolSpec("list-tabs", handler = AiNavAndTabTools::listTabs),
            AiToolSpec("open-tab", handler = AiNavAndTabTools::openTab),
            AiToolSpec("switch-tab", requiredArgs = listOf("tabId"), handler = AiNavAndTabTools::switchTab),
            AiToolSpec("close-tab", requiredArgs = listOf("tabId"), handler = AiNavAndTabTools::closeTab),
            AiToolSpec("close-duplicate-tabs", handler = AiNavAndTabTools::closeDuplicateTabs),

            // 9..16 Reading & Extraction
            AiToolSpec("inspect-screen", handler = AiReadAndExtractTools::inspectScreen),
            AiToolSpec("read-viewport", handler = AiReadAndExtractTools::readViewport),
            AiToolSpec("read-full-page", timeoutMs = AiToolSpec.READ_FULL_PAGE_TIMEOUT_MS, handler = AiReadAndExtractTools::readFullPage),
            AiToolSpec("extract-table", handler = AiReadAndExtractTools::extractTable),
            AiToolSpec("extract-cards", handler = AiReadAndExtractTools::extractCards),
            AiToolSpec("extract-links-and-media", handler = AiReadAndExtractTools::extractLinksAndMedia),
            AiToolSpec("read-pdf-or-canvas", handler = AiReadAndExtractTools::readPdfOrCanvas),
            AiToolSpec("get-page-diff", handler = AiReadAndExtractTools::getPageDiff),

            // 17..25 Actions & Forms
            AiToolSpec("scroll-page", handler = AiActionTools::scrollPage),
            AiToolSpec("scroll-to-element", requiredArgs = listOf("selector"), handler = AiActionTools::scrollToElement),
            AiToolSpec("click-target", handler = AiActionTools::clickTarget),
            AiToolSpec("type-text", requiredArgs = listOf("selector", "text"), handler = AiActionTools::typeText),
            AiToolSpec("fill-form-steps", requiredArgs = listOf("steps"), handler = AiActionTools::fillFormSteps),
            AiToolSpec("select-option", requiredArgs = listOf("selector", "value"), handler = AiActionTools::selectOption),
            AiToolSpec("set-date-or-slider", requiredArgs = listOf("selector", "value"), handler = AiActionTools::setDateOrSlider),
            AiToolSpec("press-key", requiredArgs = listOf("key"), handler = AiActionTools::pressKey),
            AiToolSpec("wait-for-condition", timeoutMs = AiToolSpec.WAIT_FOR_CONDITION_TIMEOUT_MS, handler = AiActionTools::waitForCondition),

            // 26..32 Media, System, Health, Human Pause, Plan, Highlights
            AiToolSpec("control-media", requiredArgs = listOf("action"), handler = AiSystemAndPlanTools::controlMedia),
            AiToolSpec("find-in-page", requiredArgs = listOf("query"), handler = AiSystemAndPlanTools::findInPage),
            AiToolSpec("get-clock-and-locale", handler = AiSystemAndPlanTools::getClockAndLocale),
            AiToolSpec("get-bridge-health", handler = AiSystemAndPlanTools::getBridgeHealth),
            AiToolSpec("request-human-step", timeoutMs = AiProtocolConstants.MAX_PAUSE_HOLD_MS, requiredArgs = listOf("reason"), handler = AiSystemAndPlanTools::requestHumanStep),
            AiToolSpec("execute-step-plan", timeoutMs = AiToolSpec.WAIT_FOR_CONDITION_TIMEOUT_MS, requiredArgs = listOf("steps"), handler = AiSystemAndPlanTools::executeStepPlan),
            AiToolSpec("clear-highlights", handler = AiSystemAndPlanTools::clearHighlights),
        ).associateBy { it.name }
    }

    fun lookup(name: String): AiToolSpec? {
        val direct = name.trim().lowercase()
        specs[direct]?.let { return it }
        val normalized = direct.removePrefix("navai_").replace('_', '-')
        return specs[normalized]
    }

    fun allToolNames(): List<String> = specs.keys.toList()
}
