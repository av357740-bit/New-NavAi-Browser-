// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.engine

import com.jestk.browser.domain.model.SearchEngineHosts
import com.jestk.browser.domain.model.SiteZoomPolicy
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single policy gate governing when zoom, forced desktop viewport, and extra DOM scripts
 * may run on a page.
 *
 * - Skips ALL search engines (Google, DuckDuckGo, Brave, Kagi, Ecosia, Startpage, etc.) and
 *   security-challenge / CAPTCHA pages for zoom overrides, viewport overrides, and extra scripts.
 * - Also skips forced 1024px viewport overrides on [DesktopModeExemptions] domains
 *   (Google login, banking, UPI, UIDAI) so sensitive pages stay unaltered.
 */
object PageEnhancementPolicy {

    /** Known search-engine base domains embedded into the document-start ES5 skip check. */
    val SEARCH_DOMAINS: Set<String> = setOf(
        "duckduckgo.com",
        "brave.com",
        "kagi.com",
        "ecosia.org",
        "startpage.com",
        "bing.com",
        "yahoo.com",
        "baidu.com",
        "qwant.com",
        "ya.ru",
    )

    private val SEARCH_COUNTRY_BRANDS: Set<String> = setOf("google", "yandex")

    private val CHALLENGE_HOST_SUFFIXES: Set<String> = setOf(
        "challenges.cloudflare.com",
        "cloudflarecaptcha.com",
        "arkoselabs.com",
        "arkose.com",
        "hcaptcha.com",
        "recaptcha.net",
    )

    /** Static login/auth hosts where forced 1024px desktop viewport must also be skipped. */
    private val EXEMPT_VIEWPORT_HOSTS: Set<String> = setOf(
        "accounts.google.com",
        "myaccount.google.com",
        "oauth2.googleapis.com",
        "accounts.youtube.com",
        "signin.youtube.com",
    )

    /** Google app subdomains that are not search result pages and must support Desktop Site. */
    private val NON_SEARCH_GOOGLE_SUBDOMAINS: Set<String> = setOf(
        "chromewebstore.google.com",
    )

    /** True when zoom overrides, viewport overrides, or extra DOM scripts must be skipped. */
    fun shouldSkipPageEnhancements(url: String?, title: String? = null): Boolean {
        if (url.isNullOrBlank() || url == "about:blank") return true
        if (JestkWebViewClient.isSecurityChallengePage(url, title)) return true
        // `hostOf` uses java.net.URI, which throws on a raw space or an un-encoded non-ASCII
        // query (a Devanagari search). Falling back to null here meant "not a search engine", so
        // the zoom/viewport/script guards were skipped on exactly those searches.
        val host = SearchEngineHosts.hostOf(url) ?: hostFromRawUrl(url) ?: return false
        if (host.lowercase() in NON_SEARCH_GOOGLE_SUBDOMAINS) return false
        return SearchEngineHosts.isSearchEngineHost(host) || isChallengeHost(host)
    }

    /** Host taken straight from the URL text, for URLs [java.net.URI] refuses to parse. */
    private fun hostFromRawUrl(url: String): String? {
        val afterScheme = url.substringAfter("://", missingDelimiterValue = "")
        if (afterScheme.isEmpty()) return null
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
            .substringBefore('@').substringBefore(':')
            .trim().lowercase().removePrefix("www.")
        return host.takeIf { it.isNotEmpty() && it.contains('.') }
    }

    /**
     * True when the forced 1024px desktop viewport override must be skipped:
     * search engines, challenge/CAPTCHA pages, AND exempted login/banking/UPI domains.
     */
    fun shouldSkipViewportOverride(url: String?, title: String? = null): Boolean =
        shouldSkipPageEnhancements(url, title) || DesktopModeExemptions.isExempt(url)

    /** True when [host] belongs to a known CAPTCHA / challenge provider. */
    fun isChallengeHost(host: String?): Boolean {
        val clean = host?.trim()?.lowercase()?.removePrefix("www.") ?: return false
        if (clean.isEmpty()) return false
        return CHALLENGE_HOST_SUFFIXES.any { clean == it || clean.endsWith(".$it") }
    }

