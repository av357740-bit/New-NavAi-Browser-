(function () {
  "use strict";

  function findElement(selector) {
    if (typeof selector !== "string" || !selector.trim()) return null;
    try {
      return document.querySelector(selector);
    } catch (_) {
      return null;
    }
  }

  function clickElement(payload) {
    var el = findElement(payload && payload.selector);
    if (!el) return { ok: false, error: "element_not_found" };
    if (globalThis.__navaiFormGuard && globalThis.__navaiFormGuard.isElementSensitive(el)) {
      return { ok: false, error: "sensitive_element_requires_human" };
    }
    el.scrollIntoView({ behavior: "instant", block: "center" });
    el.click();
    return { ok: true, result: { clicked: true } };
  }

  function fillInput(payload) {
    var el = findElement(payload && payload.selector);
    if (!el) return { ok: false, error: "element_not_found" };
    if (globalThis.__navaiFormGuard && globalThis.__navaiFormGuard.isElementSensitive(el)) {
      return { ok: false, error: "sensitive_element_requires_human" };
    }
    var value = payload && payload.value != null ? String(payload.value) : "";
    el.focus();
    el.value = value;
    el.dispatchEvent(new Event("input", { bubbles: true }));
    el.dispatchEvent(new Event("change", { bubbles: true }));
    return { ok: true, result: { filled: true, length: value.length } };
  }

  function scrollPage(payload) {
    var dy = payload && typeof payload.deltaY === "number" ? payload.deltaY : 480;
    var dx = payload && typeof payload.deltaX === "number" ? payload.deltaX : 0;
    scrollBy(dx, dy);
    return { ok: true, result: { scrollX: scrollX, scrollY: scrollY } };
  }

  globalThis.__navaiDomActions = {
    clickElement: clickElement,
    fillInput: fillInput,
    scrollPage: scrollPage
  };
})();
