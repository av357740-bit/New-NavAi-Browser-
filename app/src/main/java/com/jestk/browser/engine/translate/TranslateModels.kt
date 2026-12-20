package com.jestk.browser.engine.translate

import android.net.Uri
import java.util.Locale

/** Supported languages for offline ML Kit on-device translation (Plan v11 §1). */
data class TranslateLanguageOption(
    val code: String,
    val label: String,
    val isSupportedOffline: Boolean = true,
)

object TranslateLanguages {
    const val DEFAULT_TARGET = "hi"

    /** Indian languages explicitly unsupported by ML Kit on-device translation. */
    val UNSUPPORTED_INDIAN_CODES: Set<String> = setOf("pa", "ml", "or", "as")

    /** Indian languages supported offline by ML Kit (~30 MB model each, English pivot). */
    val SUPPORTED_INDIAN_CODES: Set<String> = setOf("hi", "bn", "gu", "kn", "mr", "ta", "te", "ur")

    val ALL_OPTIONS: List<TranslateLanguageOption> = listOf(
        TranslateLanguageOption("hi", "Hindi (हिन्दी)", true),
        TranslateLanguageOption("en", "English", true),
        TranslateLanguageOption("bn", "Bengali (বাংলা)", true),
        TranslateLanguageOption("gu", "Gujarati (ગુજરાતી)", true),
        TranslateLanguageOption("kn", "Kannada (ಕನ್ನಡ)", true),
        TranslateLanguageOption("mr", "Marathi (मराठी)", true),
        TranslateLanguageOption("ta", "Tamil (தமிழ்)", true),
        TranslateLanguageOption("te", "Telugu (తెలుగు)", true),
        TranslateLanguageOption("ur", "Urdu (اردو)", true),
        TranslateLanguageOption("pa", "Punjabi (ਪੰਜਾਬੀ)", false),
        TranslateLanguageOption("ml", "Malayalam (മലയാളം)", false),
        TranslateLanguageOption("or", "Odia (ଓଡ଼ିଆ)", false),
        TranslateLanguageOption("as", "Assamese (অসমীয়া)", false),
        TranslateLanguageOption("es", "Spanish (Español)", true),
        TranslateLanguageOption("fr", "French (Français)", true),
        TranslateLanguageOption("de", "German (Deutsch)", true),
        TranslateLanguageOption("ru", "Russian (Русский)", true),
        TranslateLanguageOption("ar", "Arabic (العربية)", true),
        TranslateLanguageOption("zh", "Chinese (中文)", true),
        TranslateLanguageOption("ja", "Japanese (日本語)", true),
        TranslateLanguageOption("ko", "Korean (한국어)", true),
        TranslateLanguageOption("pt", "Portuguese (Português)", true),
        TranslateLanguageOption("it", "Italian (Italiano)", true),
    )

    fun isSupportedOffline(code: String): Boolean {
        val clean = normalizeCode(code)
        if (clean in UNSUPPORTED_INDIAN_CODES) return false
        return ALL_OPTIONS.firstOrNull { it.code == clean }?.isSupportedOffline ?: false
    }

    fun normalizeCode(code: String?): String =
        code?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-')?.substringBefore('_').orEmpty()

    fun displayName(code: String): String {
        val clean = normalizeCode(code)
        return ALL_OPTIONS.firstOrNull { it.code == clean }?.label ?: clean.uppercase(Locale.ROOT)
    }
}

enum class TranslateFailureReason {
    UNSUPPORTED_LANGUAGE,
    MODEL_DOWNLOAD_REQUIRED,
    MODEL_DOWNLOAD_FAILED,
    OFFLINE,
    EMPTY_PAGE,
    READER_ACTIVE,
    ERROR,
}

/** Per-tab translation state so tab switching never loses badge or restore state. */
sealed interface TabTranslationState {
    data object Idle : TabTranslationState

    data class Downloading(val targetLang: String) : TabTranslationState

    data class Translating(val targetLang: String, val sourceLang: String = "en") : TabTranslationState

    data class Translated(
        val targetLang: String,
        val sourceLang: String = "en",
        val nodeCount: Int = 0,
    ) : TabTranslationState

    data class Failed(
        val targetLang: String,
        val reason: TranslateFailureReason,
        val fallbackUrl: String? = null,
        val originalUrl: String? = null,
    ) : TabTranslationState
}