    /**
     * Pure ES5 JavaScript snippet that switches a page between the forced desktop layout viewport
     * (`width=1024` with a screen-fitted `initial-scale` and pinch-zoom enabled) and the page's
     * exact original `<meta name="viewport">` tag(s).
     *
     * Handles duplicate viewport tags, case-insensitive `NAME="VIEWPORT"`, modern
     * `screen.orientation.angle` (with `window.orientation` fallback), and live rotation updates.
     * Never writes custom global properties on window and never patches `window.matchMedia`.
     */
    fun buildViewportControlScript(
        forceDesktop: Boolean,
        targetWidthPx: Int = SiteZoomPolicy.DESKTOP_VIEWPORT_WIDTH_PX,
    ): String {
        val modeFlag = if (forceDesktop) "true" else "false"
        return """
            (function() {
              if (window.top !== window) return;
              if (${buildJsSkipCheck(includeExemptHosts = true)}) return;
              var force = $modeFlag;
              var targetW = $targetWidthPx;
              var doc = document;
              var storeKey = (typeof Symbol === "function") ? Symbol.for("vp.orig.v1") : null;
              var rotKey = (typeof Symbol === "function") ? Symbol.for("vp.rot.v1") : null;
              function readProp(k) {
                return k ? doc[k] : null;
              }
              function writeProp(k, val) {
                if (!k) return;
                try {
                  Object.defineProperty(doc, k, { value: val, configurable: true, enumerable: false, writable: true });
                } catch (e) {}
              }
              function getAngle() {
                if (window.screen && window.screen.orientation && typeof window.screen.orientation.angle === "number") {
                  return window.screen.orientation.angle;
                }
                return (typeof window.orientation === "number") ? window.orientation : 0;
              }
              function computeScale() {
                var sw = (window.screen && window.screen.width) ? window.screen.width : 360;
                var sh = (window.screen && window.screen.height) ? window.screen.height : sw;
                var ang = getAngle();
                var isLand = (ang === 90 || ang === -90 || ang === 270);
                var baseW = isLand ? Math.max(sw, sh) : Math.min(sw, sh);
                if (!baseW || baseW >= targetW) return 1;
                return Math.round((baseW / targetW) * 1000) / 1000;
              }
              function findMetas() {
                if (doc.querySelectorAll) {
                  try { return doc.querySelectorAll('meta[name="viewport" i]'); } catch (e) {}
                  try { return doc.querySelectorAll('meta[name="viewport"],meta[name="VIEWPORT"]'); } catch (e2) {}
                }
                var m = doc.querySelector ? doc.querySelector('meta[name="viewport"]') : null;
                return m ? [m] : [];
              }
              function apply() {
                var head = doc.head || doc.getElementsByTagName("head")[0];
                if (!head) return false;
                var metas = findMetas();
                var state = readProp(storeKey);
                if (force) {
                  if (!state) {
                    var origList = [];
                    for (var i = 0; i < metas.length; i++) {
                      origList.push(metas[i].getAttribute("content") || "");
                    }
                    state = { existed: metas.length > 0, contents: origList, active: true };
                    writeProp(storeKey, state);
                  } else {
                    state.active = true;
                  }
                  var meta = metas.length > 0 ? metas[0] : null;
                  if (!meta) {
                    meta = doc.createElement("meta");
                    meta.setAttribute("name", "viewport");
                    head.appendChild(meta);
                  }
                  var nextContent = "width=" + targetW + ", initial-scale=" + computeScale() + ", minimum-scale=0.1, maximum-scale=5.0, user-scalable=yes";
                  if (meta.getAttribute("content") !== nextContent) {
                    meta.setAttribute("content", nextContent);
                  }
                  for (var d = 1; d < metas.length; d++) {
                    if (metas[d].getAttribute("content") !== nextContent) {
                      metas[d].setAttribute("content", nextContent);
                    }
                  }
                  if (window.addEventListener && !readProp(rotKey)) {
                    var onRotate = function() {
                      var st = readProp(storeKey);
                      if (st && st.active) apply();
                    };
                    writeProp(rotKey, onRotate);
                    window.addEventListener("orientationchange", onRotate, false);
                  }
                } else {
                  if (state) {
                    state.active = false;
                    if (state.existed && metas.length > 0) {
                      for (var r = 0; r < metas.length; r++) {
                        if (r < state.contents.length) {
                          metas[r].setAttribute("content", state.contents[r]);
                        }
                      }
                    } else if (!state.existed) {
                      for (var x = metas.length - 1; x >= 0; x--) {
                        if (metas[x].parentNode) metas[x].parentNode.removeChild(metas[x]);
                      }
                    }
                    writeProp(storeKey, null);
                  }
                }
                return true;
              }
              if (!apply() && doc.addEventListener) {
                doc.addEventListener("DOMContentLoaded", apply, { once: true });
              }
            })();
        """.trimIndent()
    }

