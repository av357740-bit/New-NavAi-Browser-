package com.jestk.browser.engine.gecko

import kotlinx.coroutines.suspendCancellableCoroutine
import org.mozilla.geckoview.GeckoSession
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Free, offline, on-device translation and Reader eligibility helpers for GeckoView (Phase 6).
 * Uses GeckoView's built-in `TranslationsController` with zero paid cloud APIs (₹0).
 */
object GeckoTranslateAndReader {

    /** Translates the active page between BCP-47 language tags (e.g. `"en"` → `"hi"`). */
    suspend fun translatePage(
        session: GeckoSession,
        fromLanguage: String,
        toLanguage: String,
    ): Boolean {
        val src = fromLanguage.trim()
        val dst = toLanguage.trim()
        if (src.isEmpty() || dst.isEmpty() || src.equals(dst, ignoreCase = true)) return false
        val translation = session.sessionTranslation ?: return false
        return suspendCancellableCoroutine { cont ->
            runCatching {
                translation.translate(src, dst, null).accept(
                    { if (cont.isActive) cont.resume(true) },
                    { if (cont.isActive) cont.resume(false) },
                )
            }.onFailure {
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    /** Restores the page to its original untranslated text. */
    suspend fun restoreOriginal(session: GeckoSession): Boolean {
        val translation = session.sessionTranslation ?: return false
        return suspendCancellableCoroutine { cont ->
            runCatching {
                translation.restoreOriginalPage().accept(
                    { if (cont.isActive) cont.resume(true) },
                    { if (cont.isActive) cont.resume(false) },
                )
            }.onFailure {
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    /** Saves or clears the per-site "Never translate this site" preference inside GeckoView. */
    suspend fun setNeverTranslateSite(session: GeckoSession, neverTranslate: Boolean): Boolean {
        val translation = session.sessionTranslation ?: return false
        return suspendCancellableCoroutine { cont ->
            runCatching {
                translation.setNeverTranslateSiteSetting(neverTranslate).accept(
                    { if (cont.isActive) cont.resume(true) },
                    { if (cont.isActive) cont.resume(false) },
                )
            }.onFailure {
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    /**
     * True only for regular HTTP/HTTPS pages that are not anti-bot challenges, keeping Reader
     * mode away from internal browser/extension screens and CAPTCHA flows.
     */
    fun shouldAllowReaderMode(url: String?): Boolean {
        val lower = url?.trim()?.lowercase(Locale.US).orEmpty()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        return !GeckoPrivacyAndCoexistence.isSecurityChallengeUrl(lower)
    }
}
