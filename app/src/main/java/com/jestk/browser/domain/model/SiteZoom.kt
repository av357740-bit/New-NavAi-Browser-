package com.jestk.browser.domain.model

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.IDN
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Real CSS page zoom constants, host normalization, and resolution logic.
 */
object SiteZoomPolicy {
    const val DEFAULT_PERCENT = 100
    const val MIN_PERCENT = 50
    const val MAX_PERCENT = 200
    const val COMBINED_MAX_PERCENT = 200
    const val DESKTOP_VIEWPORT_WIDTH_PX = 1024
    const val AUTO_DESKTOP_VIEWPORT_BELOW_PERCENT = 67
    const val SCOPE_SITE = "site"

    /** Fixed slider stops matching Plan v11 §3. */
    val STEPS: List<Int> = listOf(50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200)

    /** True when the 1024px desktop layout viewport should be active (manual Desktop Site or zoom < 67%). */
    fun shouldForceDesktopViewport(
        pageZoomPercent: Int,
        explicitDesktopMode: Boolean = false,
    ): Boolean = explicitDesktopMode || clamp(pageZoomPercent) < AUTO_DESKTOP_VIEWPORT_BELOW_PERCENT

    /**
     * Text-reflow WebView `settings.textZoom` value when CSS `html { zoom }` is NOT used.
     * - For zoom >= 67%: scales text cleanly via `systemFontScale * userTextZoom * (pageZoom / 100)`
     *   so text reflows instead of shrinking the whole page like a screenshot.
     * - For zoom < 67% (auto 1024px desktop viewport): keeps textZoom at baseline readability
     *   (`systemFontScale * userTextZoom`) so the fitted 1024px desktop layout remains legible.
     */
    fun reflowTextZoom(
        systemFontScale: Float,
        userTextZoomPercent: Int,
        pageZoomPercent: Int,
    ): Int {
        val safeScale = if (systemFontScale.isFinite() && systemFontScale > 0f) systemFontScale else 1f
        val clampedPage = clamp(pageZoomPercent)
        val multiplier = if (clampedPage < AUTO_DESKTOP_VIEWPORT_BELOW_PERCENT) 1f else clampedPage / 100f
        return (safeScale * userTextZoomPercent * multiplier).roundToInt().coerceIn(MIN_PERCENT, MAX_PERCENT)
    }

    /** Clamps a raw zoom percent to the supported CSS zoom range. */
    fun clamp(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    /** Snaps any zoom percent to the closest fixed step in [STEPS]. */
    fun snapToStep(percent: Int): Int {
        val clamped = clamp(percent)
        return STEPS.minByOrNull { abs(it - clamped) } ?: DEFAULT_PERCENT
    }

    /**
     * Normalizes a URL or hostname to lowercase punycode host key.
     * Returns null for `about:blank`, `file:`, `data:`, `javascript:`, empty strings,
     * and raw IPv4 / IPv6 addresses so zoom stays ephemeral there.
     */
    fun normalizeHost(urlOrHost: String?): String? {
        val raw = urlOrHost?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val lower = raw.lowercase(Locale.ROOT)
        if (
            lower == "about:blank" ||
            lower.startsWith("about:") ||
            lower.startsWith("file:") ||
            lower.startsWith("data:") ||
            lower.startsWith("content:") ||
            lower.startsWith("javascript:") ||
            lower.startsWith("blob:")
        ) {
            return null
        }

        val candidate = if ("://" in raw) {
            raw.toHttpUrlOrNull()?.host ?: return null
        } else {
            val stripped = raw
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
            val withoutBrackets = if (stripped.startsWith("[")) {
                // Bracketed IPv6 literal — excluded from persistent site zoom.
                return null
            } else {
                stripped.substringBefore(':')
            }
            "https://$withoutBrackets/".toHttpUrlOrNull()?.host ?: return null
        }

        val ascii = runCatching { IDN.toASCII(candidate, IDN.ALLOW_UNASSIGNED) }
            .getOrDefault(candidate)
            .trim()
            .trimEnd('.')
            .lowercase(Locale.ROOT)

        val normalized = if (ascii.startsWith("www.") && ascii.indexOf('.', 4) > 4) {
            ascii.removePrefix("www.")
        } else {
            ascii
        }

        if (normalized.isEmpty() || isIpAddress(normalized)) return null
        return normalized
    }

    /** Detects IPv4 and IPv6 literals without Android framework dependencies (JVM-test safe). */
    fun isIpAddress(host: String): Boolean {
        val clean = host.removePrefix("[").removeSuffix("]")
        if (clean.contains(':')) return true
        val parts = clean.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all(Char::isDigit) && part.toInt() in 0..255
        }
    }

    /**
     * Resolves the effective CSS page zoom percent for a page.
     * Precedence: incognito in-memory override (if incognito) -> persisted per-site map -> global default.
     */
    fun resolvePercent(
        urlOrHost: String?,
        persistedMap: Map<String, Int>,
        incognitoMap: Map<String, Int>,
        globalDefault: Int,
        isIncognito: Boolean,
    ): Int {
        val host = normalizeHost(urlOrHost) ?: return clamp(globalDefault)
        if (isIncognito) {
            incognitoMap[host]?.let { return clamp(it) }
        }
        persistedMap[host]?.let { return clamp(it) }
        return clamp(globalDefault)
    }

    /**
     * Caps the combined pageZoom x textZoom product to [COMBINED_MAX_PERCENT] (200%)
     * so fixed headers (e.g., 56px -> 84px at 1.5x) and `100vh` blocks do not overflow the screen.
     */
    fun capTextZoomForPageZoom(pageZoomPercent: Int, effectiveTextZoomPercent: Int): Int {
        val page = clamp(pageZoomPercent)
        val maxAllowedTextZoom = ((COMBINED_MAX_PERCENT * 100f) / page).roundToInt().coerceAtLeast(100)
        return effectiveTextZoomPercent.coerceIn(50, maxAllowedTextZoom)
    }

    /** Computes combined accessibility fontScale * userTextZoom, then caps with pageZoom. */
    fun effectiveTextZoom(
        systemFontScale: Float,
        userTextZoomPercent: Int,
        pageZoomPercent: Int,
    ): Int {
        val safeScale = if (systemFontScale.isFinite() && systemFontScale > 0f) systemFontScale else 1f
        val combined = (safeScale * userTextZoomPercent).roundToInt()
        return capTextZoomForPageZoom(pageZoomPercent, combined)
    }

    /** Formats a percent as a CSS `zoom` factor string (e.g., 125 -> "1.25"). */
    fun toCssZoomFactor(percent: Int): String {
        val clamped = clamp(percent)
        val whole = clamped / 100
        val frac = clamped % 100
        return if (frac == 0) "$whole" else String.format(Locale.ROOT, "%.2f", clamped / 100f).trimEnd('0').trimEnd('.')
    }
}

data class SiteZoom(
    val host: String,
    val zoomPercent: Int,
    val scope: String = SiteZoomPolicy.SCOPE_SITE,
    val updatedAt: Long = System.currentTimeMillis(),
)
