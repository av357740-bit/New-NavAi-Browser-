package com.jestk.browser.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiBridgeAndToolsTest {

    @Test
    fun registryIncludesAll38ToolsAndNormalizesAllBridgeShapes() {
        val all = AiToolRegistry.allToolNames()
        assertEquals(38, all.size)

        // Direct kebab-case
        all.forEach { name ->
            assertNotNull("Expected tool '$name' to resolve", AiToolRegistry.lookup(name))
        }

        // Prefixed snake_case, browser_ prefix, camelCase, and spaces
        assertEquals("open-url", AiToolRegistry.lookup("navai_open_url")?.name)
        assertEquals("open-url", AiToolRegistry.lookup("browser_open_url")?.name)
        assertEquals("open-url", AiToolRegistry.lookup("openUrl")?.name)
        assertEquals("open-url", AiToolRegistry.lookup("navai_openUrl")?.name)
        assertEquals("click-target", AiToolRegistry.lookup("clickTarget")?.name)
        assertEquals("read-full-page", AiToolRegistry.lookup("browser_read_full_page")?.name)
        assertEquals("browser-back-forward", AiToolRegistry.lookup("browser-back-forward")?.name)
        assertEquals("browser-back-forward", AiToolRegistry.lookup("navai_browser_back_forward")?.name)
        assertEquals("page-zoom", AiToolRegistry.lookup("page_zoom")?.name)
        assertEquals("page-zoom", AiToolRegistry.lookup("navai_pageZoom")?.name)
        assertEquals("list-tabs", AiToolRegistry.lookup("list tabs")?.name)
        assertEquals("ui-new-tab", AiToolRegistry.lookup("uiNewTab")?.name)
        assertNull(AiToolRegistry.lookup("nonexistent_tool_xyz"))
    }

    @Test
    fun routerExtractObjectParsesBothJsonObjectAndStringifiedJson() {
        val direct = JSONObject().put("arguments", JSONObject().put("url", "https://example.com"))
        assertEquals("https://example.com", AiToolRouter.extractObject(direct, "arguments")?.optString("url"))

        val stringified = JSONObject().put("arguments", "{\"url\":\"https://example.org\",\"tabId\":\"t1\"}")
        val parsed = AiToolRouter.extractObject(stringified, "arguments")
        assertNotNull(parsed)
        assertEquals("https://example.org", parsed?.optString("url"))
        assertEquals("t1", parsed?.optString("tabId"))

        val bad = JSONObject().put("arguments", "not-json")
        assertNull(AiToolRouter.extractObject(bad, "arguments"))

        val missing = JSONObject()
        assertNull(AiToolRouter.extractObject(missing, "arguments"))
    }

    @Test
    fun speedFromInstructionRecognizesEnglishAndHindi() {
        assertEquals(AiAutomationSpeed.SLOW, AiAutomationSpeed.fromInstruction("slow down please"))
        assertEquals(AiAutomationSpeed.SLOW, AiAutomationSpeed.fromInstruction("धीरे चलो"))
        assertEquals(AiAutomationSpeed.NORMAL, AiAutomationSpeed.fromInstruction("normal speed"))
        assertEquals(AiAutomationSpeed.FAST, AiAutomationSpeed.fromInstruction("max speed"))
        assertNull(AiAutomationSpeed.fromInstruction(""))
    }

    @Test
    fun humanStepHighlightScriptsStayPureEs5() {
        val add = HumanStepPause.buildHighlightScript("#btn")
        val remove = HumanStepPause.buildRemoveHighlightScript()
        assertTrue(add.contains("document.querySelector('#btn')"))
        assertTrue(remove.contains("navai-highlighted-element"))
        listOf(add, remove).forEach { js ->
            assertTrue("No optional chaining allowed", !js.contains("?."))
            assertTrue("No arrow functions allowed", !js.contains("=>"))
        }
    }

    @Test
    fun bannerAndPreviewAndSmoothScrollContractsHold() {
        assertEquals(5_000L, AiActionBannerController.DISPLAY_DURATION_MS)
        assertTrue(AiProtocolConstants.RUN_IDLE_GRACE_MS >= 10_000L)
        assertTrue(AiProtocolConstants.STALE_AFTER_MS >= 60_000L)
        val preview = AiVisualTarget(
            centerXFraction = 0.5f,
            centerYFraction = 0.5f,
            leftFraction = 0.2f,
            topFraction = 0.4f,
            widthFraction = 0.6f,
            heightFraction = 0.1f,
            label = "Filling field",
            previewText = "Pravej",
        )
        assertEquals("Pravej", preview.previewText)
        val scrollJs = com.jestk.browser.ai.tools.AiToolHelpers.smoothScrollToScript("300", 500)
        assertTrue("No optional chaining allowed", !scrollJs.contains("?."))
        assertTrue("No arrow functions allowed", !scrollJs.contains("=>"))
        assertTrue(scrollJs.contains("requestAnimationFrame"))
    }
}
