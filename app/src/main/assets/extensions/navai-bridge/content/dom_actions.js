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

  function resolveTarget(payload) {
    if (!payload) return null;
    if (payload.selector) {
      var bySel = findElement(payload.selector);
      if (bySel) return bySel;
    }
    if (payload.navaiId) {
      var nid = String(payload.navaiId).trim();
      if (nid) {
        var byNavai = findElement('[data-navai-id="' + nid.replace(/"/g, '\\"') + '"]') ||
          findElement("#" + nid) ||
          findElement(nid);
        if (byNavai) return byNavai;
      }
    }
    if (payload.textMatch) {
      var needle = String(payload.textMatch).toLowerCase().trim();
      if (needle) {
        var els = document.querySelectorAll('a,button,input,select,textarea,[role="button"],[role="link"],label');
        for (var i = 0; i < els.length; i++) {
          var el = els[i];
          var txt = (el.innerText || el.value || el.placeholder || el.getAttribute("aria-label") || "").toLowerCase();
          if (txt.indexOf(needle) !== -1) return el;
        }
      }
    }
    return null;
  }

  function rectInfo(el) {
    var r = el.getBoundingClientRect();
    var vw = Math.max(innerWidth || 1, 1);
    var vh = Math.max(innerHeight || 1, 1);
    return {
      cx: Math.max(0, Math.min(1, (r.left + r.width / 2) / vw)),
      cy: Math.max(0, Math.min(1, (r.top + r.height / 2) / vh)),
      l: Math.max(0, Math.min(1, r.left / vw)),
      t: Math.max(0, Math.min(1, r.top / vh)),
      w: Math.max(0, Math.min(1, r.width / vw)),
      h: Math.max(0, Math.min(1, r.height / vh)),
      vis: r.width > 0 && r.height > 0 && r.bottom > 0 && r.top < vh && r.right > 0 && r.left < vw
    };
  }

  function nowMs() {
    return (typeof performance !== "undefined" && performance.now) ? performance.now() : Date.now();
  }

  function animateScrollTo(endY, durationMs) {
    var startY = pageYOffset || document.documentElement.scrollTop || 0;
    var maxY = Math.max(0, (document.documentElement.scrollHeight || document.body.scrollHeight || 0) - (innerHeight || 0));
    var targetY = Math.max(0, Math.min(endY, maxY));
    var dist = targetY - startY;
    var dur = typeof durationMs === "number" ? Math.max(180, Math.min(durationMs, 1600)) : 580;
    if (Math.abs(dist) < 2) {
      scrollTo(0, targetY);
      return Math.round(targetY);
    }
    var t0 = nowMs();
    function step(now) {
      var cur = (now !== undefined) ? now : nowMs();
      var p = Math.min(1, Math.max(0, (cur - t0) / dur));
      var e = p < 0.5 ? 4 * p * p * p : 1 - Math.pow(-2 * p + 2, 3) / 2;
      scrollTo(0, startY + dist * e);
      if (p < 1) requestAnimationFrame(step);
    }
    if (typeof requestAnimationFrame === "function") requestAnimationFrame(step);
    else scrollTo(0, targetY);
    return Math.round(targetY);
  }

  function clickElement(payload) {
    var el = resolveTarget(payload);
    if (!el) return { ok: false, error: "element_not_found" };
    if (globalThis.__navaiFormGuard && globalThis.__navaiFormGuard.isElementSensitive(el)) {
      return { ok: false, error: "sensitive_element_requires_human" };
    }
    var r = el.getBoundingClientRect();
    var startY = pageYOffset || document.documentElement.scrollTop || 0;
    var targetY = startY + r.top - ((innerHeight || 0) * 0.42);
    animateScrollTo(targetY, payload && payload.durationMs ? payload.durationMs : 280);
    var target = rectInfo(el);
    el.click();
    return { ok: true, result: { clicked: true, target: target } };
  }

  function fillInput(payload) {
    var el = resolveTarget(payload);
    if (!el) return { ok: false, error: "element_not_found" };
    if (globalThis.__navaiFormGuard && globalThis.__navaiFormGuard.isElementSensitive(el)) {
      return { ok: false, error: "sensitive_element_requires_human" };
    }
    var value = payload && payload.value != null ? String(payload.value) : "";
    el.focus();
    var proto = Object.getPrototypeOf(el);
    var desc = Object.getOwnPropertyDescriptor(proto, "value") ||
      Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value") ||
      Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, "value");
    if (desc && desc.set) desc.set.call(el, value);
    else el.value = value;
    el.dispatchEvent(new Event("input", { bubbles: true }));
    el.dispatchEvent(new Event("change", { bubbles: true }));
    return { ok: true, result: { filled: true, length: value.length, target: rectInfo(el) } };
  }

  function scrollPage(payload) {
    var startY = pageYOffset || document.documentElement.scrollTop || 0;
    var to = payload && typeof payload.to === "string" ? payload.to.toLowerCase() : "";
    var dy = payload && typeof payload.deltaY === "number" ? payload.deltaY : 480;
    var dur = payload && typeof payload.durationMs === "number" ? payload.durationMs : 580;
    if (payload && (payload.selector || payload.navaiId || payload.textMatch)) {
      var el = resolveTarget(payload);
      if (!el) return { ok: false, error: "element_not_found" };
      var r = el.getBoundingClientRect();
      var elEndY = Math.max(0, startY + r.top - ((innerHeight || 0) * 0.42));
      var scrolledTo = animateScrollTo(elEndY, dur);
      return { ok: true, result: { found: true, scrollY: scrolledTo, dir: elEndY < startY ? "up" : "down", target: rectInfo(el) } };
    }
    var endY = to === "top" ? 0
      : (to === "bottom" ? (document.documentElement.scrollHeight || document.body.scrollHeight || 0) : (startY + dy));
    var targetY = animateScrollTo(endY, dur);
    return { ok: true, result: { scrollX: scrollX || 0, scrollY: targetY } };
  }

  function setZoom(payload) {
    var raw = payload && typeof payload.percent === "number" ? payload.percent : 100;
    var pct = Math.max(50, Math.min(200, Math.round(raw)));
    if (document.documentElement && document.documentElement.style) {
      document.documentElement.style.zoom = pct === 100 ? "" : String(pct / 100);
    }
    return { ok: true, result: { percent: pct, applied: true } };
  }

  globalThis.__navaiDomActions = {
    clickElement: clickElement,
    fillInput: fillInput,
    scrollPage: scrollPage,
    setZoom: setZoom
  };
})();
