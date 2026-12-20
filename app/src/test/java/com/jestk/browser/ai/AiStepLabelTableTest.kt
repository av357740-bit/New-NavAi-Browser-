package com.jestk.browser.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiStepLabelTableTest {

    @Test
    fun allLabelsAreUnder40CharsAndExcludeBannedWord() {
        val banned = "thinking"
        val entries = AiStepLabelTable.allEntries()
        assertTrue("Table must include at least 37 tool entries", entries.size >= 37)
        entries.forEach { (tool, triple) ->
            listOf(triple.first, triple.second, triple.third).forEach { label ->
                assertTrue(
                    "Label for '$tool' must be non-blank",
                    label.isNotBlank(),
                )
                assertTrue(
                    "Label '$label' for '$tool' exceeds 39 chars (${label.length})",
                    label.length < AiStepLabelTable.MAX_LABEL_LENGTH,
                )
                assertFalse(
                    "Label '$label' for '$tool' contains forbidden word",
                    label.lowercase().contains(banned),
                )
            }
        }
    }

    @Test
    fun labelForNormalizesSnakeCaseAndTruncatesLongHints() {
        val label = AiStepLabelTable.labelFor(
            toolName = "navai_type_text",
            stepHint = "very_long_field_name_that_would_overflow_the_strip",
            language = AiLabelLanguage.EN,
        )
        assertTrue(label.length < AiStepLabelTable.MAX_LABEL_LENGTH)
        assertFalse(label.lowercase().contains("thinking"))
    }
}
