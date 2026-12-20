package com.jestk.browser.engine.translate

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TranslateLogicTest {

    @Test
    fun supportedAndUnsupportedIndianLanguages_matchMlKitMatrix() {
        listOf("hi", "bn", "gu", "kn", "mr", "ta", "te", "ur").forEach { code ->
            assertThat(TranslateLanguages.isSupportedOffline(code)).isTrue()
        }
        listOf("pa", "ml", "or", "as").forEach { code ->
            assertThat(TranslateLanguages.isSupportedOffline(code)).isFalse()
        }
        assertThat(TranslateLanguages.isSupportedOffline("hi-IN")).isTrue()
        assertThat(TranslateLanguages.isSupportedOffline("PA_IN")).isFalse()
        assertThat(TranslateLanguages.isSupportedOffline("xx")).isFalse()
    }

    @Test
    fun chunkText_splitsLongParagraphsNearSentenceBoundaries() {
        assertThat(TranslatePolicy.chunkText("   ")).isEmpty()
        assertThat(TranslatePolicy.chunkText("Short sentence.")).containsExactly("Short sentence.")

        val sentence = "This is a realistic paragraph sentence used for on-device translation verification. "
        val longText = sentence.repeat(18)
        val chunks = TranslatePolicy.chunkText(longText)

        assertThat(chunks.size).isGreaterThan(1)
        chunks.forEach { chunk ->
            assertThat(chunk.length).isAtMost(TranslatePolicy.CHUNK_MAX_CHARS)
            assertThat(chunk).isNotEmpty()
        }
        assertThat(chunks.dropLast(1).all { it.endsWith(".") }).isTrue()
    }

    @Test
    fun resolveRuleDecision_siteRuleOverridesLanguageRule() {
        assertThat(
            TranslatePolicy.resolveRuleDecision(
                host = "news.example.com",
                sourceLang = "en",
                neverSites = setOf("news.example.com"),
                neverLangs = setOf("en"),
            )
        ).isEqualTo("never_site")

        assertThat(
            TranslatePolicy.resolveRuleDecision(
                host = "allowed.example.com",
                sourceLang = "en",
                neverSites = emptySet(),
                neverLangs = setOf("en"),
                allowSites = setOf("allowed.example.com"),
            )
        ).isEqualTo("allow_site")

        assertThat(
            TranslatePolicy.resolveRuleDecision(
                host = "other.example.com",
                sourceLang = "EN-US",
                neverSites = emptySet(),
                neverLangs = setOf("en"),
            )
        ).isEqualTo("never_lang")

        assertThat(
            TranslatePolicy.resolveRuleDecision(
                host = "other.example.com",
                sourceLang = "fr",
                neverSites = setOf("blocked.com"),
                neverLangs = setOf("en"),
            )
        ).isEqualTo("allow")

        assertThat(
            TranslatePolicy.isBlockedByPreferences(
                host = "Example.COM.",
                sourceLang = "fr",
                neverSites = setOf("example.com"),
                neverLangs = emptySet(),
            )
        ).isTrue()
    }
}
