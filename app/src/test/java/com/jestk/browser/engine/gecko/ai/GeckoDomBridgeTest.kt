package com.jestk.browser.engine.gecko.ai

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.WebExtension
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.TimeoutException

@RunWith(RobolectricTestRunner::class)
class GeckoDomBridgeTest {

    private class FakePortTransport : NavAiPortTransport {
        val sent = mutableListOf<JSONObject>()
        var disconnected = false

        override fun postMessage(message: JSONObject) {
            sent.add(message)
        }

        override fun disconnect() {
            disconnected = true
        }
    }

    @Test
    fun securityWall_acceptsOnlyBuiltInBackgroundExtensionOnNavaiAiPort() {
        assertThat(
            NavAiBridgeSecurity.isTrustedSender(
                extensionId = "navai-bridge@navai.browser",
                nativeApp = "navai_ai",
                environmentType = WebExtension.MessageSender.ENV_TYPE_EXTENSION,
            ),
        ).isTrue()

        assertThat(
            NavAiBridgeSecurity.isTrustedSender(
                extensionId = "evil@attacker.example",
                nativeApp = "navai_ai",
                environmentType = WebExtension.MessageSender.ENV_TYPE_EXTENSION,
            ),
        ).isFalse()

        assertThat(
            NavAiBridgeSecurity.isTrustedSender(
                extensionId = "navai-bridge@navai.browser",
                nativeApp = "other_app",
                environmentType = WebExtension.MessageSender.ENV_TYPE_EXTENSION,
            ),
        ).isFalse()

        assertThat(
            NavAiBridgeSecurity.isTrustedSender(
                extensionId = "navai-bridge@navai.browser",
                nativeApp = "navai_ai",
                environmentType = WebExtension.MessageSender.ENV_TYPE_CONTENT_SCRIPT,
            ),
        ).isFalse()
    }

    @Test
    fun securityWall_blocksEvalAndSecretKeysAndAllowsSafeDomActions() {
        assertThat(NavAiBridgeSecurity.isValidAction("click")).isTrue()
        assertThat(NavAiBridgeSecurity.isValidAction("page_summary")).isTrue()
        assertThat(NavAiBridgeSecurity.isValidAction("eval")).isFalse()
        assertThat(NavAiBridgeSecurity.isValidAction("")).isFalse()
        assertThat(NavAiBridgeSecurity.isValidAction("bad action!")).isFalse()

        val safe = JSONObject().put("selector", "#search").put("text", "weather")
        assertThat(NavAiBridgeSecurity.containsForbiddenSecretKey(safe)).isFalse()

        val nestedSecret = JSONObject().put("headers", JSONObject().put("apiKey", "sk-123"))
        assertThat(NavAiBridgeSecurity.containsForbiddenSecretKey(nestedSecret)).isTrue()

        val passwordField = JSONObject().put("password", "hunter2")
        assertThat(NavAiBridgeSecurity.containsForbiddenSecretKey(passwordField)).isTrue()
    }

    @Test
    fun sendCommand_correlatesSuccessAndFailureResponsesWithPlatformAndTabId() = runTest {
        val port = FakePortTransport()
        val bridge = GeckoDomBridge(
            tabUrlProvider = { "https://example.com/article" },
            geckoTabIdResolver = { if (it == "tab-1") 42 else null },
            commandTimeoutMs = 1_000L,
        )
        bridge.onPortConnected(port)
        assertThat(bridge.isConnected.value).isTrue()

        val okJob = async {
            bridge.sendCommand("tab-1", "page_summary", """{"maxTextLength":500}""")
        }
        delay(20)
        assertThat(port.sent).hasSize(1)
        val req1 = port.sent[0]
        assertThat(req1.getString("action")).isEqualTo("page_summary")
        assertThat(req1.getString("platform")).isEqualTo("android")
        assertThat(req1.getInt("tabId")).isEqualTo(42)

        bridge.onIncomingPortMessage(
            JSONObject()
                .put("id", req1.getString("id"))
                .put("ok", true)
                .put("result", JSONObject().put("title", "Example")),
        )
        val okResult = okJob.await()
        assertThat(okResult.isSuccess).isTrue()
        assertThat(JSONObject(okResult.getOrThrow()).getString("title")).isEqualTo("Example")

        val errJob = async { bridge.sendCommand("tab-1", "click", """{"selector":"#missing"}""") }
        delay(20)
        val req2 = port.sent[1]
        bridge.onIncomingPortMessage(
            JSONObject()
                .put("id", req2.getString("id"))
                .put("ok", false)
                .put("error", "element_not_found"),
        )
        val errResult = errJob.await()
        assertThat(errResult.isFailure).isTrue()
        assertThat(errResult.exceptionOrNull()?.message).isEqualTo("element_not_found")
    }

