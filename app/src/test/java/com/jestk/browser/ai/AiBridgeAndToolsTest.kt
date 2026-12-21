package com.jestk.browser.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiBridgeAndToolsTest {

    @Test
    fun registryIncludesAll37ToolsAndNormalizesAllBridgeShapes() {
        val all = AiToolRegistry.allToolNames()
        assertEquals(37, all.size)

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
}