/** Pure JVM-testable translation policy helpers (rule precedence, chunking, fallback URL). */
object TranslatePolicy {
    const val CHUNK_MIN_CHARS = 300
    const val CHUNK_MAX_CHARS = 800
    const val MAX_BATCH_NODES = 200

    /**
     * Site rule overrides language rule (Plan v11 §1):
     * - If the host is in [neverSites] -> blocked (true).
     * - If the source language is in [neverLangs] -> blocked (true).
     */
    fun isBlockedByPreferences(
        host: String?,
        sourceLang: String?,
        neverSites: Set<String>,
        neverLangs: Set<String>,
    ): Boolean {
        val cleanHost = host?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()
        if (cleanHost.isNotEmpty() && neverSites.any { it.trim().lowercase(Locale.ROOT) == cleanHost }) {
            return true
        }
        val cleanLang = TranslateLanguages.normalizeCode(sourceLang)
        if (cleanLang.isNotEmpty() && neverLangs.any { TranslateLanguages.normalizeCode(it) == cleanLang }) {
            return true
        }
        return false
    }

    /**
     * Evaluates precedence cleanly for unit testing:
     * site rule always wins over language rule.
     */
    fun resolveRuleDecision(
        host: String?,
        sourceLang: String?,
        neverSites: Set<String>,
        neverLangs: Set<String>,
        allowSites: Set<String> = emptySet(),
    ): String {
        val cleanHost = host?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()
        if (cleanHost.isNotEmpty()) {
            if (neverSites.any { it.trim().lowercase(Locale.ROOT) == cleanHost }) return "never_site"
            if (allowSites.any { it.trim().lowercase(Locale.ROOT) == cleanHost }) return "allow_site"
        }
        val cleanLang = TranslateLanguages.normalizeCode(sourceLang)
        if (cleanLang.isNotEmpty() && neverLangs.any { TranslateLanguages.normalizeCode(it) == cleanLang }) {
            return "never_lang"
        }
        return "allow"
    }

    /**
     * Splits long text into chunks aiming for [minChars]..[maxChars] at sentence boundaries
     * so ML Kit preserves translation quality without exceeding context limits.
     */
    fun chunkText(
        text: String,
        minChars: Int = CHUNK_MIN_CHARS,
        maxChars: Int = CHUNK_MAX_CHARS,
    ): List<String> {
        val normalized = text.trim()
        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= maxChars) return listOf(normalized)

        val chunks = mutableListOf<String>()
        var start = 0
        while (start < normalized.length) {
            val remaining = normalized.length - start
            if (remaining <= maxChars) {
                chunks.add(normalized.substring(start).trim())
                break
            }
            val windowEnd = start + maxChars
            val searchStart = (start + minChars).coerceAtMost(windowEnd)
            val window = normalized.substring(start, windowEnd)
            val sentenceBreak = findSentenceBreak(window, searchStart - start)
            val splitAt = if (sentenceBreak > 0) {
                start + sentenceBreak
            } else {
                val spaceBreak = window.lastIndexOf(' ')
                if (spaceBreak >= minChars) start + spaceBreak else windowEnd
            }
            val piece = normalized.substring(start, splitAt).trim()
            if (piece.isNotEmpty()) chunks.add(piece)
            start = splitAt
            while (start < normalized.length && normalized[start].isWhitespace()) start++
        }
        return chunks
    }

    private fun findSentenceBreak(window: String, minOffset: Int): Int {
        val terminators = charArrayOf('.', '!', '?', '।', '\n', ';')
        for (i in window.length - 1 downTo minOffset.coerceAtLeast(0)) {
            if (window[i] in terminators) {
                return i + 1
            }
        }
        return -1
    }

    /** Encodes the safe fallback URL for Google Translate when offline ML Kit is unavailable. */
    fun buildGoogleTranslateFallbackUrl(originalUrl: String, targetLang: String): String {
        val cleanLang = TranslateLanguages.normalizeCode(targetLang).ifEmpty { TranslateLanguages.DEFAULT_TARGET }
        return "https://translate.google.com/translate?sl=auto&tl=$cleanLang&u=${Uri.encode(originalUrl)}"
    }
}
