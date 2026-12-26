package com.jestk.browser.engine.gecko

import com.jestk.browser.engine.core.BrowserTabEvent
import org.mozilla.geckoview.WebExtension
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale

/** Supported download source schemes handled by [GeckoDownloadBridge]. */
enum class DownloadUriKind {
    HTTP_HTTPS,
    BLOB,
    DATA,
    UNSUPPORTED,
}

/** Decoded `data:` URI download payload ready to write to the app's download folder. */
data class DecodedDataDownload(
    val mimeType: String,
    val bytes: ByteArray,
)

/**
 * Download classification, `data:` URI decoding, filename sanitization, and
 * `WebExtension.DownloadRequest` conversion for GeckoView (Phase 5.2).
 */
object GeckoDownloadBridge {
    const val DEFAULT_MAX_DATA_URI_BYTES = 25 * 1024 * 1024
    private const val FALLBACK_FILENAME = "download"
    private const val MAX_PENDING_PER_TAB = 10
    private val pendingByTab = java.util.concurrent.ConcurrentHashMap<String, ArrayDeque<BrowserTabEvent.DownloadRequested>>()

    /** Buffers a download event emitted before the tab's UI collector attached. */
    fun enqueuePending(tabId: String, event: BrowserTabEvent.DownloadRequested) {
        if (event.url.isBlank()) return
        synchronized(pendingByTab) {
            val queue = pendingByTab.getOrPut(tabId) { ArrayDeque() }
            while (queue.size >= MAX_PENDING_PER_TAB) queue.removeFirst()
            queue.addLast(event)
        }
    }

    /** Returns and removes any buffered download events for [tabId] in arrival order. */
    fun drainPending(tabId: String): List<BrowserTabEvent.DownloadRequested> {
        synchronized(pendingByTab) {
            val queue = pendingByTab.remove(tabId) ?: return emptyList()
            return queue.toList()
        }
    }

    /** Clears buffered download events when a tab is closed. */
    fun clearPending(tabId: String) {
        synchronized(pendingByTab) { pendingByTab.remove(tabId) }
    }

    fun classifyUri(uri: String?): DownloadUriKind {
        val lower = uri?.trim()?.lowercase(Locale.US).orEmpty()
        return when {
            lower.startsWith("https://") || lower.startsWith("http://") -> DownloadUriKind.HTTP_HTTPS
            lower.startsWith("blob:") -> DownloadUriKind.BLOB
            lower.startsWith("data:") -> DownloadUriKind.DATA
            else -> DownloadUriKind.UNSUPPORTED
        }
    }

    /**
     * Safely decodes a `data:[<mime>][;base64],<payload>` URI into bytes, rejecting payloads
     * over [maxBytes] so huge inline downloads never cause an OOM crash on low-RAM phones.
     */
    fun decodeDataUri(
        dataUri: String,
        maxBytes: Int = DEFAULT_MAX_DATA_URI_BYTES,
    ): DecodedDataDownload? {
        val trimmed = dataUri.trim()
        if (!trimmed.startsWith("data:", ignoreCase = true)) return null
        val commaIndex = trimmed.indexOf(',')
        if (commaIndex < 5) return null

        val header = trimmed.substring(5, commaIndex)
        val payload = trimmed.substring(commaIndex + 1)
        val parts = header.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        val isBase64 = parts.any { it.equals("base64", ignoreCase = true) }
        val mimeType = parts.firstOrNull { !it.equals("base64", ignoreCase = true) && it.contains('/') }
            ?.lowercase(Locale.US)
            ?: "application/octet-stream"

        val bytes = runCatching {
            if (isBase64) {
                val estimated = (payload.length.toLong() * 3L) / 4L
                if (estimated > maxBytes) return null
                Base64.getMimeDecoder().decode(payload)
            } else {
                val decoded = URLDecoder.decode(payload, StandardCharsets.UTF_8.name())
                decoded.toByteArray(StandardCharsets.UTF_8)
            }
        }.getOrNull() ?: return null

        if (bytes.size > maxBytes) return null
        return DecodedDataDownload(mimeType = mimeType, bytes = bytes)
    }

    /**
     * Extracts a safe download filename from a `Content-Disposition` header or fallback URL,
     * stripping path-traversal segments (`../`, `/`, `\`, control chars).
     */
    fun resolveSafeFileName(
        contentDisposition: String?,
        url: String?,
    ): String {
        val fromHeader = extractDispositionFileName(contentDisposition)
        val fromUrl = url
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.substringAfterLast('/')
            ?.let { raw -> runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw) }
        val candidate = fromHeader ?: fromUrl ?: FALLBACK_FILENAME
        return sanitizeFileName(candidate)
    }

    /** Strips directory separators, traversal markers, and control characters from filenames. */
    fun sanitizeFileName(raw: String): String {
        val leaf = raw.replace('\\', '/').substringAfterLast('/')
        val cleaned = leaf.replace(Regex("[\\x00-\\x1f\\x7f:*?\"<>|]"), "_").trim().trimStart('.')
        return cleaned.takeIf { it.isNotEmpty() }?.take(180) ?: FALLBACK_FILENAME
    }

    /** Converts a WebExtension `browser.downloads.download()` request into a tab download event. */
    fun fromExtensionDownload(request: WebExtension.DownloadRequest): BrowserTabEvent.DownloadRequested {
        val webReq = request.request
        val headers = webReq.headers.entries.associate { (k, v) ->
            k.lowercase(Locale.US) to v
        }
        val contentLength = headers["content-length"]?.trim()?.toLongOrNull() ?: -1L
        val disposition = request.filename?.takeIf { it.isNotBlank() }?.let {
            "attachment; filename=\"${sanitizeFileName(it)}\""
        } ?: headers["content-disposition"]
        return BrowserTabEvent.DownloadRequested(
            url = webReq.uri,
            userAgent = headers["user-agent"],
            contentDisposition = disposition,
            mimeType = headers["content-type"]?.substringBefore(';')?.trim(),
            contentLength = contentLength,
        )
    }

    private fun extractDispositionFileName(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val rfc5987 = Regex("""filename\*\s*=\s*UTF-8''([^;]+)""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)?.trim()
        if (!rfc5987.isNullOrEmpty()) {
            return runCatching { URLDecoder.decode(rfc5987, StandardCharsets.UTF_8.name()) }.getOrNull()
        }
        val quoted = Regex("""filename\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)?.trim()
        if (!quoted.isNullOrEmpty()) return quoted
        return Regex("""filename\s*=\s*([^;]+)""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
    }
}
