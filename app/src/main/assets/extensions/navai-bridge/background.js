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
  var AD_PATH_MARKERS = [
    "/pagead/",
    "/ads/ga-audiences",
    "/adservice.",
    "/doubleclick/",
    "/googlesyndication/",
    "/prebid"
  ];
  var TRACKER_MARKERS = [
    "google-analytics.com",
    "scorecardresearch.com",
    "quantserve.com",
    "mc.yandex.ru",
    "top-fwz1.mail.ru",
    "moatads.com"
  ];
  var port = null;

  var adblockEnabled = true;
  var adblockAdsEnabled = true;
  var adblockTrackersEnabled = true;
  var adblockGlobalHosts = Object.create(null);
  var adblockThirdPartyHosts = Object.create(null);
  var adblockAllowlist = Object.create(null);
  var pendingBlockedAds = 0;
  var pendingBlockedTrackers = 0;
  var blockedFlushTimer = null;

  function extractHost(rawUrl) {
    if (typeof rawUrl !== "string" || !rawUrl) return "";
    var lower = rawUrl.toLowerCase();
    var match = lower.match(/^https?:\/\/([^/?#:]+)/);
    return match ? match[1] : "";
  }

  function isChallengeUrl(rawUrl) {
    if (typeof rawUrl !== "string" || !rawUrl) return false;
    var lower = rawUrl.toLowerCase();
    if (lower.indexOf("/cdn-cgi/challenge-platform") !== -1) return true;
    if (lower.indexOf("/sorry/") !== -1 && lower.indexOf("google.") !== -1) return true;
    var host = extractHost(lower);
    if (!host) return false;
    for (var i = 0; i < CHALLENGE_HOSTS.length; i++) {
      var suffix = CHALLENGE_HOSTS[i];
      if (host === suffix || host.endsWith("." + suffix)) return true;
    }
    return false;
  }

  function matchesHostMap(host, hostMap) {
    if (!host) return "";
    var cur = host;
    while (cur) {
      if (hostMap[cur] === 1) return cur;
      var dot = cur.indexOf(".");
      if (dot === -1) break;
      cur = cur.slice(dot + 1);
    }
    return "";
  }

  function isSameRegistrableSite(hostA, hostB) {
    if (!hostA || !hostB) return false;
    if (hostA === hostB) return true;
    var aParts = hostA.split(".");
    var bParts = hostB.split(".");
    if (aParts.length < 2 || bParts.length < 2) return false;
    return aParts[aParts.length - 1] === bParts[bParts.length - 1] &&
      aParts[aParts.length - 2] === bParts[bParts.length - 2];
  }

  function isTrackerHost(host) {
    for (var i = 0; i < TRACKER_MARKERS.length; i++) {
      var t = TRACKER_MARKERS[i];
      if (host === t || host.endsWith("." + t)) return true;
    }
    return false;
  }

  function scheduleBlockedFlush() {
    if (blockedFlushTimer !== null) return;
    blockedFlushTimer = setTimeout(function () {
      blockedFlushTimer = null;
      if (pendingBlockedAds > 0) {
        safePost({ type: "adblock_blocked", count: pendingBlockedAds, isTracker: false });
        pendingBlockedAds = 0;
      }
      if (pendingBlockedTrackers > 0) {
        safePost({ type: "adblock_blocked", count: pendingBlockedTrackers, isTracker: true });
        pendingBlockedTrackers = 0;
      }
    }, 500);
  }

  function addHostsToMap(target, list) {
    if (!list || !list.length) return;
    for (var i = 0; i < list.length; i++) {
      var h = list[i];
      if (typeof h === "string" && h) target[h.toLowerCase()] = 1;
    }
  }

  function handleAdblockControl(msg) {
    if (msg.type === "adblock_config") {
      adblockEnabled = msg.enabled === true;
      adblockAdsEnabled = msg.adsEnabled !== false;
      adblockTrackersEnabled = msg.trackersEnabled !== false;
      adblockAllowlist = Object.create(null);
      addHostsToMap(adblockAllowlist, msg.allowlist);
      if (msg.defaultHosts && msg.defaultHosts.length) {
        addHostsToMap(adblockGlobalHosts, msg.defaultHosts);
      }
      return true;
    }
    if (msg.type === "adblock_rules_chunk") {
      if (msg.reset === true) {
        adblockGlobalHosts = Object.create(null);
        adblockThirdPartyHosts = Object.create(null);
      }
      addHostsToMap(adblockGlobalHosts, msg.globalHosts);
      addHostsToMap(adblockThirdPartyHosts, msg.thirdPartyHosts);
      return true;
    }
    return false;
  }

  function shouldBlockRequest(details) {
    if (!adblockEnabled || (!adblockAdsEnabled && !adblockTrackersEnabled)) return false;
    if (!details || details.type === "main_frame") return false;
    var reqUrl = details.url || "";
    if (!/^https?:\/\//i.test(reqUrl)) return false;
    var docUrl = details.documentUrl || details.originUrl || "";
    if (isChallengeUrl(reqUrl) || isChallengeUrl(docUrl)) return false;
    var docHost = extractHost(docUrl);
    if (docHost && matchesHostMap(docHost, adblockAllowlist)) return false;
    var reqHost = extractHost(reqUrl);
    if (!reqHost) return false;
    if (docHost && matchesHostMap(reqHost, adblockAllowlist)) return false;

    var sameSite = docHost ? isSameRegistrableSite(docHost, reqHost) : false;
    var tracker = isTrackerHost(reqHost);
    if (tracker && !adblockTrackersEnabled) return false;
    if (!tracker && !adblockAdsEnabled) return false;

    var globalHit = matchesHostMap(reqHost, adblockGlobalHosts);
    if (globalHit) {
      var onBlockedSite = docHost === globalHit || (docHost && docHost.endsWith("." + globalHit));
      if (!onBlockedSite && !(sameSite && tracker)) {
        if (tracker) pendingBlockedTrackers++; else pendingBlockedAds++;
        scheduleBlockedFlush();
        return true;
      }
    }
    if (!sameSite) {
      var thirdPartyHit = matchesHostMap(reqHost, adblockThirdPartyHosts);
      if (thirdPartyHit) {
        if (tracker) pendingBlockedTrackers++; else pendingBlockedAds++;
        scheduleBlockedFlush();
        return true;
      }
    }
    if (adblockAdsEnabled && !sameSite) {
      var lowerUrl = reqUrl.toLowerCase();
      for (var i = 0; i < AD_PATH_MARKERS.length; i++) {
        if (lowerUrl.indexOf(AD_PATH_MARKERS[i]) !== -1) {
          pendingBlockedAds++;
          scheduleBlockedFlush();
          return true;
        }
      }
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
    if (active && active.length > 0) return active[0];
    var anyActive = await browser.tabs.query({ active: true });
    if (anyActive && anyActive.length > 0) return anyActive[0];
    var all = await browser.tabs.query({});
    return all && all.length > 0 ? all[0] : null;
  }

  async function handleCommand(msg) {
    if (msg && handleAdblockControl(msg)) return;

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
      if (action === "set_zoom" && typeof payload.expectedHost === "string" && payload.expectedHost) {
        var tabHost = extractHost(tab.url || "");
        if (tabHost && !isSameRegistrableSite(tabHost, payload.expectedHost.toLowerCase())) {
          safePost({ id: id, ok: false, error: "tab_host_mismatch" });
          return;
        }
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

  function installWebRequestBlocker() {
    if (typeof browser === "undefined" || !browser.webRequest || !browser.webRequest.onBeforeRequest) {
      return;
    }
    try {
      browser.webRequest.onBeforeRequest.addListener(
        function (details) {
          if (shouldBlockRequest(details)) {
            return { cancel: true };
          }
          return {};
        },
        { urls: ["http://*/*", "https://*/*"] },
        ["blocking"]
      );
    } catch (_) {
      // Ignore if host runtime refuses blocking listener.
    }
  }

  var reconnectTimer = null;

  function scheduleReconnect(delayMs) {
    if (reconnectTimer !== null) return;
    reconnectTimer = setTimeout(function () {
      reconnectTimer = null;
      connect();
    }, delayMs);
  }

  function connect() {
    if (port) return;
    try {
      port = browser.runtime.connectNative(NATIVE_APP);
    } catch (_) {
      port = null;
      scheduleReconnect(1000);
      return;
    }
    if (!port) {
      scheduleReconnect(1000);
      return;
    }
    port.onMessage.addListener(function (message) {
      handleCommand(message);
    });
    port.onDisconnect.addListener(function () {
      port = null;
      scheduleReconnect(1000);
    });
  }

  installWebRequestBlocker();
  if (typeof browser !== "undefined" && browser.runtime && browser.runtime.connectNative) {
    connect();
  }
})();
