(function () {
  "use strict";

  var SENSITIVE_AUTOCOMPLETE = [
    "cc-number",
    "cc-csc",
    "cc-exp",
    "one-time-code",
    "current-password",
    "new-password"
  ];
  var PAYMENT_KEYWORDS = /(card\s*number|cvv|cvc|expiry|billing|pay\s*now|checkout|upi|otp)/i;

  function inspectFormSafety() {
    var hasPassword = document.querySelector('input[type="password"]') !== null;
    var hasCaptchaFrame = document.querySelector(
      'iframe[src*="recaptcha"], iframe[src*="hcaptcha"], iframe[src*="challenges.cloudflare.com"], iframe[src*="arkoselabs"]'
    ) !== null;
    var hasSensitiveField = false;
    var inputs = document.querySelectorAll("input, select");
    for (var i = 0; i < inputs.length; i++) {
      var el = inputs[i];
      var ac = (el.getAttribute("autocomplete") || "").toLowerCase();
      if (SENSITIVE_AUTOCOMPLETE.indexOf(ac) !== -1) {
        hasSensitiveField = true;
        break;
      }
      var hint = (el.name || "") + " " + (el.id || "") + " " + (el.getAttribute("aria-label") || "");
      if (PAYMENT_KEYWORDS.test(hint)) {
        hasSensitiveField = true;
        break;
      }
    }
    return {
      requiresHumanPause: hasPassword || hasCaptchaFrame || hasSensitiveField,
      hasPassword: hasPassword,
      hasCaptcha: hasCaptchaFrame,
      hasSensitiveField: hasSensitiveField
    };
  }

  function isElementSensitive(el) {
    if (!el) return false;
    var tag = (el.tagName || "").toLowerCase();
    if (tag === "input") {
      var type = (el.getAttribute("type") || "").toLowerCase();
      if (type === "password") return true;
      var ac = (el.getAttribute("autocomplete") || "").toLowerCase();
      if (SENSITIVE_AUTOCOMPLETE.indexOf(ac) !== -1) return true;
    }
    var label = (el.name || "") + " " + (el.id || "") + " " + (el.getAttribute("aria-label") || "");
    return PAYMENT_KEYWORDS.test(label);
  }

  // Shared inside content-script isolated scope only (never exposed on page globals).
  globalThis.__navaiFormGuard = {
    inspectFormSafety: inspectFormSafety,
    isElementSensitive: isElementSensitive
  };
})();
