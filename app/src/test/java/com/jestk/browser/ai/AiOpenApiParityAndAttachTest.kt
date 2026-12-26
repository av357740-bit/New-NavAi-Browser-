package com.jestk.browser.ai

import com.jestk.browser.ai.tools.AiNavAndTabTools
import com.jestk.browser.ai.tools.AiOpenApiCompat
import com.jestk.browser.engine.gecko.ai.NavAiBridgeSecurity
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiOpenApiParityAndAttachTest {

    @After
    fun tearDown() {
        AiReliabilityCore.resetForTests()
    }

    @Test
    fun all32OpenApiTools_registeredAndMatchRequiredArgs() {
        val openApiTools = mapOf(
            "open-url" to listOf("url"),
            "browser-back-forward" to listOf("direction"),
            "reload-page" to emptyList(),
            "list-tabs" to emptyList(),
            "open-tab" to emptyList(),
            "switch-tab" to listOf("tabId"),
            "close-tab" to emptyList(),
            "close-duplicate-tabs" to emptyList(),
            "inspect-screen" to emptyList(),
            "read-viewport" to emptyList(),
            "read-full-page" to emptyList(),
            "extract-table" to emptyList(),
            "extract-cards" to emptyList(),
            "extract-links-and-media" to emptyList(),
            "read-pdf-or-canvas" to emptyList(),
            "get-page-diff" to emptyList(),
            "scroll-page" to listOf("direction"),
            "scroll-to-element" to emptyList(),
            "click-target" to emptyList(),
            "type-text" to listOf("text"),
            "fill-form-steps" to listOf("fields"),
            "select-option" to emptyList(),
            "set-date-or-slider" to listOf("value"),
            "press-key" to listOf("key"),
            "wait-for-condition" to emptyList(),
            "control-media" to listOf("action"),
            "find-in-page" to listOf("query"),
            "get-clock-and-locale" to emptyList(),
            "get-bridge-health" to emptyList(),
            "request-human-step" to listOf("reason", "message"),
            "execute-step-plan" to emptyList(),
            "clear-highlights" to emptyList(),
        )
        assertEquals(32, openApiTools.size)
        openApiTools.forEach { (tool, openApiRequired) ->
            val spec = AiToolRegistry.lookup(tool)
            assertNotNull("Missing tool in registry: $tool", spec)
            // Every arg our registry demands must be present in OpenAPI's required list.
            spec!!.requiredArgs.forEach { req ->
                assertTrue(
                    "Tool $tool demands '$req' which OpenAPI does not require ($openApiRequired)",
                    req in openApiRequired,
                )
            }
        }
    }

    @Test
    fun openApiCompat_normalizesTargetsScrollFieldsAndStepPlans() {
        assertEquals("[data-navai-id=\"btn_1\"], #btn_1", AiOpenApiCompat.resolveSelector(JSONObject().put("navaiId", "btn_1")))
        assertEquals("#submit", AiOpenApiCompat.resolveSelector(JSONObject().put("navaiId", "#submit")))
        assertEquals("Submit", AiOpenApiCompat.resolveTextMatch(JSONObject().put("textMatch", "Submit")))

        assertEquals("" to -600, AiOpenApiCompat.resolveScroll(JSONObject().put("direction", "up").put("amountPx", 600)))
        assertEquals("" to 450, AiOpenApiCompat.resolveScroll(JSONObject().put("direction", "down").put("amountPx", 450)))
        assertEquals("top" to 0, AiOpenApiCompat.resolveScroll(JSONObject().put("direction", "top")))
        assertEquals("bottom" to 0, AiOpenApiCompat.resolveScroll(JSONObject().put("direction", "bottom")))

        assertEquals("India", AiOpenApiCompat.resolveOptionValue(JSONObject().put("valueOrLabel", "India")))
        assertEquals("UP", AiOpenApiCompat.resolveOptionValue(JSONObject().put("multiValues", JSONArray().put("UP").put("MP"))))

        val formFields = AiOpenApiCompat.normalizeFormFields(
            JSONObject().put("fields", JSONArray().put(JSONObject().put("navaiId", "fname").put("value", "Asha"))),
        )
        assertNotNull(formFields)
        assertEquals("[data-navai-id=\"fname\"], #fname", formFields!!.getJSONObject(0).getString("selector"))

        val plan = AiOpenApiCompat.normalizeStepPlan(
            JSONObject()
                .put("fill", JSONArray().put(JSONObject().put("navaiId", "name").put("value", "Ravi")))
                .put("dropdowns", JSONArray().put(JSONObject().put("navaiId", "state").put("valueOrLabel", "Bihar")))
                .put("actions", JSONArray().put(JSONObject().put("type", "scroll").put("direction", "down")))
                .put("clickNextText", "Next"),
        )
        assertNotNull(plan)
        assertEquals(4, plan!!.length())
        assertEquals("type-text", plan.getJSONObject(0).getString("tool"))
        assertEquals("Ravi", plan.getJSONObject(0).getJSONObject("arguments").getString("text"))
        assertEquals("select-option", plan.getJSONObject(1).getString("tool"))
        assertEquals("scroll-page", plan.getJSONObject(2).getString("tool"))
        assertEquals("click-target", plan.getJSONObject(3).getString("tool"))
        assertEquals("Next", plan.getJSONObject(3).getJSONObject("arguments").getString("textMatch"))
    }

    @Test
    fun geckoView_supportsAll32ToolsAndSecurityAllowlistParity() {
        val all32 = listOf(
            "open-url", "browser-back-forward", "reload-page", "list-tabs",
            "open-tab", "switch-tab", "close-tab", "close-duplicate-tabs",
            "inspect-screen", "read-viewport", "read-full-page", "extract-table",
            "extract-cards", "extract-links-and-media", "read-pdf-or-canvas", "get-page-diff",
            "scroll-page", "scroll-to-element", "click-target", "type-text",
            "fill-form-steps", "select-option", "set-date-or-slider", "press-key",
            "wait-for-condition", "control-media", "find-in-page", "get-clock-and-locale",
            "get-bridge-health", "request-human-step", "execute-step-plan", "clear-highlights",
        )
        all32.forEach { tool ->
            assertTrue("Expected GeckoView support for $tool", AiReliabilityCore.policyFor(tool).supportsGeckoView)
        }
        val expectedActions = listOf(
            "extract_table", "extract_cards", "extract_links_and_media",
            "fill_form", "select_option", "set_value", "press_key",
            "control_media", "check_condition", "read_pdf_or_canvas",
        )
        expectedActions.forEach { action ->
            assertTrue("Missing allowlist action: $action", NavAiBridgeSecurity.ALLOWED_DOM_ACTIONS.contains(action))
        }
    }

    @Test
    fun navAiBridgeManifestAndBackground_haveGeckoViewAddonsAndRetryLoop() {
        val manifest = JSONObject(java.io.File("src/main/assets/extensions/navai-bridge/manifest.json").readText())
        val permsArr = manifest.getJSONArray("permissions")
        val perms = (0 until permsArr.length()).map { permsArr.getString(it) }
        assertTrue(perms.contains("nativeMessaging"))
        assertTrue(perms.contains("nativeMessagingFromContent"))
        assertTrue(perms.contains("geckoViewAddons"))
        assertEquals("document_end", manifest.getJSONArray("content_scripts").getJSONObject(0).getString("run_at"))

        val bg = java.io.File("src/main/assets/extensions/navai-bridge/background.js").readText()
        assertTrue(bg.contains("scheduleReconnect"))
        assertTrue(bg.contains("browser.tabs.query({ active: true })"))
    }

    @Test
    fun geckoErrorClassification_andEmptyStepPlan() {
        val dispatch = com.jestk.browser.ai.tools.AiGeckoToolDispatch
        assertEquals("gecko_bridge_unavailable", dispatch.classifyError(IllegalStateException("gecko_bridge_unavailable:port_connect_timeout")))
        assertEquals("gecko_bridge_unavailable", dispatch.classifyError(IllegalStateException("bridge_not_connected")))
        assertEquals("selector_not_found", dispatch.classifyError(IllegalStateException("element_not_found")))
        assertEquals("needs_human", dispatch.classifyError(IllegalStateException("challenge_page_blocked")))

        val emptyPlan = AiOpenApiCompat.normalizeStepPlan(JSONObject().put("fill", JSONArray()).put("actions", JSONArray()))
        assertNotNull(emptyPlan)
        assertEquals(0, emptyPlan!!.length())
    }

    @Test
    fun humanStepPause_mapsAllOpenApiReasonEnums() {
        assertEquals(HumanStepPause.PauseReason.CAPTCHA, HumanStepPause.PauseReason.fromTag("CAPTCHA"))
        assertEquals(HumanStepPause.PauseReason.OTP, HumanStepPause.PauseReason.fromTag("OTP_VERIFICATION"))
        assertEquals(HumanStepPause.PauseReason.FILE_UPLOAD, HumanStepPause.PauseReason.fromTag("MANUAL_FILE_UPLOAD"))
        assertEquals(HumanStepPause.PauseReason.PAYMENT, HumanStepPause.PauseReason.fromTag("PAYMENT_OR_SUBMIT"))
        assertEquals(HumanStepPause.PauseReason.FINAL_SUBMIT, HumanStepPause.PauseReason.fromTag("FINAL_SUBMIT_CONFIRMATION"))
        assertEquals(HumanStepPause.PauseReason.OTP, HumanStepPause.PauseReason.fromTag("AADHAAR_BIOMETRIC"))
        assertEquals(HumanStepPause.PauseReason.FINAL_SUBMIT, HumanStepPause.PauseReason.fromTag("USER_REVIEW"))
    }

    @Test
    fun detachedBrowser_closeDuplicateAndCloseTabFailHonestly() = runBlocking {
        assertFalse(AiBrowserBridge.isAttached())
        var dupCode: String? = null
        try {
            AiNavAndTabTools.closeDuplicateTabs(null, JSONObject())
        } catch (e: ToolExecutionException) {
            dupCode = e.code
        }
        assertEquals("device_offline", dupCode)

        var closeCode: String? = null
        try {
            AiNavAndTabTools.closeTab(null, JSONObject())
        } catch (e: ToolExecutionException) {
            closeCode = e.code
        }
        assertEquals("device_offline", closeCode)
    }

    @Test
    fun lifecycleHooks_guardUninitializedStoreAndDisconnectOnDetach() {
        var connected = false
        AiBridgeLifecycleHooks.onBrowserAttached(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            isStoreReady = false,
            shouldConnect = true,
        ) { connected = true }
        assertFalse(connected)

        var disconnected = false
        AiBridgeLifecycleHooks.onBrowserDetached(isStoreReady = false) { disconnected = true }
        assertFalse(disconnected)

        AiBridgeLifecycleHooks.onBrowserDetached(isStoreReady = true) { disconnected = true }
        assertTrue(disconnected)
        assertEquals(AiAppLifecycleState.CLOSED, AiReliabilityCore.appLifecycleState())
    }
}
