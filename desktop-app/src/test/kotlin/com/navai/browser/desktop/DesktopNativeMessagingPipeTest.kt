package com.navai.browser.desktop

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class DesktopNativeMessagingPipeTest {

    @Test
    fun `native messaging framing round trips utf8 json with 4 byte little endian header`() {
        val sample = """{"id":1,"platform":"windows","action":"ping","payload":{}}"""
        val out = ByteArrayOutputStream()
        NativeMessagingFraming.writeFrame(out, sample)
        val decoded = NativeMessagingFraming.readFrame(ByteArrayInputStream(out.toByteArray()))
        assertThat(decoded).isEqualTo(sample)
        assertThat(NativeMessagingFraming.readFrame(ByteArrayInputStream(ByteArray(0)))).isNull()
    }

    @Test
    fun `bridge enforces platform windows and Q11 security wall`() = runBlocking {
        var capturedRequest: String? = null
        val bridge = DesktopNavAiBridge(
            activeUrlProvider = { "https://example.com" },
            transport = { req ->
                capturedRequest = req
                Result.success("""{"ok":true}""")
            },
        )

        val ok = bridge.sendCommand("tab-1", "page_summary", """{"maxChars":200}""")
        assertThat(ok.isSuccess).isTrue()
        assertThat(capturedRequest).contains(""""platform":"windows"""")
        assertThat(capturedRequest).contains(""""action":"page_summary"""")

        assertThat(bridge.sendCommand("tab-1", "eval", """{"code":"1+1"}""").isFailure).isTrue()
        assertThat(bridge.sendCommand("tab-1", "fill", """{"apiKey":"secret"}""").isFailure).isTrue()
        assertThat(bridge.sendCommand("tab-1", "fill", """{"password":"123"}""").isFailure).isTrue()

        val challengeBridge = DesktopNavAiBridge(
            activeUrlProvider = { "https://challenges.cloudflare.com/cdn-cgi/challenge-platform" },
            transport = { Result.success("""{"ok":true}""") },
        )
        assertThat(challengeBridge.sendCommand("tab-1", "click", """{"id":"btn"}""").isFailure).isTrue()
    }

    @Test
    fun `windows native host manifest scopes strictly to navai-bridge extension id`() {
        val manifest = WindowsNativeHostManifest.buildJson("""C:\Program Files\NavAI\navai-host.exe""")
        assertThat(manifest).contains(""""name": "navai_ai"""")
        assertThat(manifest).contains(""""type": "stdio"""")
        assertThat(manifest).contains(""""navai-bridge@navai.browser"""")
        assertThat(manifest).contains("""C:\\Program Files\\NavAI\\navai-host.exe""")
        assertThat(DesktopBridgeSecurity.isTrustedExtensionId("navai-bridge@navai.browser")).isTrue()
        assertThat(DesktopBridgeSecurity.isTrustedExtensionId("evil@example.com")).isFalse()
    }
}
