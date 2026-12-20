// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.overlays

import android.content.Context
import androidx.annotation.StringRes
import com.jestk.browser.R
import com.jestk.browser.engine.reader.ReaderEngine
import com.jestk.browser.engine.reader.ReaderFailureReason
import com.jestk.browser.engine.translate.TranslateEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Process-scoped holder so model downloads & translation caches survive sheet dismissal. */
internal object PageActionsEngines {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var translateEngine: TranslateEngine? = null

    @Volatile
    private var readerEngine: ReaderEngine? = null

    fun translate(context: Context): TranslateEngine =
        translateEngine ?: synchronized(this) {
            translateEngine ?: TranslateEngine(context.applicationContext).also { translateEngine = it }
        }

    fun reader(context: Context): ReaderEngine =
        readerEngine ?: synchronized(this) {
            readerEngine ?: ReaderEngine(context.applicationContext).also { readerEngine = it }
        }

    fun ioScope(): CoroutineScope = scope
}

/** Maps Reader failure reasons to distinct honest user-facing string resources. */
@StringRes
internal fun readerFailureMessageRes(reason: ReaderFailureReason): Int = when (reason) {
    ReaderFailureReason.UNAVAILABLE_PAGE -> R.string.reader_error_unavailable
    ReaderFailureReason.PDF_UNSUPPORTED -> R.string.reader_error_pdf
    ReaderFailureReason.NOT_ARTICLE -> R.string.reader_error_not_article
    ReaderFailureReason.PAYWALL_LIKELY -> R.string.reader_error_paywall
    ReaderFailureReason.SPA_EMPTY -> R.string.reader_error_spa
    ReaderFailureReason.MEDIA_ONLY -> R.string.reader_error_media_only
    ReaderFailureReason.FORUM_MAIN_ONLY -> R.string.reader_notice_forum_main_only
    ReaderFailureReason.ERROR -> R.string.reader_error_generic
}