    /**
     * Pure ES5 document-start script that ONLY manages the 1024px desktop viewport override
     * (never CSS `html { zoom }`, which shrank pages like a screenshot instead of reflowing text).
     * Automatically skips search engines, CAPTCHA/challenge pages, and exempt login hosts.
     */
    fun buildDocumentStartViewportScript(
        hostZoomMap: Map<String, Int>,
        defaultZoomPercent: Int,
        forceDesktopUa: Boolean,
        thresholdPercent: Int = SiteZoomPolicy.AUTO_DESKTOP_VIEWPORT_BELOW_PERCENT,
        targetWidthPx: Int = SiteZoomPolicy.DESKTOP_VIEWPORT_WIDTH_PX,
    ): String {
        val json = JSONObject()
        hostZoomMap.forEach { (host, pct) ->
            json.put(host.lowercase(), SiteZoomPolicy.clamp(pct))
        }
        val defZoom = SiteZoomPolicy.clamp(defaultZoomPercent)
        val forceUaFlag = if (forceDesktopUa) "true" else "false"
        return """
            (function() {
              if (window.top !== window) return;
              if (${buildJsSkipCheck(includeExemptHosts = true)}) return;
              var map = $json;
              var defZoom = $defZoom;
              var forceUa = $forceUaFlag;
              var threshold = $thresholdPercent;
              var targetW = $targetWidthPx;
              var host = (location && location.hostname ? String(location.hostname) : "").toLowerCase().replace(/^www\./, "").replace(/\.$/, "");
              var pct = (host && Object.prototype.hasOwnProperty.call(map, host)) ? map[host] : defZoom;
              var force = forceUa || (pct < threshold);
              if (!force) return;
              var doc = document;
              var storeKey = (typeof Symbol === "function") ? Symbol.for("vp.orig.v1") : null;
              var rotKey = (typeof Symbol === "function") ? Symbol.for("vp.rot.v1") : null;
              function getAngle() {
                if (window.screen && window.screen.orientation && typeof window.screen.orientation.angle === "number") {
                  return window.screen.orientation.angle;
                }
                return (typeof window.orientation === "number") ? window.orientation : 0;
              }
              function findMetas() {
                if (doc.querySelectorAll) {
                  try { return doc.querySelectorAll('meta[name="viewport" i]'); } catch (e) {}
                  try { return doc.querySelectorAll('meta[name="viewport"],meta[name="VIEWPORT"]'); } catch (e2) {}
                }
                var m = doc.querySelector ? doc.querySelector('meta[name="viewport"]') : null;
                return m ? [m] : [];
              }
              function apply() {
                var head = doc.head || doc.getElementsByTagName("head")[0];
                if (!head) return false;
                var metas = findMetas();
                if (storeKey && !doc[storeKey]) {
                  var origList = [];
                  for (var i = 0; i < metas.length; i++) {
                    origList.push(metas[i].getAttribute("content") || "");
                  }
                  try {
                    Object.defineProperty(doc, storeKey, {
                      value: { existed: metas.length > 0, contents: origList, active: true },
                      configurable: true,
                      enumerable: false,
                      writable: true
                    });
                  } catch (e) {}
                }
                var meta = metas.length > 0 ? metas[0] : null;
                if (!meta) {
                  meta = doc.createElement("meta");
                  meta.setAttribute("name", "viewport");
                  head.appendChild(meta);
                }
                var sw = (window.screen && window.screen.width) ? window.screen.width : 360;
                var sh = (window.screen && window.screen.height) ? window.screen.height : sw;
                var ang = getAngle();
                var isLand = (ang === 90 || ang === -90 || ang === 270);
                var baseW = isLand ? Math.max(sw, sh) : Math.min(sw, sh);
                var scale = (!baseW || baseW >= targetW) ? 1 : (Math.round((baseW / targetW) * 1000) / 1000);
                var nextContent = "width=" + targetW + ", initial-scale=" + scale + ", minimum-scale=0.1, maximum-scale=5.0, user-scalable=yes";
                if (meta.getAttribute("content") !== nextContent) {
                  meta.setAttribute("content", nextContent);
                }
                for (var d = 1; d < metas.length; d++) {
                  if (metas[d].getAttribute("content") !== nextContent) {
                    metas[d].setAttribute("content", nextContent);
                  }
                }
                if (window.addEventListener && rotKey && !doc[rotKey]) {
                  var onRotate = function() {
                    var st = storeKey ? doc[storeKey] : null;
                    if (st && st.active) apply();
                  };
                  try {
                    Object.defineProperty(doc, rotKey, { value: onRotate, configurable: true, enumerable: false, writable: true });
                  } catch (e) {}
                  window.addEventListener("orientationchange", onRotate, false);
                }
                return true;
              }
              if (!apply() && doc.addEventListener) {
                doc.addEventListener("DOMContentLoaded", apply, { once: true });
              }
            })();
        """.trimIndent()
    }

