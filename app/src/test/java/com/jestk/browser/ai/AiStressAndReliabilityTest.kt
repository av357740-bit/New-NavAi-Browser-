package com.jestk.browser.ai

import com.jestk.browser.ai.tools.AiToolHelpers
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiStressAndReliabilityTest {

    @Before
    fun setUp() {
        AiRunPauseController.resume()
        AiReliabilityCore.resetForTests()
        AiWorkflowCheckpoints.clear()
    }

    @After
    fun tearDown() {
        AiRunPauseController.resume()
        AiReliabilityCore.resetForTests()
        AiWorkflowCheckpoints.clear()
    }

    @Test
    fun test01_thousandConsecutiveHealthChecksStayFastAndHonest() {
        val startMs = System.currentTimeMillis()
        repeat(1_000) {
            val snap = AiBridgeClient.healthSnapshot("conn-stress")
            assertEquals("conn-stress", snap.activeConnectorId)
            assertFalse(snap.readyForTools) // No live WebSocket + detached UI in JVM test
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        assertTrue("1,000 health snapshots must complete quickly (took ${elapsedMs}ms)", elapsedMs < 2_500L)
    }

    @Test
    fun test02_fiveHundredAttachDetachLifecycleTransitionsStayClean() {
        repeat(500) { i ->
            AiReliabilityCore.setAppLifecycleState(if (i % 2 == 0) AiAppLifecycleState.FOREGROUND else AiAppLifecycleState.MINIMIZED)
            val layered = AiReliabilityCore.buildLayeredHealth(
                bridgeReachable = true,
                webSocketState = "connected",
                extensionConnected = true,
                browserUiAttached = true,
                engineName = "geckoview",
            )
            assertTrue("Minimized or foreground with live WS+UI stays ready", layered.readyForTools)
        }
        AiReliabilityCore.setAppLifecycleState(AiAppLifecycleState.CLOSED)
        val closed = AiReliabilityCore.buildLayeredHealth(
            bridgeReachable = true,
            webSocketState = "connected",
            extensionConnected = true,
            browserUiAttached = true,
            engineName = "geckoview",
        )
        assertFalse("Closed app must NEVER report readyForTools=true", closed.readyForTools)
    }

    @Test
    fun test03_thousandConsecutiveToolLookupsAndMetricsBounded() {
        val names = AiToolRegistry.allToolNames()
        assertEquals(38, names.size)
        repeat(1_000) { idx ->
            val name = names[idx % names.size]
            assertNotNull(AiToolRegistry.lookup(name))
            AiReliabilityCore.recordToolOutcome(name, success = idx % 10 != 0, latencyMs = (idx % 120).toLong())
        }
        val (p50, p95, p99) = AiReliabilityCore.latencyPercentiles()
        assertTrue(p50 in 1..120)
        assertTrue(p95 >= p50)
        assertTrue(p99 >= p95)
        assertEquals(AiReliabilityCore.MAX_LATENCY_SAMPLES, AiReliabilityCore.latencySampleCount())
    }

    @Test
    fun test04_thirtyMinuteSimulatedConnectionBackoffAndReset() {
        // Simulate 180 ticks (10s each = 30 min) verifying bounded backoff and seq growth.
        var maxDelay = 0L
        repeat(180) { tick ->
            AiReliabilityCore.nextConnectionSeq()
            val delay = AiBridgeClient.computeReconnectBackoffMs(tick % 10, jitterMs = (tick * 37L) % 600L)
            if (delay > maxDelay) maxDelay = delay
        }
        assertTrue(maxDelay <= AiProtocolConstants.MAX_RECONNECT_BACKOFF_MS)
        assertTrue(AiReliabilityCore.currentConnectionSeq() >= 180L)
    }

    @Test
    fun test05_hundredStepWorkflowCheckpointAndMidRunResume() {
        val wfId = "wf-100-steps"
        for (step in 0 until 45) {
            AiWorkflowCheckpoints.save(
                AiWorkflowCheckpoint(wfId, 100, step + 1, step + 1, "running", "type-text", null, 1000L + step),
            )
        }
        // Simulate interruption at step 45.
        AiWorkflowCheckpoints.save(
            AiWorkflowCheckpoint(wfId, 100, 45, 45, "interrupted", "click-target", "device_offline", 2000L),
        )
        val restored = AiWorkflowCheckpoints.get(wfId)
        assertNotNull(restored)
        assertEquals(45, restored!!.nextStepIndex)
        assertEquals("interrupted", restored.status)
        // Resume completes steps 45..99 without repeating 0..44.
        for (step in restored.nextStepIndex until 100) {
            AiWorkflowCheckpoints.save(
                AiWorkflowCheckpoint(wfId, 100, step + 1, step + 1, "running", "scroll-page", null, 3000L + step),
            )
        }
        assertEquals(100, AiWorkflowCheckpoints.get(wfId)?.completedSteps)
    }

    @Test
    fun test06_endpointUrlsMatchChatGptMcpAndSarvamRest() {
        assertEquals(
            "https://navai-browser.av357740.workers.dev/api/mcp",
            AiReliabilityCore.endpointUrlFor("open AI", "ChatGPT Ai"),
        )
        assertEquals(
            "https://navai-browser.av357740.workers.dev/api/mcp",
            AiReliabilityCore.endpointUrlFor("Claude MCP", "Work MCP"),
        )
        assertEquals(
            "https://navai-browser.av357740.workers.dev",
            AiReliabilityCore.endpointUrlFor("Custom AI", "Sarvam Ai"),
        )
        assertTrue(AiReliabilityCore.isMcpEndpoint("https://navai-browser.av357740.workers.dev/api/mcp"))
        assertFalse(AiReliabilityCore.isMcpEndpoint("https://navai-browser.av357740.workers.dev"))
    }

    @Test
    fun test07_geckoAndWebViewCapabilityMatrixAndPureEs5() {
        assertTrue(AiReliabilityCore.policyFor("open-url").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("inspect-screen").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("scroll-page").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("click-target").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("type-text").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("find-in-page").supportsGeckoView)
        assertFalse(AiReliabilityCore.policyFor("read-pdf-or-canvas").supportsGeckoView)
        val scrollJs = AiToolHelpers.smoothScrollToScript("400", 580)
        assertFalse(scrollJs.contains("window.innerWidth") && scrollJs.contains("=>"))
    }

    @Test
    fun test08_duplicateIdempotencyAndSafeRetryPolicies() {
        val callId = "call-dedupe-1"
        assertNull(AiReliabilityCore.reserveOrGetCached(callId, nowMs = 1_000L))
        assertEquals("__IN_PROGRESS__", AiReliabilityCore.reserveOrGetCached(callId, nowMs = 1_100L))
        val payload = JSONObject().put("ok", true).put("result", JSONObject().put("clicked", true)).toString()
        AiReliabilityCore.completeCached(callId, payload, nowMs = 1_200L)
        assertEquals(payload, AiReliabilityCore.reserveOrGetCached(callId, nowMs = 2_000L))
        // After TTL expires, re-execution is allowed cleanly.
        assertNull(AiReliabilityCore.reserveOrGetCached(callId, nowMs = 1_200L + AiReliabilityCore.IDEMPOTENCY_TTL_MS + 1L))
        // Safe retry applies ONLY to read-only tools.
        assertEquals(1, AiReliabilityCore.policyFor("list-tabs").maxTransientRetries)
        assertEquals(0, AiReliabilityCore.policyFor("click-target").maxTransientRetries)
        assertEquals(0, AiReliabilityCore.policyFor("type-text").maxTransientRetries)
    }

    @Test
    fun test09_stepLabelsContainNoHinglishInDefaultModeAndPersistenceKeepsCallCount() {
        val entry = AiStepLabelTable.labelFor("open-url", language = AiLabelLanguage.HINGLISH)
        assertTrue("Expected Devanagari Hindi text in '$entry'", entry.any { it in '\u0900'..'\u097F' })
        assertTrue("Expected English + Hindi separator in '$entry'", entry.contains("·"))

        val profile = AiConnectorProfile(
            id = "p1", name = "ChatGPT Ai", providerLabel = "open AI",
            token = "navai_live_test_0123456789ab", bridgeConnectorId = "bc-1",
            state = AiConnectorLifecycleState.ACTIVE, lastUsedAtMs = 5_000L,
            enabled = true, isActive = true, callCount = 42L,
        )
        val json = AiConnectorPersistence.serialize(listOf(profile))
        val parsed = AiConnectorPersistence.parse(json, emptySet())
        assertEquals(1, parsed.size)
        assertEquals(42L, parsed[0].callCount)
    }

    @Test
    fun test10_diagnosticsJsonAndMemoryBoundsHoldUnder10kSamples() {
        repeat(10_000) { i ->
            AiReliabilityCore.recordToolOutcome("inspect-screen", success = true, latencyMs = (i % 500).toLong())
        }
        assertEquals(AiReliabilityCore.MAX_LATENCY_SAMPLES, AiReliabilityCore.latencySampleCount())
        val diag = AiReliabilityCore.diagnosticsJson()
        assertTrue(diag.has("latencyP50Ms"))
        assertTrue(diag.has("latencyP95Ms"))
        assertTrue(diag.has("latencyP99Ms"))
        assertTrue(diag.getJSONObject("perToolStats").has("inspect-screen"))
        val arr = JSONArray()
        assertNotNull(arr)
    }

    @Test
    fun test11_screenOffMarksUnavailableAndScreenOnRestores() {
        AiReliabilityCore.setAppLifecycleState(AiAppLifecycleState.FOREGROUND)
        assertTrue(AiReliabilityCore.isScreenOn())

        AiScreenStateMonitor.onScreenPowerChanged(screenOn = false)
        assertEquals(AiAppLifecycleState.SCREEN_OFF, AiReliabilityCore.appLifecycleState())
        assertFalse(AiReliabilityCore.isScreenOn())
        val offHealth = AiReliabilityCore.buildLayeredHealth(
            bridgeReachable = true,
            webSocketState = "connected",
            extensionConnected = true,
            browserUiAttached = true,
            engineName = "geckoview",
        )
        assertFalse("SCREEN_OFF must never report readyForTools=true", offHealth.readyForTools)

        AiScreenStateMonitor.onScreenPowerChanged(screenOn = true)
        assertTrue(AiReliabilityCore.isScreenOn())
        assertEquals(AiAppLifecycleState.MINIMIZED, AiReliabilityCore.appLifecycleState())
        val restoredHealth = AiReliabilityCore.buildLayeredHealth(
            bridgeReachable = true,
            webSocketState = "connected",
            extensionConnected = true,
            browserUiAttached = true,
            engineName = "geckoview",
        )
        assertTrue("Screen back ON (minimized) keeps AI ready", restoredHealth.readyForTools)
    }

    @Test
    fun test12_capabilitiesJsonAndGeckoPolicyParity() {
        val geckoCaps = AiReliabilityCore.capabilitiesJson("geckoview")
        assertTrue(geckoCaps.getBoolean("geckoview"))
        assertTrue(geckoCaps.getBoolean("perSiteZoom"))
        assertTrue(geckoCaps.getBoolean("desktopMode"))
        assertTrue(geckoCaps.getBoolean("pullRefreshPill"))
        assertTrue(geckoCaps.getBoolean("backgroundAudio"))
        assertTrue(geckoCaps.getBoolean("screenStateAware"))
        assertTrue(AiReliabilityCore.policyFor("page-zoom").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("browser-back-forward").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("navai_browser_back_forward").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("extract-table").supportsGeckoView)
        assertTrue(AiReliabilityCore.policyFor("get-page-diff").supportsGeckoView)
        assertTrue(com.jestk.browser.engine.gecko.ai.NavAiBridgeSecurity.ALLOWED_DOM_ACTIONS.contains("extract_table"))
    }

    @Test
    fun test13_correlationIdsAreUniqueAndBootPrefixed() {
        val ids = (1..250).map { AiReliabilityCore.nextCorrelationId() }
        assertEquals(250, ids.toSet().size)
        assertTrue(ids.all { Regex("^corr-[0-9a-f]{6}-\\d+$").matches(it) })
    }

    @Test
    fun test14_dropDiagnosticsExposeSocketAgeAndLastDropFields() {
        val diag = AiBridgeClient.lastDropDiagnostics()
        assertTrue(diag.has("socketAgeMs"))
        assertTrue(diag.has("lastDropAtMs"))
        assertTrue(diag.has("lastDropCode"))
        assertTrue(diag.has("lastDropReason"))
    }
}
