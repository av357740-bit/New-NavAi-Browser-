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
    var vw = innerWidth || 1;
    var vh = innerHeight || 1;
    return rect.width > 0 && rect.height > 0 && rect.bottom > 0 && rect.top < vh && rect.right > 0 && rect.left < vw;
  }

  function buildSelector(el, index) {
    if (el.id) return "#" + el.id;
    var tag = el.tagName ? el.tagName.toLowerCase() : "div";
    var name = el.getAttribute && el.getAttribute("name");
    if (name) return tag + '[name="' + name.replace(/"/g, '\\"') + '"]';
    return tag + ":nth-of-type(" + (index + 1) + ")";
  }

  function getPageSummary(maxTextLength) {
    var limit = typeof maxTextLength === "number" ? Math.max(200, Math.min(maxTextLength, 20000)) : 8000;
    var bodyText = document.body ? document.body.innerText || "" : "";
    var safety = globalThis.__navaiFormGuard ? globalThis.__navaiFormGuard.inspectFormSafety() : {};
    var elements = queryElements("a,button,input,select,textarea,[role='button'],[role='link']", 80);
    return {
      url: location.href,
      title: document.title || "",
      viewport: { w: innerWidth || 1, h: innerHeight || 1 },
      length: bodyText.length,
      truncated: bodyText.length > limit,
      text: clampText(bodyText, limit),
      elements: elements,
      safety: safety
    };
  }

  function queryElements(selector, limit) {
    var cap = typeof limit === "number" ? Math.max(1, Math.min(limit, 120)) : 40;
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
      var r = el.getBoundingClientRect();
      var type = ((el.getAttribute && el.getAttribute("type")) || "").toLowerCase();
      out.push({
        selector: buildSelector(el, i),
        tag: (el.tagName || "").toLowerCase(),
        type: type,
        label: clampText(el.innerText || el.value || el.placeholder || el.getAttribute("aria-label") || "", 120),
        text: clampText(el.innerText || el.value || el.getAttribute("aria-label") || "", 120),
        manualOnly: type === "password" || type === "file",
        rect: { x: Math.round(r.left), y: Math.round(r.top), w: Math.round(r.width), h: Math.round(r.height) }
      });
    }
    return out;
  }

  function findByText(query, limit) {
    var needle = (query || "").toLowerCase().trim();
    if (!needle) return [];
    var candidates = queryElements("a, button, [role='button'], input[type='submit']", 80);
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
