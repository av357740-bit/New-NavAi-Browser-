package com.jestk.browser.engine.reader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReaderLogicTest {

    @Test
    fun clampFontPercent_enforces100To250Range() {
        assertThat(ReaderPolicy.clampFontPercent(70)).isEqualTo(100)
        assertThat(ReaderPolicy.clampFontPercent(100)).isEqualTo(100)
        assertThat(ReaderPolicy.clampFontPercent(145)).isEqualTo(145)
        assertThat(ReaderPolicy.clampFontPercent(250)).isEqualTo(250)
        assertThat(ReaderPolicy.clampFontPercent(400)).isEqualTo(250)
    }

    @Test
    fun precheckUrl_rejectsBlankNonHttpAndPdf() {
        assertThat(ReaderPolicy.precheckUrl(null)).isEqualTo(ReaderFailureReason.UNAVAILABLE_PAGE)
        assertThat(ReaderPolicy.precheckUrl("")).isEqualTo(ReaderFailureReason.UNAVAILABLE_PAGE)
        assertThat(ReaderPolicy.precheckUrl("about:blank")).isEqualTo(ReaderFailureReason.UNAVAILABLE_PAGE)
        assertThat(ReaderPolicy.precheckUrl("file:///sdcard/doc.html")).isEqualTo(ReaderFailureReason.UNAVAILABLE_PAGE)
        assertThat(ReaderPolicy.precheckUrl("https://example.com/report.PDF?dl=1")).isEqualTo(ReaderFailureReason.PDF_UNSUPPORTED)
        assertThat(ReaderPolicy.precheckUrl("https://example.com/article/123")).isNull()
        assertThat(ReaderPolicy.precheckUrl("http://example.org/post")).isNull()
    }

    @Test
    fun classifyFailure_mapsDistinctReasonsHonestly() {
        assertThat(ReaderPolicy.classifyFailure("pdf")).isEqualTo(ReaderFailureReason.PDF_UNSUPPORTED)
        assertThat(ReaderPolicy.classifyFailure("paywall")).isEqualTo(ReaderFailureReason.PAYWALL_LIKELY)
        assertThat(ReaderPolicy.classifyFailure("spa_empty")).isEqualTo(ReaderFailureReason.SPA_EMPTY)
        assertThat(ReaderPolicy.classifyFailure("media_only")).isEqualTo(ReaderFailureReason.MEDIA_ONLY)
        assertThat(ReaderPolicy.classifyFailure("not_article")).isEqualTo(ReaderFailureReason.NOT_ARTICLE)
        assertThat(ReaderPolicy.classifyFailure("unavailable")).isEqualTo(ReaderFailureReason.UNAVAILABLE_PAGE)
        assertThat(ReaderPolicy.classifyFailure("unknown")).isEqualTo(ReaderFailureReason.ERROR)
        assertThat(ReaderPolicy.classifyFailure(null)).isEqualTo(ReaderFailureReason.ERROR)
    }
}
