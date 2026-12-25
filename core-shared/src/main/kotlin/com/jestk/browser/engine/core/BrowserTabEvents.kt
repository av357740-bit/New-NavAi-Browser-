package com.jestk.browser.engine.core

/** High-level SSL/TLS failure categories shared across engines. */
enum class SslErrorKind {
    UNTRUSTED_CHAIN,
    HOST_MISMATCH,
    EXPIRED,
    NOT_YET_VALID,
    REVOKED,
    UNKNOWN,
}

/**
 * Engine-agnostic events emitted by a [BrowserTabController] to the ViewModel/UI layer.
 * Pure Kotlin so Compose UI and future desktop hosts handle every engine identically.
 */
sealed interface BrowserTabEvent {
    data class PageStarted(val url: String) : BrowserTabEvent
    data class PageFinished(val url: String) : BrowserTabEvent
    data class ProgressChanged(val progressPercent: Int) : BrowserTabEvent
    data class TitleChanged(val title: String) : BrowserTabEvent
    data class SecurityChanged(val isSecure: Boolean, val sslError: SslErrorKind? = null) : BrowserTabEvent
    data class ScrollChanged(val scrollY: Int, val deltaY: Int) : BrowserTabEvent
    data class DownloadRequested(
        val url: String,
        val userAgent: String?,
        val contentDisposition: String?,
        val mimeType: String?,
        val contentLength: Long,
    ) : BrowserTabEvent
    data class NewTabRequested(val url: String, val isUserGesture: Boolean) : BrowserTabEvent
    data class ExternalAppRequested(val uri: String, val isUserGesture: Boolean) : BrowserTabEvent
    data class FullscreenChanged(val isFullscreen: Boolean) : BrowserTabEvent
    data object FirstFrameRendered : BrowserTabEvent
    data class ProcessCrashed(val isFatal: Boolean) : BrowserTabEvent
}
