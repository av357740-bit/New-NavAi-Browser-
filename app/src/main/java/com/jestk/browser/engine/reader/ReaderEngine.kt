package com.jestk.browser.engine.reader

import android.content.Context
import android.util.Log
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.resume

private const val TAG = "ReaderEngine"

/**
 * Two-stage Show Reader engine backed by Mozilla Readability.js v0.6.0 (Apache-2.0) in assets:
 * 1. Fast gate: `isProbablyReaderable(document)` (9–46 ms).
 * 2. Clone parse: `document.cloneNode(true)` -> `new Readability(clone).parse()` inside `try/catch`
 *    (leaves the live DOM untouched so closing Reader returns instantaneously without reload).
 *
 * Includes Trusted Types fallback extractor and one 800 ms retry for SPA pages.
 */
class ReaderEngine(private val context: Context) {

    @Volatile
    private var cachedReadabilityScript: String? = null

    suspend fun extractArticle(webView: WebView, pageUrl: String): ReaderResult {
        ReaderPolicy.precheckUrl(pageUrl)?.let { return ReaderResult.Failure(it) }

        val scripts = loadAssetsScript() ?: return ReaderResult.Failure(ReaderFailureReason.ERROR)
        val firstAttempt = runExtraction(webView, scripts, pageUrl)
        if (firstAttempt is ReaderResult.Failure && firstAttempt.reason == ReaderFailureReason.SPA_EMPTY) {
            // Retry once after 800 ms for client-rendered SPAs (Plan v11 §2).
            delay(800L)
            return runExtraction(webView, scripts, pageUrl)
        }
        return firstAttempt
    }

    private suspend fun runExtraction(
        webView: WebView,
        readabilityBundle: String,
        pageUrl: String,
    ): ReaderResult {
        val js = buildExtractionScript(readabilityBundle)
        val raw = evaluateJs(webView, js)
        val jsonText = unwrapJsString(raw)
        if (jsonText.isBlank()) return ReaderResult.Failure(ReaderFailureReason.UNAVAILABLE_PAGE)

        val obj = runCatching { JSONObject(jsonText) }.getOrNull()
            ?: return ReaderResult.Failure(ReaderFailureReason.ERROR)

        if (!obj.optBoolean("ok", false)) {
            return ReaderResult.Failure(ReaderPolicy.classifyFailure(obj.optString("reason")))
        }
        val content = obj.optString("content").trim()
        if (content.isEmpty()) return ReaderResult.Failure(ReaderFailureReason.NOT_ARTICLE)

        return ReaderResult.Success(
            ReaderArticle(
                pageUrl = pageUrl,
                title = obj.optString("title").ifBlank { webView.title.orEmpty() },
                byline = obj.optString("byline").ifBlank { null },
                siteName = obj.optString("siteName").ifBlank { null },
                contentHtml = content,
                textLength = obj.optInt("length", content.length),
                isForumMainOnly = obj.optBoolean("isForum", false),
            ),
        )
    }

    private suspend fun loadAssetsScript(): String? = withContext(Dispatchers.IO) {
        cachedReadabilityScript?.let { return@withContext it }
        runCatching {
            val readerable = context.assets.open("reader/Readability-readerable.js").bufferedReader().use { it.readText() }
            val readability = context.assets.open("reader/Readability.js").bufferedReader().use { it.readText() }
            "$readerable\n;\n$readability"
        }.onFailure {
            Log.w(TAG, "Failed to load Readability assets", it)
        }.getOrNull()?.also { cachedReadabilityScript = it }
    }

    private fun buildExtractionScript(readabilityBundle: String): String = """
        (function() {
          try {
            if (!document || !document.body) {
              return JSON.stringify({ ok: false, reason: "unavailable" });
            }
            var urlLower = String(location.href || "").toLowerCase();
            if (urlLower.indexOf(".pdf") !== -1) {
              return JSON.stringify({ ok: false, reason: "pdf" });
            }
            var bodyText = (document.body.innerText || "").trim();
            if (bodyText.length < 140) {
              var mediaCount = document.querySelectorAll("img, video, iframe").length;
              if (mediaCount >= 3) {
                return JSON.stringify({ ok: false, reason: "media_only" });
              }
              return JSON.stringify({ ok: false, reason: "spa_empty" });
            }
            var hasPaywallMarker = !!document.querySelector(
              "[class*='paywall'], [id*='paywall'], [data-testid*='paywall'], .subscribe-wall, .metered-content"
            );
            var isForum = !!document.querySelector(
              "[data-reddit-post], .forum-post, .topic-body, .discourse-post, [itemtype*='DiscussionForumPosting']"
            );
            var module = undefined;
            $readabilityBundle
            var readerable = true;
            if (typeof isProbablyReaderable === "function") {
              readerable = isProbablyReaderable(document, { minContentLength: 140 });
            }
            if (!readerable) {
              if (hasPaywallMarker) {
                return JSON.stringify({ ok: false, reason: "paywall" });
              }
              return JSON.stringify({ ok: false, reason: "not_article" });
            }
            var article = null;
            try {
              var cloned = document.cloneNode(true);
              if (typeof Readability === "function") {
                article = new Readability(cloned).parse();
              }
            } catch (ttErr) {
              // Trusted Types fallback minimal extractor (leaves original DOM untouched).
              var mainEl = document.querySelector("article, main, [role='main']") || document.body;
              var paras = mainEl.querySelectorAll("h1, h2, h3, p, blockquote, ul, ol, pre");
              var parts = [];
              for (var i = 0; i < paras.length; i++) {
                var txt = (paras[i].innerText || "").trim();
                if (!txt) continue;
                var tag = paras[i].tagName.toLowerCase();
                var esc = txt.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
                parts.push("<" + tag + ">" + esc + "</" + tag + ">");
              }
              var fallbackHtml = parts.join("\n");
              if (fallbackHtml.length > 0) {
                article = {
                  title: document.title || "",
                  byline: "",
                  siteName: location.hostname || "",
                  content: fallbackHtml,
                  length: bodyText.length
                };
              }
            }
            if (!article || !article.content) {
              if (hasPaywallMarker) return JSON.stringify({ ok: false, reason: "paywall" });
              return JSON.stringify({ ok: false, reason: "not_article" });
            }
            if (hasPaywallMarker && (article.length || 0) < 400) {
              return JSON.stringify({ ok: false, reason: "paywall" });
            }
            return JSON.stringify({
              ok: true,
              title: article.title || document.title || "",
              byline: article.byline || "",
              siteName: article.siteName || location.hostname || "",
              content: article.content,
              length: article.length || 0,
              isForum: isForum
            });
          } catch (e) {
            return JSON.stringify({ ok: false, reason: "error" });
          }
        })();
    """.trimIndent()

    private suspend fun evaluateJs(webView: WebView, script: String): String? =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    webView.evaluateJavascript(script) { value ->
                        if (cont.isActive) cont.resume(value)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    private fun unwrapJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching { JSONObject("{\"v\":$raw}").getString("v") }
            .getOrElse { raw.trim('"') }
    }
}
