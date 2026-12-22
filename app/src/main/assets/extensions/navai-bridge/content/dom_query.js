(function () {
  "use strict";

  function clampText(raw, maxLen) {
    if (typeof raw !== "string") return "";
    var normalized = raw.replace(/\s+/g, " ").trim();
    return normalized.length > maxLen ? normalized.slice(0, maxLen) : normalized;
  }

  function isVisible(el) {
    if (!el || !el.getBoundingClientRect) return false;
    var rect = el.getBoundingClientRect();
    return rect.width > 0 && rect.height > 0;
  }

  function buildSelector(el, index) {
    if (el.id) return "#" + el.id;
    var tag = el.tagName ? el.tagName.toLowerCase() : "div";
    var name = el.getAttribute && el.getAttribute("name");
    if (name) return tag + '[name="' + name.replace(/"/g, '\\"') + '"]';
    return tag + ":nth-of-type(" + (index + 1) + ")";
  }

  function getPageSummary(maxTextLength) {
    var limit = typeof maxTextLength === "number" ? Math.max(200, Math.min(maxTextLength, 12000)) : 4000;
    var bodyText = document.body ? document.body.innerText || "" : "";
    var safety = globalThis.__navaiFormGuard ? globalThis.__navaiFormGuard.inspectFormSafety() : {};
    return {
      url: location.href,
      title: document.title || "",
      text: clampText(bodyText, limit),
      safety: safety
    };
  }

  function queryElements(selector, limit) {
    var cap = typeof limit === "number" ? Math.max(1, Math.min(limit, 50)) : 20;
    var nodes;
    try {
      nodes = document.querySelectorAll(selector || "a, button, input, select, textarea");
    } catch (_) {
      return [];
    }
    var out = [];
    for (var i = 0; i < nodes.length && out.length < cap; i++) {
      var el = nodes[i];
      if (!isVisible(el)) continue;
      out.push({
        selector: buildSelector(el, i),
        tag: (el.tagName || "").toLowerCase(),
        type: (el.getAttribute && el.getAttribute("type")) || "",
        text: clampText(el.innerText || el.value || el.getAttribute("aria-label") || "", 120)
      });
    }
    return out;
  }

  function findByText(query, limit) {
    var needle = (query || "").toLowerCase().trim();
    if (!needle) return [];
    var candidates = queryElements("a, button, [role='button'], input[type='submit']", 50);
    var cap = typeof limit === "number" ? Math.max(1, Math.min(limit, 20)) : 10;
    var matches = [];
    for (var i = 0; i < candidates.length && matches.length < cap; i++) {
      if (candidates[i].text.toLowerCase().indexOf(needle) !== -1) {
        matches.push(candidates[i]);
      }
    }
    return matches;
  }

  globalThis.__navaiDomQuery = {
    getPageSummary: getPageSummary,
    queryElements: queryElements,
    findByText: findByText
  };
})();
