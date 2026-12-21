package com.jestk.browser.engine.reader

import java.util.Locale

enum class ReaderTheme {
    LIGHT,
    SEPIA,
    DARK,
}

enum class ReaderFontFamily {
    SANS_SERIF,
    SERIF,
}

enum class ReaderFailureReason {
    UNAVAILABLE_PAGE,
    PDF_UNSUPPORTED,
    NOT_ARTICLE,
    PAYWALL_LIKELY,
    SPA_EMPTY,
    MEDIA_ONLY,
    FORUM_MAIN_ONLY,
    ERROR,
}

data class ReaderArticle(
    val pageUrl: String,
    val title: String,
    val byline: String?,
    val siteName: String?,
    val contentHtml: String,
    val textLength: Int,
    val isForumMainOnly: Boolean = false,
)

sealed interface ReaderResult {
    data class Success(val article: ReaderArticle) : ReaderResult
    data class Failure(val reason: ReaderFailureReason) : ReaderResult
}

data class ReaderOverlayState(
    val tabId: String,
    val pageUrl: String,
    val title: String,
    val byline: String?,
    val siteName: String?,
    val contentHtml: String,
    val theme: ReaderTheme,
    val fontPercent: Int,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    val isForumMainOnly: Boolean = false,
)

/** Pure JVM-testable URL & failure-reason helpers for Show Reader (Plan v11 §2). */
object ReaderPolicy {
    const val MIN_FONT_PERCENT = 100
    const val MAX_FONT_PERCENT = 250
    const val DEFAULT_FONT_PERCENT = 110

    fun clampFontPercent(percent: Int): Int =
        percent.coerceIn(MIN_FONT_PERCENT, MAX_FONT_PERCENT)

    /** Rejects `about:blank`, non-http(s) URLs, and PDF documents before calling `evaluateJavascript`. */
    fun precheckUrl(url: String?): ReaderFailureReason? {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("about:blank", ignoreCase = true)) {
            return ReaderFailureReason.UNAVAILABLE_PAGE
        }
        val lower = clean.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return ReaderFailureReason.UNAVAILABLE_PAGE
        }
        val path = lower.substringBefore('?').substringBefore('#')
        if (path.endsWith(".pdf")) {
            return ReaderFailureReason.PDF_UNSUPPORTED
        }
        return null
    }

    /** Classifies extraction failure strings returned by the in-page Readability check. */
    fun classifyFailure(code: String?): ReaderFailureReason = when (code?.lowercase(Locale.ROOT)) {
        "pdf" -> ReaderFailureReason.PDF_UNSUPPORTED
        "paywall" -> ReaderFailureReason.PAYWALL_LIKELY
        "spa_empty" -> ReaderFailureReason.SPA_EMPTY
        "media_only" -> ReaderFailureReason.MEDIA_ONLY
        "not_article" -> ReaderFailureReason.NOT_ARTICLE
        "unavailable" -> ReaderFailureReason.UNAVAILABLE_PAGE
        else -> ReaderFailureReason.ERROR
    }
}
