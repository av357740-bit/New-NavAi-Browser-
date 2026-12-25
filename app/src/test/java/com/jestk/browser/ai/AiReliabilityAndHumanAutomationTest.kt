package com.jestk.browser.ai

import com.jestk.browser.ai.tools.AiToolHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiReliabilityAndHumanAutomationTest {

    private val dayMs = 24L * 60 * 60 * 1000L

    @Test
    fun autoRevokeExpiresOnlyAtOrAfter30DaysOfInactivity() {
        val now = 1_800_000_000_000L
        val activeRecent = AiConnectorProfile(
            id = "c-recent",
            name = "ChatGPT",
            providerLabel = "OpenAI",
            token = "navai_live_test_abcdef012345",
            bridgeConnectorId = "bc-1",
            state = AiConnectorLifecycleState.ACTIVE,
            lastUsedAtMs = now - (29 * dayMs),
            enabled = true,
            isActive = true,
        )
        val activeExpired = activeRecent.copy(
            id = "c-expired",
            lastUsedAtMs = now - (30 * dayMs),
        )
        val alreadyRevoked = activeExpired.copy(
            id = "c-revoked",
            token = "",
            state = AiConnectorLifecycleState.REVOKED,
            enabled = false,
            isActive = false,
        )
        val legacyMissingTs = activeRecent.copy(id = "c-legacy", lastUsedAtMs = null)

        assertFalse(AiConnectorAutoRevoke.isInactiveExpired(activeRecent, now))
        assertTrue(AiConnectorAutoRevoke.isInactiveExpired(activeExpired, now))
        assertFalse(AiConnectorAutoRevoke.isInactiveExpired(alreadyRevoked, now))
        assertFalse(AiConnectorAutoRevoke.isInactiveExpired(legacyMissingTs, now))

        val (stamped, changed) = AiConnectorAutoRevoke.stampMissingLastUsed(listOf(activeRecent, legacyMissingTs), now)
        assertTrue(changed)
        assertEquals(now, stamped.first { it.id == "c-legacy" }.lastUsedAtMs)

        val expired = AiConnectorAutoRevoke.findExpired(listOf(activeRecent, activeExpired, alreadyRevoked), now)
        assertEquals(listOf("c-expired"), expired.map { it.id })

        val revoked = AiConnectorAutoRevoke.applyPermanentRevoke(listOf(activeRecent, activeExpired), setOf("c-expired"))
        val target = revoked.first { it.id == "c-expired" }
        assertEquals("", target.token)
        assertEquals(AiConnectorLifecycleState.REVOKED, target.state)
        assertFalse(target.enabled)
        assertFalse(target.isActive)
        assertEquals("navai_live_test_abcdef012345", revoked.first { it.id == "c-recent" }.token)
    }

    @Test
    fun reconnectBackoffScalesExponentiallyAndCapsAt30Seconds() {
        assertEquals(1_000L, AiBridgeClient.computeReconnectBackoffMs(0, 0))
        assertEquals(2_000L, AiBridgeClient.computeReconnectBackoffMs(1, 0))
        assertEquals(4_000L, AiBridgeClient.computeReconnectBackoffMs(2, 0))
        assertEquals(8_000L, AiBridgeClient.computeReconnectBackoffMs(3, 0))
        assertEquals(15_000L, AiBridgeClient.computeReconnectBackoffMs(4, 0))
        assertEquals(30_000L, AiBridgeClient.computeReconnectBackoffMs(5, 0))
        assertEquals(30_000L, AiBridgeClient.computeReconnectBackoffMs(20, 500))
        assertEquals(1_500L, AiBridgeClient.computeReconnectBackoffMs(0, 500))
    }

    @Test
    fun defaultSpeedIsSmoothNormalAndKeywordsResolveHumanModes() {
        assertEquals(AiAutomationSpeed.NORMAL, AiConnectorStore.automationSpeed.value)
        assertEquals(AiAutomationSpeed.NORMAL, AiAutomationSpeed.fromInstruction("be smooth and human"))
        assertEquals(AiAutomationSpeed.FAST, AiAutomationSpeed.fromInstruction("go faster please"))
        assertEquals(AiAutomationSpeed.FAST, AiAutomationSpeed.fromInstruction("तेज करो"))
        assertEquals(AiAutomationSpeed.SLOW, AiAutomationSpeed.fromInstruction("आराम से करो"))
        assertEquals(580, AiToolHelpers.smoothDurationMs(null))
        assertEquals(900, AiToolHelpers.smoothDurationMs(900))
    }

    @Test
    fun healthSnapshotDefaultsReportHonestAttachmentAndDropMetrics() {
        val snap = AiBridgeClient.healthSnapshot(activeConnectorId = "conn-1")
        assertEquals("conn-1", snap.activeConnectorId)
        assertFalse(snap.browserAttached)
        assertEquals("none", snap.activeEngine)
        assertEquals(0, snap.tabCount)
        assertEquals(0L, snap.totalDrops)
        assertEquals(0L, snap.totalReconnects)
    }

    @Test
    fun protocolConstantsMatch30DayAutoRevokeAndStabilityWindow() {
        assertEquals(30L * dayMs, AiProtocolConstants.AUTO_REVOKE_INACTIVE_MS)
        assertTrue(AiProtocolConstants.STABLE_CONNECTION_RESET_MS >= 10_000L)
        assertEquals(30_000L, AiProtocolConstants.MAX_RECONNECT_BACKOFF_MS)
    }
}
