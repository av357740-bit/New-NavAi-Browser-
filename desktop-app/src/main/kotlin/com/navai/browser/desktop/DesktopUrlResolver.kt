package com.navai.browser.desktop

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Result of parsing user input entered in the desktop browser address bar. */
sealed interface DesktopNavTarget {
    data object Home : DesktopNavTarget
    data class Url(val url: String) : DesktopNavTarget
    data class Blocked(val reason: String) : DesktopNavTarget
}

/**
 * Pure-JVM address bar resolver and start-page builder for NavAI Desktop.
 * Allows only `https://` and `http://` destinations; blocks unsafe schemes like `javascript:`.
 */
object DesktopUrlResolver {
    const val HOME_URI = "navai://home"
    const val DEFAULT_SEARCH_TEMPLATE = "https://duckduckgo.com/?q=%s"

    fun resolve(rawInput: String): DesktopNavTarget {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || trimmed.equals(HOME_URI, ignoreCase = true)) {
            return DesktopNavTarget.Home
        }
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:") || lower.startsWith("file:")) {
            return DesktopNavTarget.Blocked("Blocked unsafe URL scheme")
        }
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            val parsed = runCatching { URI(trimmed) }.getOrNull()
            return if (parsed != null && !parsed.host.isNullOrBlank()) {
                DesktopNavTarget.Url(trimmed)
            } else {
                DesktopNavTarget.Blocked("Invalid URL")
            }
        }
        if (!trimmed.contains(' ') && trimmed.contains('.') && !trimmed.contains("://")) {
            val candidate = "https://$trimmed"
            val parsed = runCatching { URI(candidate) }.getOrNull()
            if (parsed != null && !parsed.host.isNullOrBlank()) {
                return DesktopNavTarget.Url(candidate)
            }
        }
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        return DesktopNavTarget.Url(DEFAULT_SEARCH_TEMPLATE.format(encoded))
    }

    /** Builds the lightweight HTML start page displayed inside blank desktop tabs. */
    fun buildHomeHtml(engineLabel: String, tabCount: Int): String = """
        <!DOCTYPE html>
        <html>
        <head><meta charset="utf-8"><title>NavAI Browser</title></head>
        <body style="font-family: sans-serif; background: #f4f6fa; color: #1f2937; padding: 36px; text-align: center;">
          <h1 style="margin-bottom: 4px; color: #0f172a;">NavAI Browser</h1>
          <p style="margin-top: 0; color: #475569; font-size: 13px;">Powered by Pravej Ahmad &bull; &#8377;0 Free Open Core</p>
          <p style="margin: 22px auto; max-width: 520px; background: #ffffff; border: 1px solid #cbd5e1; padding: 14px;">
            Type any website (like <b>example.com</b>) or search words in the address bar above and press Enter.
          </p>
          <p style="color: #64748b; font-size: 12px;">
            Quick links:
            <a href="https://duckduckgo.com">DuckDuckGo</a> &bull;
            <a href="https://addons.mozilla.org">Mozilla Add-ons</a> &bull;
            <a href="https://github.com/av357740-bit/New-NavAi-Browser-">GitHub</a>
          </p>
          <p style="margin-top: 28px; color: #64748b; font-size: 11px;">
            Engine profile: <b>${escapeHtml(engineLabel)}</b> &bull; Open tabs: <b>$tabCount</b>
          </p>
          <p style="color: #94a3b8; font-size: 11px;">
            Note: Lightweight built-in viewer renders standard HTML pages; full JavaScript web apps require native WebView2/Gecko runtime binding.
          </p>
        </body>
        </html>
    """.trimIndent()

    fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
