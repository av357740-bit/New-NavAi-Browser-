package com.navai.browser.desktop

import com.jestk.browser.engine.core.PageScriptBridge
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-JVM security policy mirroring Android's `NavAiBridgeSecurity` (Q11) for the Windows
 * desktop `navai-bridge@navai.browser` native messaging host (`platform: "windows"`).
 */
object DesktopBridgeSecurity {
    const val BUILT_IN_EXTENSION_ID = "navai-bridge@navai.browser"
    const val NATIVE_HOST_NAME = "navai_ai"
    const val PLATFORM_WINDOWS = "windows"
    const val MAX_FRAME_BYTES = 1_048_576 // 1 MiB WebExtensions native messaging limit.

    val ALLOWED_DOM_ACTIONS: Set<String> = setOf(
        "ping",
        "page_summary",
        "query_elements",
        "find_by_text",
        "form_safety",
        "click",
        "fill",
        "scroll",
    )

    private val FORBIDDEN_SECRET_PATTERNS: Set<String> = setOf(
        "apikey",
        "api_key",
        "authorization",
        "bearer",
        "privatekey",
        "private_key",
        "secret",
        "clientsecret",
        "client_secret",
        "seedphrase",
        "seed_phrase",
        "masterpassword",
        "master_password",
        "password",
    )

    private val CHALLENGE_HOST_MARKERS: List<String> = listOf(
        "challenges.cloudflare.com",
        "cloudflarecaptcha.com",
        "hcaptcha.com",
        "recaptcha.net",
        "arkoselabs.com",
        "arkose.com",
        "/cdn-cgi/challenge-platform",
    )

    private val JSON_KEY_REGEX = Regex("\"([A-Za-z0-9_\\-]+)\"\\s*:")

    fun isTrustedExtensionId(extensionId: String?): Boolean =
        extensionId == BUILT_IN_EXTENSION_ID

    fun isAllowedAction(action: String): Boolean {
        val clean = action.trim()
        return clean != "eval" && clean in ALLOWED_DOM_ACTIONS
    }

    fun isChallengeUrl(url: String?): Boolean {
        val lower = url?.trim()?.lowercase(Locale.US).orEmpty()
        if (lower.isEmpty()) return false
        return CHALLENGE_HOST_MARKERS.any { lower.contains(it) }
    }

    fun containsForbiddenSecretKey(json: String): Boolean =
        JSON_KEY_REGEX.findAll(json).any { match ->
            match.groupValues[1].lowercase(Locale.US) in FORBIDDEN_SECRET_PATTERNS
        }
}

/**
 * Standard 4-byte little-endian length-prefixed JSON framing used by Firefox, Gecko Desktop,
 * Chrome, and Edge WebExtensions Native Messaging hosts on Windows.
 */
object NativeMessagingFraming {
    fun encodeFrame(jsonPayload: String): ByteArray {
        val body = jsonPayload.toByteArray(Charsets.UTF_8)
        require(body.size <= DesktopBridgeSecurity.MAX_FRAME_BYTES) {
            "Native message exceeds 1 MiB limit: ${body.size}"
        }
        val header = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size).array()
        return header + body
    }

    fun writeFrame(output: OutputStream, jsonPayload: String) {
        output.write(encodeFrame(jsonPayload))
        output.flush()
    }

    fun readFrame(input: InputStream): String? {
        val header = readExact(input, 4) ?: return null
        val length = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).int
        require(length in 0..DesktopBridgeSecurity.MAX_FRAME_BYTES) {
            "Invalid native message frame length: $length"
        }
        val body = readExact(input, length) ?: throw EOFException("Truncated native message body")
        return String(body, Charsets.UTF_8)
    }

    private fun readExact(input: InputStream, count: Int): ByteArray? {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(buf, offset, count - offset)
            if (read == -1) {
                return if (offset == 0) null else throw EOFException("Unexpected EOF after $offset/$count bytes")
            }
            offset += read
        }
        return buf
    }
}

/** Builds the Windows native host manifest JSON for registering `navai_ai` with Gecko/Edge. */
object WindowsNativeHostManifest {
    fun buildJson(executablePath: String): String {
        val escapedPath = executablePath.replace("\\", "\\\\").replace("\"", "\\\"")
        return """
            {
              "name": "${DesktopBridgeSecurity.NATIVE_HOST_NAME}",
              "description": "NavAI Browser shared desktop bridge host",
              "path": "$escapedPath",
              "type": "stdio",
              "allowed_extensions": ["${DesktopBridgeSecurity.BUILT_IN_EXTENSION_ID}"]
            }
        """.trimIndent()
    }
}

/**
 * Pure-JVM [PageScriptBridge] sending validated `platform: "windows"` commands to the shared
 * `assets/extensions/navai-bridge/` extension over a stdio/stream native messaging pipe.
 */
class DesktopNavAiBridge(
    private val activeUrlProvider: () -> String? = { null },
    private val transport: (requestJson: String) -> Result<String>,
) : PageScriptBridge {
    private val nextRequestId = AtomicLong(1L)

    override suspend fun sendCommand(
        tabId: String,
        action: String,
        payloadJson: String,
    ): Result<String> {
        val cleanAction = action.trim()
        if (!DesktopBridgeSecurity.isAllowedAction(cleanAction)) {
            return Result.failure(SecurityException("Disallowed bridge action: $cleanAction"))
        }
        if (DesktopBridgeSecurity.isChallengeUrl(activeUrlProvider())) {
            return Result.failure(SecurityException("Refusing bridge command on challenge page"))
        }
        if (DesktopBridgeSecurity.containsForbiddenSecretKey(payloadJson)) {
            return Result.failure(SecurityException("Forbidden secret key in bridge payload"))
        }
        val reqId = nextRequestId.getAndIncrement()
        val envelope = buildRequestEnvelope(reqId, tabId, cleanAction, payloadJson)
        return transport(envelope)
    }

    companion object {
        fun buildRequestEnvelope(
            requestId: Long,
            tabId: String,
            action: String,
            payloadJson: String,
        ): String {
            val safeTab = tabId.replace("\"", "\\\"")
            val safePayload = payloadJson.trim().ifEmpty { "{}" }
            return """{"id":$requestId,"platform":"${DesktopBridgeSecurity.PLATFORM_WINDOWS}","tabId":"$safeTab","action":"$action","payload":$safePayload}"""
        }

        /** Encodes a request via standard WebExtensions framing into an [OutputStream] helper. */
        fun encodeEnvelopeFrame(requestJson: String): ByteArray =
            ByteArrayOutputStream().use { out ->
                NativeMessagingFraming.writeFrame(out, requestJson)
                out.toByteArray()
            }
    }
}