    @Test
    fun sendCommand_blocksChallengePagesSecretsAndUnapprovedExtensionChanges() = runTest {
        val port = FakePortTransport()
        val bridge = GeckoDomBridge(
            tabUrlProvider = { tabId ->
                when (tabId) {
                    "cf-tab" -> "https://challenges.cloudflare.com/cdn-cgi/challenge-platform/h/b"
                    else -> "https://example.org"
                }
            },
            humanApprovalChecker = { _, _ -> false },
        )
        bridge.onPortConnected(port)

        val cfResult = bridge.sendCommand("cf-tab", "click", """{"selector":"button"}""")
        assertThat(cfResult.isFailure).isTrue()
        assertThat(cfResult.exceptionOrNull()).isInstanceOf(SecurityException::class.java)
        assertThat(cfResult.exceptionOrNull()?.message).isEqualTo("challenge_page_blocked")

        val secretResult = bridge.sendCommand("normal-tab", "fill", """{"api_key":"secret"}""")
        assertThat(secretResult.isFailure).isTrue()
        assertThat(secretResult.exceptionOrNull()?.message).isEqualTo("secret_key_blocked_on_bridge")

        val extResult = bridge.sendCommand("normal-tab", "install_extension", """{"id":"foo"}""")
        assertThat(extResult.isFailure).isTrue()
        assertThat(extResult.exceptionOrNull()?.message).isEqualTo("human_approval_required:install_extension")

        assertThat(port.sent).isEmpty()
    }

    @Test
    fun sendCommand_allowsExtensionChangeWhenHumanApproves() = runTest {
        val port = FakePortTransport()
        val bridge = GeckoDomBridge(
            tabUrlProvider = { "https://addons.mozilla.org" },
            humanApprovalChecker = { action, _ -> action == "install_extension" },
        )
        bridge.onPortConnected(port)

        val job = async { bridge.sendCommand("t1", "install_extension", """{"slug":"ublock-origin"}""") }
        delay(20)
        assertThat(port.sent).hasSize(1)
        bridge.onIncomingPortMessage(
            JSONObject()
                .put("id", port.sent[0].getString("id"))
                .put("ok", true)
                .put("result", JSONObject().put("queued", true)),
        )
        assertThat(job.await().isSuccess).isTrue()
    }

    @Test
    fun sendCommand_timesOutAndDisconnectDrainsPendingRequests() = runTest {
        val port = FakePortTransport()
        val bridge = GeckoDomBridge(commandTimeoutMs = 50L)
        bridge.onPortConnected(port)

        val timeoutResult = bridge.sendCommand("t1", "ping", "{}")
        assertThat(timeoutResult.isFailure).isTrue()
        assertThat(timeoutResult.exceptionOrNull()).isInstanceOf(TimeoutException::class.java)

        val longBridge = GeckoDomBridge(commandTimeoutMs = 5_000L)
        val longPort = FakePortTransport()
        longBridge.onPortConnected(longPort)
        val pendingJob = async { longBridge.sendCommand("t1", "ping", "{}") }
        delay(20)
        longBridge.onPortDisconnected(longPort)
        val disconnectResult = pendingJob.await()
        assertThat(disconnectResult.isFailure).isTrue()
        assertThat(disconnectResult.exceptionOrNull()?.message).isEqualTo("bridge_disconnected")
        assertThat(longBridge.isConnected.value).isFalse()
    }

    @Test
    fun reconnect_disconnectsPreviousPortAndFailsInFlightRequests() = runTest {
        val firstPort = FakePortTransport()
        val secondPort = FakePortTransport()
        val bridge = GeckoDomBridge(commandTimeoutMs = 5_000L)
        bridge.onPortConnected(firstPort)

        val inFlight = async { bridge.sendCommand("t1", "ping", "{}") }
        delay(20)
        bridge.onPortConnected(secondPort)

        val failed = inFlight.await()
        assertThat(firstPort.disconnected).isTrue()
        assertThat(failed.isFailure).isTrue()
        assertThat(failed.exceptionOrNull()?.message).isEqualTo("bridge_reconnected")
        assertThat(bridge.isConnected.value).isTrue()
    }

    @Test
    fun sendCommand_rejectsMalformedJsonAndDisconnectedState() = runTest {
        val bridge = GeckoDomBridge()
        val disconnected = bridge.sendCommand("t1", "ping", "{}")
        assertThat(disconnected.exceptionOrNull()?.message).isEqualTo("bridge_not_connected")

        bridge.onPortConnected(FakePortTransport())
        val badJson = bridge.sendCommand("t1", "ping", "{not-json")
        assertThat(badJson.isFailure).isTrue()
        assertThat(badJson.exceptionOrNull()).isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun handleOneShotMessage_supportsPingAndRejectsOthers() {
        val bridge = GeckoDomBridge()
        val ping = bridge.handleOneShotMessage(JSONObject().put("type", "ping"))
        assertThat(ping.getBoolean("ok")).isTrue()
        assertThat(ping.getString("platform")).isEqualTo("android")

        val other = bridge.handleOneShotMessage(JSONObject().put("type", "click"))
        assertThat(other.getBoolean("ok")).isFalse()
        assertThat(other.getString("error")).isEqualTo("use_persistent_port")
    }
}
