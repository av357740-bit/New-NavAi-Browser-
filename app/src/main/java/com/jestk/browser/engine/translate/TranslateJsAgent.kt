package com.jestk.browser.engine.translate

import org.json.JSONArray
import org.json.JSONObject

/**
 * ES5-safe DOM translation agent injected ONLY via `WebView.evaluateJavascript`
 * (bypasses page CSP, unlike `loadUrl("javascript:")` or `<script src>`).
 *
 * Guarantees:
 * - Preserves DOM nodes & event listeners (stores original text in JS `Map`, never clones/replaces `innerHTML`).
 * - Skips SCRIPT/STYLE/NOSCRIPT/TEXTAREA/CODE/PRE/SVG/IFRAME/CANVAS/VIDEO/AUDIO/SELECT,
 *   `contenteditable`, `translate="no"`, `class="notranslate"`, <2 chars, and digits-only text.
 * - Visible-first (`IntersectionObserver`) + `MutationObserver` (~400ms debounce, <=200 nodes/batch).
 * - Updates `document.documentElement.lang` and restores it cleanly on `restoreOriginal()`.
 */
internal object TranslateJsAgent {

    /** Installs the in-page translation agent and starts scanning visible text nodes. */
    fun buildInstallAndScanScript(targetLang: String): String {
        val escapedLang = JSONObject.quote(targetLang)
        return """
            (function() {
              var AGENT_KEY = (typeof Symbol === "function" && Symbol.for) ? Symbol.for("navai.tx.agent") : "navaiTxAgent";
              var existingAgent = window[AGENT_KEY];
              if (existingAgent) {
                existingAgent.targetLang = $escapedLang;
                return existingAgent.scan();
              }
              var SKIP_TAGS = {
                SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEXTAREA: 1, CODE: 1, PRE: 1,
                SVG: 1, IFRAME: 1, CANVAS: 1, VIDEO: 1, AUDIO: 1, SELECT: 1
              };
              var MAX_BATCH = ${TranslatePolicy.MAX_BATCH_NODES};
              var originals = new Map();
              var nodeById = new Map();
              var idByNode = new WeakMap();
              var cache = new Map();
              var queue = [];
              var queuedSet = new Set();
              var nextId = 1;
              var origLang = document.documentElement ? (document.documentElement.getAttribute("lang") || "") : "";
              var mutationTimer = null;
              var observer = null;
              var intersectionObserver = null;
              var active = false;

              function isSkippableElement(el) {
                while (el && el.nodeType === 1) {
                  var tag = el.tagName ? el.tagName.toUpperCase() : "";
                  if (SKIP_TAGS[tag]) return true;
                  var ce = el.getAttribute("contenteditable");
                  if (ce === "" || ce === "true" || ce === "plaintext-only") return true;
                  var tr = el.getAttribute("translate");
                  if (tr && tr.toLowerCase() === "no") return true;
                  var cls = el.className;
                  if (typeof cls === "string" && /\bnotranslate\b/i.test(cls)) return true;
                  el = el.parentElement;
                }
                return false;
              }

              function isTranslatableText(raw) {
                if (!raw) return false;
                var t = raw.replace(/\s+/g, " ").trim();
                if (t.length < 2) return false;
                if (/^[\d\s.,:%+\-/$₹€£]+$/.test(t)) return false;
                return true;
              }

              function registerNode(node) {
                if (!node || node.nodeType !== 3) return null;
                if (!node.parentElement || isSkippableElement(node.parentElement)) return null;
                var text = node.nodeValue || "";
                if (!isTranslatableText(text)) return null;
                var existingId = idByNode.get(node);
                if (!existingId) {
                  existingId = nextId++;
                  idByNode.set(node, existingId);
                  nodeById.set(existingId, node);
                  originals.set(node, text);
                }
                return existingId;
              }

              function isInViewport(el) {
                if (!el || !el.getBoundingClientRect) return false;
                var r = el.getBoundingClientRect();
                var vh = window.innerHeight || document.documentElement.clientHeight || 800;
                return r.bottom >= -120 && r.top <= vh + 240;
              }

              function enqueueId(id, highPriority) {
                if (queuedSet.has(id)) return;
                queuedSet.add(id);
                if (highPriority) {
                  queue.unshift(id);
                } else {
                  queue.push(id);
                }
              }

              function collectNodes(root) {
                if (!root) return 0;
                var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null, false);
                var count = 0;
                var node;
                while ((node = walker.nextNode())) {
                  var id = registerNode(node);
                  if (!id) continue;
                  var parent = node.parentElement;
                  var visible = isInViewport(parent);
                  if (visible) {
                    enqueueId(id, true);
                  } else {
                    if (intersectionObserver && parent) {
                      try { intersectionObserver.observe(parent); } catch (e) {}
                    }
                    enqueueId(id, false);
                  }
                  count++;
                }
                return count;
              }

              function startObservers() {
                if (typeof IntersectionObserver !== "undefined" && !intersectionObserver) {
                  intersectionObserver = new IntersectionObserver(function(entries) {
                    if (!active) return;
                    for (var i = 0; i < entries.length; i++) {
                      if (!entries[i].isIntersecting) continue;
                      var target = entries[i].target;
                      var walker = document.createTreeWalker(target, NodeFilter.SHOW_TEXT, null, false);
                      var n;
                      while ((n = walker.nextNode())) {
                        var id = idByNode.get(n);
                        if (id && !queuedSet.has(id)) enqueueId(id, true);
                      }
                      intersectionObserver.unobserve(target);
                    }
                  }, { rootMargin: "200px 0px" });
                }
                if (typeof MutationObserver !== "undefined" && !observer && document.body) {
                  observer = new MutationObserver(function(mutations) {
                    if (!active) return;
                    if (mutationTimer) clearTimeout(mutationTimer);
                    mutationTimer = setTimeout(function() {
                      for (var i = 0; i < mutations.length; i++) {
                        var added = mutations[i].addedNodes;
                        if (!added) continue;
                        for (var j = 0; j < added.length; j++) {
                          var node = added[j];
                          if (node.nodeType === 3) {
                            var id = registerNode(node);
                            if (id) enqueueId(id, true);
                          } else if (node.nodeType === 1) {
                            collectNodes(node);
                          }
                        }
                      }
                    }, 400);
                  });
                  observer.observe(document.body, { childList: true, subtree: true });
                }
              }

              var agent = {
                targetLang: $escapedLang,
                scan: function() {
                  active = true;
                  startObservers();
                  if (document.body) collectNodes(document.body);
                  return JSON.stringify({
                    lang: origLang,
                    pending: queue.length
                  });
                },
                nextBatch: function(limit) {
                  var max = limit || MAX_BATCH;
                  var items = [];
                  while (queue.length > 0 && items.length < max) {
                    var id = queue.shift();
                    var node = nodeById.get(id);
                    if (!node || !node.isConnected) continue;
                    var raw = originals.get(node);
                    if (!raw) continue;
                    var cached = cache.get(raw);
                    if (cached !== undefined) {
                      node.nodeValue = cached;
                      continue;
                    }
                    items.push({ id: id, text: raw });
                  }
                  return JSON.stringify(items);
                },
                applyBatch: function(pairs) {
                  var applied = 0;
                  for (var i = 0; i < pairs.length; i++) {
                    var item = pairs[i];
                    var node = nodeById.get(item.id);
                    if (!node) continue;
                    var raw = originals.get(node);
                    if (raw !== undefined) cache.set(raw, item.text);
                    node.nodeValue = item.text;
                    applied++;
                  }
                  if (document.documentElement && agent.targetLang) {
                    document.documentElement.setAttribute("lang", agent.targetLang);
                  }
                  return applied;
                },
                pendingCount: function() {
                  return queue.length;
                },
                restore: function() {
                  active = false;
                  if (mutationTimer) { clearTimeout(mutationTimer); mutationTimer = null; }
                  if (observer) { observer.disconnect(); observer = null; }
                  if (intersectionObserver) { intersectionObserver.disconnect(); intersectionObserver = null; }
                  originals.forEach(function(raw, node) {
                    if (node && node.parentNode) {
                      node.nodeValue = raw;
                    }
                  });
                  if (document.documentElement) {
                    if (origLang) {
                      document.documentElement.setAttribute("lang", origLang);
                    } else {
                      document.documentElement.removeAttribute("lang");
                    }
                  }
                  queue = [];
                  queuedSet.clear();
                  return true;
                }
              };
              try {
                Object.defineProperty(window, AGENT_KEY, {
                  value: agent,
                  configurable: true,
                  enumerable: false,
                  writable: false
                });
              } catch (e) {
                window[AGENT_KEY] = agent;
              }
              return agent.scan();
            })();
        """.trimIndent()
    }

    private const val AGENT_LOOKUP =
        "var k=(typeof Symbol==='function'&&Symbol.for)?Symbol.for('navai.tx.agent'):'navaiTxAgent';var a=window[k];"

    fun buildNextBatchScript(limit: Int = TranslatePolicy.MAX_BATCH_NODES): String =
        "(function(){${AGENT_LOOKUP}return a ? a.nextBatch($limit) : '[]';})();"

    fun buildApplyBatchScript(pairs: List<Pair<Int, String>>): String {
        val arr = JSONArray()
        pairs.forEach { (id, translated) ->
            arr.put(JSONObject().put("id", id).put("text", translated))
        }
        return "(function(){${AGENT_LOOKUP}return a ? a.applyBatch($arr) : 0;})();"
    }

    fun buildPendingCountScript(): String =
        "(function(){${AGENT_LOOKUP}return a ? a.pendingCount() : -1;})();"

    fun buildRestoreScript(): String =
        "(function(){${AGENT_LOOKUP}return a ? a.restore() : false;})();"
}
