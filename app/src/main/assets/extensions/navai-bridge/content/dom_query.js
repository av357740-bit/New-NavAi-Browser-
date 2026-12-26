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

  function collectAcrossRoots(root, selector, cap, out, depth) {
    if (!root || out.length >= cap || depth > 3) return;
    var nodes;
    try {
      nodes = root.querySelectorAll(selector);
    } catch (_) {
      nodes = [];
    }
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
        inShadow: depth > 0,
        rect: { x: Math.round(r.left), y: Math.round(r.top), w: Math.round(r.width), h: Math.round(r.height) }
      });
    }
    if (out.length >= cap || !root.querySelectorAll) return;
    var all;
    try {
      all = root.querySelectorAll("*");
    } catch (_) {
      return;
    }
    for (var j = 0; j < all.length && out.length < cap; j++) {
      var node = all[j];
      if (node.shadowRoot) {
        collectAcrossRoots(node.shadowRoot, selector, cap, out, depth + 1);
      } else if (node.tagName && node.tagName.toLowerCase() === "iframe") {
        try {
          if (node.contentDocument) {
            collectAcrossRoots(node.contentDocument, selector, cap, out, depth + 1);
          }
        } catch (_) {
          // Cross-origin iframe safely skipped.
        }
      }
    }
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
    var sel = selector || "a, button, input, select, textarea";
    var out = [];
    collectAcrossRoots(document, sel, cap, out, 0);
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

  function extractTable(selector, index, maxRows) {
    var sel = typeof selector === "string" && selector.trim() ? selector : "table";
    var idx = typeof index === "number" && index >= 0 ? Math.floor(index) : 0;
    var rowCap = typeof maxRows === "number" ? Math.max(1, Math.min(Math.floor(maxRows), 200)) : 200;
    var tables;
    try {
      tables = document.querySelectorAll(sel);
    } catch (_) {
      return { ok: false, error: "invalid_selector" };
    }
    var table = tables[idx];
    if (!table) {
      return { ok: false, error: "selector_not_found", tablesFound: tables.length };
    }
    var headers = [];
    var ths = table.querySelectorAll("thead th, tr:first-child th");
    for (var i = 0; i < ths.length; i++) {
      headers.push(clampText(ths[i].innerText || ths[i].textContent || "", 120));
    }
    var rows = [];
    var trs = table.querySelectorAll("tbody tr, tr");
    for (var r = 0; r < trs.length && rows.length < rowCap; r++) {
      var tds = trs[r].querySelectorAll("td");
      if (!tds.length) continue;
      var row = [];
      for (var c = 0; c < tds.length; c++) {
        row.push(clampText(tds[c].innerText || tds[c].textContent || "", 200));
      }
      rows.push(row);
    }
    return { ok: true, result: { headers: headers, rows: rows, rowCount: rows.length, tablesFound: tables.length } };
  }

  function extractCards(queryHint, maxCards) {
    var cap = typeof maxCards === "number" ? Math.max(1, Math.min(Math.floor(maxCards), 60)) : 40;
    var hint = typeof queryHint === "string" ? queryHint.toLowerCase().trim() : "";
    var seen = Object.create(null);
    var cards = [];
    function pushCard(el) {
      if (!el || cards.length >= cap) return;
      var txt = clampText(el.innerText || el.textContent || "", 320);
      if (txt.length < 10) return;
      if (hint && txt.toLowerCase().indexOf(hint) === -1) return;
      var key = txt.slice(0, 80);
      if (seen[key]) return;
      seen[key] = true;
      var a = el.querySelector ? el.querySelector("a[href]") : null;
      var img = el.querySelector ? el.querySelector("img[src]") : null;
      var hd = el.querySelector ? el.querySelector("h1,h2,h3,h4") : null;
      var firstLine = (el.innerText || txt).split("\n")[0] || "";
      var title = clampText((hd && (hd.innerText || hd.textContent)) || firstLine, 120);
      cards.push({ title: title, text: txt, link: a ? a.href : null, image: img ? img.src : null });
    }
    var els;
    try {
      els = document.querySelectorAll("article,[class*='card'],div[class*='item'],li");
    } catch (_) {
      els = [];
    }
    for (var i = 0; i < els.length && cards.length < cap; i++) {
      pushCard(els[i]);
    }
    if (cards.length === 0) {
      var parents = document.querySelectorAll("main,section,div,ul,ol");
      for (var p = 0; p < parents.length && cards.length < cap; p++) {
        var children = parents[p].children;
        if (!children || children.length < 3) continue;
        var buckets = Object.create(null);
        for (var c = 0; c < children.length; c++) {
          var ch = children[c];
          var cls = typeof ch.className === "string" ? ch.className.trim().split(/\s+/).slice(0, 2).join(".") : "";
          var sig = (ch.tagName || "") + "|" + cls;
          if (!buckets[sig]) buckets[sig] = [];
          buckets[sig].push(ch);
        }
        for (var k in buckets) {
          if (buckets[k].length >= 3) {
            for (var b = 0; b < buckets[k].length && cards.length < cap; b++) {
              pushCard(buckets[k][b]);
            }
          }
        }
      }
    }
    return { ok: true, result: { cards: cards, count: cards.length } };
  }

  function extractLinksAndMedia(filterText, maxItems) {
    var cap = typeof maxItems === "number" ? Math.max(1, Math.min(Math.floor(maxItems), 150)) : 100;
    var filter = typeof filterText === "string" ? filterText.toLowerCase().trim() : "";
    var links = [];
    var images = [];
    var media = [];
    var as = document.querySelectorAll("a[href]");
    for (var i = 0; i < as.length && links.length < cap; i++) {
      var a = as[i];
      var text = clampText(a.innerText || a.textContent || "", 80);
      var href = a.href || "";
      if (filter && text.toLowerCase().indexOf(filter) === -1 && href.toLowerCase().indexOf(filter) === -1) continue;
      links.push({ text: text, href: href });
    }
    var imgs = document.querySelectorAll("img[src]");
    for (var j = 0; j < imgs.length && images.length < cap; j++) {
      var im = imgs[j];
      var alt = im.alt || "";
      if (filter && alt.toLowerCase().indexOf(filter) === -1 && (im.src || "").toLowerCase().indexOf(filter) === -1) continue;
      images.push({ src: im.src, alt: alt, quality: (im.naturalWidth || 0) + "x" + (im.naturalHeight || 0) });
    }
    var ms = document.querySelectorAll("video,audio");
    for (var m = 0; m < ms.length && media.length < 40; m++) {
      var el = ms[m];
      media.push({
        tag: (el.tagName || "").toLowerCase(),
        src: el.currentSrc || el.src || "",
        quality: el.videoWidth ? (el.videoWidth + "x" + el.videoHeight) : "audio",
        duration: isFinite(el.duration) ? Math.round(el.duration) : null
      });
    }
    return { ok: true, result: { links: links, images: images, media: media } };
  }

  globalThis.__navaiDomQuery = {
    getPageSummary: getPageSummary,
    queryElements: queryElements,
    findByText: findByText,
    extractTable: extractTable,
    extractCards: extractCards,
    extractLinksAndMedia: extractLinksAndMedia
  };
})();