    /** ES5 boolean expression matching search engines, challenge/CAPTCHA paths, and optional exempt hosts. */
    private fun buildJsSkipCheck(includeExemptHosts: Boolean): String {
        val nonSearchJson = JSONArray(NON_SEARCH_GOOGLE_SUBDOMAINS.toList().sorted())
        val searchJson = JSONArray(SEARCH_DOMAINS.toList().sorted())
        val brandJson = JSONArray(SEARCH_COUNTRY_BRANDS.toList().sorted())
        val challengeJson = JSONArray(CHALLENGE_HOST_SUFFIXES.toList().sorted())
        val exemptJson = JSONArray(if (includeExemptHosts) EXEMPT_VIEWPORT_HOSTS.toList().sorted() else emptyList())
        return """
            (function() {
              var h = (location && location.hostname ? String(location.hostname) : "").toLowerCase().replace(/^www\./, "").replace(/\.$/, "");
              var p = (location && location.pathname ? String(location.pathname) : "").toLowerCase();
              if (!h) return true;
              if (p.indexOf("/cdn-cgi/challenge-platform") !== -1 || p.indexOf("/recaptcha/") !== -1) return true;
              var ex = $exemptJson;
              for (var e = 0; e < ex.length; e++) {
                if (h === ex[e] || h.slice(-(ex[e].length + 1)) === "." + ex[e]) return true;
              }
              var ch = $challengeJson;
              for (var i = 0; i < ch.length; i++) {
                if (h === ch[i] || h.slice(-(ch[i].length + 1)) === "." + ch[i]) return true;
              }
              var ns = $nonSearchJson;
              for (var n = 0; n < ns.length; n++) {
                if (h === ns[n]) return false;
              }
              var sd = $searchJson;
              for (var j = 0; j < sd.length; j++) {
                if (h === sd[j] || h.slice(-(sd[j].length + 1)) === "." + sd[j]) return true;
              }
              var labels = h.split(".");
              var br = $brandJson;
              for (var k = 0; k < br.length; k++) {
                var idx = labels.lastIndexOf(br[k]);
                if (idx >= 0) {
                  var sufLen = labels.length - idx - 1;
                  if (sufLen === 1 && labels[idx + 1].length > 0) return true;
                  if (sufLen === 2 && labels[idx + 1].length >= 2 && labels[idx + 1].length <= 3 && labels[idx + 2].length === 2) return true;
                }
              }
              return false;
            })()
        """.trimIndent()
    }
}
