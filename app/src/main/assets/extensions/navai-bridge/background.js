(function () {
  "use strict";

  var NATIVE_APP = "navai_ai";
  var COMMAND_TIMEOUT_MS = 12000;
  var CHALLENGE_HOSTS = [
    "challenges.cloudflare.com",
    "cloudflarecaptcha.com",
    "hcaptcha.com",
    "recaptcha.net",
    "arkoselabs.com",
    "arkose.com"
  ];
  var port = null;

  function isChallengeUrl(rawUrl) {
    if (typeof rawUrl !== "string" || !rawUrl) return false;
    var lower = rawUrl.toLowerCase();
    if (lower.indexOf("/cdn-cgi/challenge-platform") !== -1) return true;
    var match = lower.match(/^https?:\/\/([^/?#:]+)/);
    if (!match) return false;
    var host = match[1];
    for (var i = 0; i < CHALLENGE_HOSTS.length; i++) {
      var suffix = CHALLENGE_HOSTS[i];
      if (host === suffix || host.endsWith("." + suffix)) return true;
    }
    return false;
  }

  function safePost(message) {
    if (!port) return;
    try {
      port.postMessage(message);
    } catch (_) {
      port = null;
    }
  }

  function withTimeout(promise, ms) {
    return new Promise(function (resolve, reject) {
      var settled = false;
      var timer = setTimeout(function () {
        if (!settled) {
          settled = true;
          reject(new Error("timeout"));
        }
      }, ms);
      promise.then(
        function (value) {
          if (!settled) {
            settled = true;
            clearTimeout(timer);
            resolve(value);
          }
        },
        function (err) {
          if (!settled) {
            settled = true;
            clearTimeout(timer);
            reject(err);
          }
        }
      );
    });
  }

  async function resolveTargetTab(tabId) {
    if (typeof tabId === "number") {
      return browser.tabs.get(tabId);
    }
    var active = await browser.tabs.query({ active: true, currentWindow: true });
    return active && active.length > 0 ? active[0] : null;
  }

  async function handleCommand(msg) {
    var id = msg && msg.id != null ? String(msg.id) : "";
    var action = msg && typeof msg.action === "string" ? msg.action : "";
    var payload = msg && msg.payload && typeof msg.payload === "object" ? msg.payload : {};

    if (!id || !action) {
      safePost({ id: id, ok: false, error: "invalid_message" });
      return;
    }

    try {
      var tab = await resolveTargetTab(msg.tabId);
      if (!tab || typeof tab.id !== "number") {
        safePost({ id: id, ok: false, error: "tab_not_found" });
        return;
      }
      if (isChallengeUrl(tab.url)) {
        safePost({ id: id, ok: false, error: "challenge_page_blocked" });
        return;
      }

      var response = await withTimeout(
        browser.tabs.sendMessage(tab.id, {
          navaiBridge: true,
          action: action,
          payload: payload
        }),
        COMMAND_TIMEOUT_MS
      );
      if (response && response.ok === true) {
        safePost({ id: id, ok: true, result: response.result });
      } else {
        safePost({
          id: id,
          ok: false,
          error: response && response.error ? String(response.error) : "command_failed"
        });
      }
    } catch (err) {
      safePost({
        id: id,
        ok: false,
        error: err && err.message ? String(err.message) : "bridge_error"
      });
    }
  }

  function connect() {
    try {
      port = browser.runtime.connectNative(NATIVE_APP);
    } catch (_) {
      port = null;
      return;
    }
    port.onMessage.addListener(function (message) {
      handleCommand(message);
    });
    port.onDisconnect.addListener(function () {
      port = null;
      setTimeout(connect, 2000);
    });
  }

  if (typeof browser !== "undefined" && browser.runtime && browser.runtime.connectNative) {
    connect();
  }
})();
