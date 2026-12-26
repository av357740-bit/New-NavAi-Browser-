package com.jestk.browser.engine.gecko

import com.jestk.browser.engine.AdBlockerEngine
import com.jestk.browser.engine.core.BrowserExtensionSummary
import com.jestk.browser.engine.core.ExtensionSource
import com.jestk.browser.engine.gecko.ai.GeckoDomBridge
import com.jestk.browser.engine.gecko.ai.NavAiPortTransport
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
class GeckoAdBlockerAndAuditTest {

    @Before
    fun setUp() {
        GeckoAdBlockerSync.resetForTests()
        AdBlockerEngine.resetForTests()
    }

    @After
    fun tearDown() {
        GeckoAdBlockerSync.resetForTests()
        AdBlockerEngine.resetForTests()
    }

    @Test
    fun parseRuleStream_splitsGlobalAndThirdPartyHostsCleanly() {
        val sample = """
            # comment line
            ! another comment
            doubleclick.net
            ads.example.com
            tracker.net${'$'}third-party
        """.trimIndent()
        val parsed = GeckoAdBlockerSync.parseRuleStream(ByteArrayInputStream(sample.toByteArray()))
        assertEquals(listOf("doubleclick.net", "ads.example.com"), parsed.globalHosts)
        assertEquals(listOf("tracker.net"), parsed.thirdPartyHosts)
    }

    @Test
    fun adBlockerPlan_respectsTogglesAndAutoPausesForUBlockOrigin() {
        GeckoAdBlockerSync.updateSettings(adsEnabled = true, trackersEnabled = true)
        val activePlan = GeckoAdBlockerSync.currentPlan()
        assertTrue(activePlan.shouldRunBuiltInAdBlocker)
        assertFalse(activePlan.shouldAutoPauseForExternalBlocker)

        val ubo = BrowserExtensionSummary(
            id = GeckoPrivacyAndCoexistence.UBLOCK_ORIGIN_ID,
            name = "uBlock Origin",
            version = "1.0",
            enabled = true,
            pinnedToMenu = true,
            allowPrivateBrowsing = true,
            source = ExtensionSource.AMO,
        )
        GeckoAdBlockerSync.updateExtensions(listOf(ubo))
        val pausedPlan = GeckoAdBlockerSync.currentPlan()
        assertFalse(pausedPlan.shouldRunBuiltInAdBlocker)
        assertTrue(pausedPlan.shouldAutoPauseForExternalBlocker)

        GeckoAdBlockerSync.updateExtensions(emptyList())
        GeckoAdBlockerSync.updateSettings(adsEnabled = false, trackersEnabled = false)
        assertFalse(GeckoAdBlockerSync.currentPlan().shouldRunBuiltInAdBlocker)
    }

    @Test
    fun configMessage_includesAllowlistAndDefaultHosts() {
        GeckoAdBlockerSync.updateSettings(adsEnabled = true, trackersEnabled = true)
        GeckoAdBlockerSync.updateAllowlist(listOf("Example.COM"))
        val msg = GeckoAdBlockerSync.buildConfigMessage()
        assertEquals("adblock_config", msg.getString("type"))
        assertTrue(msg.getBoolean("enabled"))
        assertEquals("example.com", msg.getJSONArray("allowlist").getString(0))
        assertTrue(msg.getJSONArray("defaultHosts").length() > 10)
    }

    @Test
    fun geckoDomBridge_routesTelemetryAndFiresOnConnectedWithoutDroppingPending() {
        val bridge = GeckoDomBridge()
        var connectedCount = 0
        var lastEventType: String? = null
        var lastCount = -1
        bridge.onConnected = { connectedCount++ }
        bridge.onTelemetryEvent = { type, payload ->
            lastEventType = type
            lastCount = payload.optInt("count", -1)
        }
        val fakePort = object : NavAiPortTransport {
            override fun postMessage(message: JSONObject) = Unit
            override fun disconnect() = Unit
        }
        bridge.onPortConnected(fakePort)
        assertEquals(1, connectedCount)
        assertTrue(bridge.postControlMessage(JSONObject().put("type", "adblock_config")))

        bridge.onIncomingPortMessage(JSONObject().put("type", "adblock_blocked").put("count", 3).put("isTracker", false))
        assertEquals("adblock_blocked", lastEventType)
        assertEquals(3, lastCount)
    }

    @Test
    fun geckoTabController_resetsScrollYAndAppliedZoomOnLoadUrl() {
        val controller = GeckoTabController(
            tabId = "tab-reset",
            session = GeckoSession(),
            isIncognito = false,
            contextId = "navai-ws-1",
        )
        controller.markZoomApplied(70)
        assertEquals(70, controller.appliedZoomPercent)

        controller.loadUrl("https://example.com")
        assertEquals(0, controller.scrollY.value)
        assertNull(controller.appliedZoomPercent)
    }

    @Test
    fun navAiBridgeManifestAndBackground_enableWebRequestBlockerWithSafetyGuards() {
        val manifest = JSONObject(File("src/main/assets/extensions/navai-bridge/manifest.json").readText())
        val permsArr = manifest.getJSONArray("permissions")
        val perms = (0 until permsArr.length()).map { permsArr.getString(it) }
        assertTrue(perms.contains("webRequest"))
        assertTrue(perms.contains("webRequestBlocking"))

        val bg = File("src/main/assets/extensions/navai-bridge/background.js").readText()
        assertTrue(bg.contains("onBeforeRequest"))
        assertTrue(bg.contains("main_frame"))
        assertTrue(bg.contains("expectedHost"))
        assertTrue(bg.contains("adblock_blocked"))
        assertFalse(bg.contains("window."))
        assertFalse(bg.contains("eval("))
    }
}
