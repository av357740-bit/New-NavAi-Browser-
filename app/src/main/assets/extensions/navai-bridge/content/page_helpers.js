(function () {
  "use strict";

  function isChallengePath() {
    var path = (location.pathname || "").toLowerCase();
    return path.indexOf("/cdn-cgi/challenge-platform") !== -1 || path.indexOf("/recaptcha/") !== -1;
  }

  function dispatch(action, payload) {
    if (isChallengePath()) {
      return { ok: false, error: "challenge_page_blocked" };
    }
    var query = globalThis.__navaiDomQuery;
    var actions = globalThis.__navaiDomActions;
    var guard = globalThis.__navaiFormGuard;

    switch (action) {
      case "ping":
        return { ok: true, result: { pong: true, platform: payload.platform || "shared" } };
      case "page_summary":
        return { ok: true, result: query.getPageSummary(payload.maxTextLength) };
      case "query_elements":
        return { ok: true, result: query.queryElements(payload.selector, payload.limit) };
      case "find_by_text":
        return { ok: true, result: query.findByText(payload.query, payload.limit) };
      case "form_safety":
        return { ok: true, result: guard.inspectFormSafety() };
      case "click":
        return actions.clickElement(payload);
      case "fill":
        return actions.fillInput(payload);
      case "scroll":
        return actions.scrollPage(payload);
      case "set_zoom":
        return actions.setZoom(payload);
      case "extract_table":
        return query.extractTable(payload.selector, payload.index, payload.maxRows);
      case "extract_cards":
        return query.extractCards(payload.queryHint || payload.selector, payload.maxCards);
      case "extract_links_and_media":
        return query.extractLinksAndMedia(payload.filterText, payload.maxItems);
      case "fill_form":
        return actions.fillForm(payload);
      case "select_option":
        return actions.selectOption(payload);
      case "set_value":
        return actions.setValue(payload);
      case "press_key":
        return actions.pressKey(payload);
      case "control_media":
        return actions.controlMedia(payload);
      case "check_condition":
        return query.checkCondition(payload);
      case "read_pdf_or_canvas":
        return query.readPdfOrCanvas(payload.maxChars);
      default:
        return { ok: false, error: "unknown_action:" + action };
    }
  }

  if (typeof browser !== "undefined" && browser.runtime && browser.runtime.onMessage) {
    browser.runtime.onMessage.addListener(function (message) {
      if (!message || message.navaiBridge !== true) return undefined;
      try {
        return Promise.resolve(dispatch(String(message.action || ""), message.payload || {}));
      } catch (err) {
        return Promise.resolve({
          ok: false,
          error: err && err.message ? String(err.message) : "dispatch_error"
        });
      }
    });
  }
})();
