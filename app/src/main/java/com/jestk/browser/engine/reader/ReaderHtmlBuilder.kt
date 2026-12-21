package com.jestk.browser.engine.reader

/**
 * Builds self-contained HTML for the isolated Reader WebView (`javaScriptEnabled = false`).
 * Escapes all untrusted metadata and strips active script/event handlers from extracted HTML.
 */
object ReaderHtmlBuilder {

    fun build(
        title: String,
        byline: String?,
        siteName: String?,
        contentHtml: String,
        theme: ReaderTheme,
        fontPercent: Int,
        forumNote: String? = null,
        fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    ): String {
        val safeFont = ReaderPolicy.clampFontPercent(fontPercent)
        val bodyFontCss = when (fontFamily) {
            ReaderFontFamily.SANS_SERIF -> "-apple-system, Roboto, \"Noto Sans\", sans-serif"
            ReaderFontFamily.SERIF -> "Georgia, \"Noto Serif\", serif"
        }
        val (bg, fg, muted, border, link) = when (theme) {
            ReaderTheme.LIGHT -> listOf("#FFFFFF", "#1F2328", "#57606A", "#D0D7DE", "#0969DA")
            ReaderTheme.SEPIA -> listOf("#F4ECD8", "#3B2F2F", "#6B5B4B", "#D8CBB0", "#8A4B08")
            ReaderTheme.DARK -> listOf("#121212", "#EAEAEA", "#A8A8A8", "#2C2C2C", "#8AB4F8")
        }
        val escapedTitle = escapeHtml(title)
        val escapedByline = byline?.takeIf { it.isNotBlank() }?.let { "<p class=\"meta\">${escapeHtml(it)}</p>" }.orEmpty()
        val escapedSite = siteName?.takeIf { it.isNotBlank() }?.let { "<div class=\"site\">${escapeHtml(it)}</div>" }.orEmpty()
        val escapedForum = forumNote?.takeIf { it.isNotBlank() }?.let { "<div class=\"notice\">${escapeHtml(it)}</div>" }.orEmpty()
        val safeBody = stripActiveMarkup(contentHtml)
        val fontSizeRem = "%.2f".format(safeFont / 100f)

        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https: http: data:; style-src 'unsafe-inline';" />
              <style>
                :root { color-scheme: ${if (theme == ReaderTheme.DARK) "dark" else "light"}; }
                html, body {
                  margin: 0;
                  padding: 0;
                  background: $bg;
                  color: $fg;
                  font-family: $bodyFontCss;
                  font-size: ${fontSizeRem}rem;
                  line-height: 1.65;
                  -webkit-font-smoothing: antialiased;
                }
                main {
                  max-width: 720px;
                  margin: 0 auto;
                  padding: 20px 20px 72px;
                  word-wrap: break-word;
                }
                .site {
                  font-family: -apple-system, Roboto, sans-serif;
                  font-size: 0.78rem;
                  letter-spacing: 0.04em;
                  text-transform: uppercase;
                  color: $muted;
                  margin-bottom: 8px;
                }
                h1 {
                  font-family: -apple-system, Roboto, sans-serif;
                  font-size: 1.55em;
                  line-height: 1.25;
                  margin: 0 0 10px;
                }
                .meta {
                  font-family: -apple-system, Roboto, sans-serif;
                  font-size: 0.85em;
                  color: $muted;
                  margin: 0 0 20px;
                  padding-bottom: 14px;
                  border-bottom: 1px solid $border;
                }
                .notice {
                  font-family: -apple-system, Roboto, sans-serif;
                  font-size: 0.82em;
                  color: $muted;
                  border: 1px solid $border;
                  border-radius: 10px;
                  padding: 10px 12px;
                  margin: 0 0 18px;
                }
                p, li, blockquote { margin: 0 0 1em; }
                img, video, figure { max-width: 100%; height: auto; border-radius: 8px; }
                pre, code {
                  font-family: monospace;
                  font-size: 0.88em;
                  overflow-x: auto;
                }
                blockquote {
                  border-left: 3px solid $border;
                  padding-left: 14px;
                  color: $muted;
                }
                a { color: $link; }
              </style>
            </head>
            <body>
              <main>
                $escapedSite
                <h1>$escapedTitle</h1>
                $escapedByline
                $escapedForum
                <article>$safeBody</article>
              </main>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    /** Defense-in-depth sanitizer even though the Reader WebView has `javaScriptEnabled = false`. */
    private fun stripActiveMarkup(html: String): String =
        html.replace(Regex("<script\\b[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<iframe\\b[^>]*>[\\s\\S]*?</iframe>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<object\\b[^>]*>[\\s\\S]*?</object>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+on[a-z]+\\s*=\\s*\"[^\"]*\"", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+on[a-z]+\\s*=\\s*'[^']*'", RegexOption.IGNORE_CASE), "")
            .replace(Regex("javascript\\s*:", RegexOption.IGNORE_CASE), "")
}
