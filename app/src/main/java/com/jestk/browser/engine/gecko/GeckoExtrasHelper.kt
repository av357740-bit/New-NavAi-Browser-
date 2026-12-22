package com.jestk.browser.engine.gecko

import com.jestk.browser.domain.model.SiteZoomPolicy
import com.jestk.browser.engine.resolveDesktopMode
import kotlinx.coroutines.suspendCancellableCoroutine
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import java.io.InputStream
import kotlin.coroutines.resume

/** Resolved viewport/desktop configuration for a GeckoView tab. */
data class GeckoViewportDecision(
    val desktopUserAgent: Boolean,
    val forceDesktopViewport: Boolean,
    val clampedZoomPercent: Int,
)

/**
 * Shared helpers for GeckoView theme, desktop/zoom parity, same-domain favicon safety,
 * and PDF / Print actions (Phase 3.6). Reuses existing domain policies instead of duplicating rules.
 */
object GeckoExtrasHelper {

    /** Maps NavAI dark-mode state to GeckoView's native preferred color scheme (no matchMedia shim). */
    fun colorSchemeFor(isDark: Boolean): Int =
        if (isDark) GeckoRuntimeSettings.COLOR_SCHEME_DARK
        else GeckoRuntimeSettings.COLOR_SCHEME_LIGHT

    /**
     * Resolves desktop UA, 1024px desktop viewport, and clamped zoom percent using the exact
     * same precedence rules as WebView (`SiteZoomPolicy` + `resolveDesktopMode`).
     */
    fun resolveViewport(
        pageOverride: Boolean?,
        siteRule: Boolean?,
        workspaceDesktop: Boolean?,
        pageZoomPercent: Int,
        isExempt: Boolean = false,
    ): GeckoViewportDecision {
        val clampedZoom = SiteZoomPolicy.clamp(pageZoomPercent)
        val desktopUa = resolveDesktopMode(
            pageOverride = pageOverride,
            siteRule = siteRule,
            workspaceDesktop = workspaceDesktop,
            appDefault = false,
            isExempt = isExempt,
        )
        val forceDesktopViewport = SiteZoomPolicy.shouldForceDesktopViewport(
            pageZoomPercent = clampedZoom,
            explicitDesktopMode = desktopUa,
        )
        return GeckoViewportDecision(
            desktopUserAgent = desktopUa,
            forceDesktopViewport = forceDesktopViewport,
            clampedZoomPercent = clampedZoom,
        )
    }

    /**
     * Verifies a favicon belongs to the tab's current normalized host before caching or updating
     * UI state (prevents stale cross-domain icon bleed per repository favicon invariant).
     */
    fun shouldAcceptFavicon(tabUrl: String?, pageUrl: String?): Boolean {
        val tabHost = SiteZoomPolicy.normalizeHost(tabUrl) ?: return false
        val pageHost = SiteZoomPolicy.normalizeHost(pageUrl) ?: return false
        return tabHost.equals(pageHost, ignoreCase = true)
    }

    /** Returns true when the current GeckoView document is rendered by PDF.js. */
    suspend fun isPdfDocument(session: GeckoSession): Boolean = suspendCancellableCoroutine { cont ->
        runCatching {
            session.isPdfJs().accept(
                { isPdf -> if (cont.isActive) cont.resume(isPdf == true) },
                { if (cont.isActive) cont.resume(false) },
            )
        }.onFailure {
            if (cont.isActive) cont.resume(false)
        }
    }

    /** Exports the active GeckoView page as a PDF stream, or null if unsupported/failed. */
    suspend fun saveAsPdf(session: GeckoSession): InputStream? = suspendCancellableCoroutine { cont ->
        runCatching {
            session.saveAsPdf().accept(
                { stream -> if (cont.isActive) cont.resume(stream) },
                { if (cont.isActive) cont.resume(null) },
            )
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }

    /** Triggers Android's native print flow for the active GeckoView page. */
    fun printPage(session: GeckoSession) {
        session.printPageContent()
    }
}
