# VERIFY REPORT HINDI — NavAI Browser (Independent QA v4)

**तारीख:** 2026-12-19  
**दायरा:** Android APK केवल (`com.navai.browser`, `namespace = com.jestk.browser`, `versionName = 1.0.0`)  
**बिल्ड वातावरण स्थिति:** `NO_ANDROID_TOOLCHAIN` (`java`, `javac`, `gradle`, `adb` उपलब्ध नहीं हैं)। इसलिए वास्तविक Gradle APK बिल्ड, APK साइज, Android 8/आधुनिक फ़ोन पर इंस्टॉल और लाइव Cloudflare ब्रिज (`https://navai-browser.av357740.workers.dev`) पर 32 टूल के रनटाइम टेस्ट **`NOT RUN — NO_ANDROID_TOOLCHAIN`** हैं। किसी भी बिना-चलाए टेस्ट को `PASS` मार्क नहीं किया गया है।

---

## 1. इस स्वतंत्र QA राउंड में पकड़ी और ठीक की गईं 5 असली कमियाँ

1. **अज्ञात टूल एरर कोड (`AiToolExecutor.kt`, `AiSystemAndPlanTools.kt`):**  
   पहले अज्ञात टूल पर `"not_supported"` लौट रहा था। Verify Gate 2 के अनुसार इसे **`"unsupported_tool"`** में बदला गया (जबकि `read-pdf-or-canvas` के लिए `"not_supported"` सुरक्षित रखा गया)।
2. **मिड-टूल Pause होने पर timeout बग (`AiToolExecutor.kt`):**  
   पहले `spec.handler` सीधे wall-clock `withTimeout(15s–45s)` में चल रहा था; इसलिए किसी चलते टूल (`wait-for-condition`, `execute-step-plan`) के दौरान 60 सेकंड Pause करने पर फ़्रेम fail होकर `timeout_<tool>` भेज देता। अब **`runWithPauseAwareTimeout(toolName, spec.timeoutMs)`** जोड़ा गया — pause रहने के दौरान active timer पूरी तरह फ्रीज़ रहता है (केवल `MAX_PAUSE_HOLD_MS = 600_000ms` सुरक्षा सीमा लागू) और active timeout होने पर सटीक `"timeout_$toolName"` कोड लौटता है। साथ ही अप्रयुक्त `TimeoutCancellationException` import भी हटाया गया।
3. **Android 8 WebView JS क्रैश (`AiReadAndExtractTools.kt`):**  
   `extractCards` की JS स्क्रिप्ट में ES2020 optional chaining (`?.`) थी जो Android 8 (`Chrome < 80`) WebView पर `SyntaxError` फेंकती। इसे ES5-safe `var hd=el.querySelector('h1,h2,h3,h4'); ... (hd&&hd.innerText)` से बदला गया।
4. **डबल `loadUrl` व `openTab` सुरक्षा कमी (`AiNavAndTabTools.kt`):**  
   - `openUrl` में `BrowserUiEvent.LoadUrl(url)` और `wv.loadUrl(url)` दोनों एक साथ चल रहे थे (दो रेसिंग लोड), और incognito जाँच `activeTab()` से हो रही थी न कि लक्ष्य `tabId` से। अब लक्ष्य टैब की जाँच होती है और लोड केवल एक बार चलता है।  
   - `openUrl` और `openTab` दोनों में अब केवल `http://`/`https://` URL अनुमति (`javascript:`/`file:` ब्लॉक) और `SensitiveDomainGuard.isSensitive` सुरक्षा जाँच लागू है।
5. **रॉ लाइन काउंट (`AiConnectorStore.kt`):**  
   पहले `wc -l` से `AiConnectorStore.kt` `507` लाइनें थीं। छोटे one-line helpers को साफ कर **सभी AI व UI फ़ाइलें कुल लाइनों में भी ≤ 500** (`FILES_OVER_500_TOTAL_LINES: []`) की गईं।

---

## 2. गेट-वार परिणाम (Gate 1–8)

| गेट | जाँच | परिणाम | प्रमाण |
|---|---|---|---|
| **1. Build Gate** | `bash ./gradlew assembleDebug assembleRelease` | `NOT RUN` | `NO_ANDROID_TOOLCHAIN` — GitHub Actions CI (`build.yml`) पर चलाना आवश्यक |
| **1. Build Gate** | `tools/check_invariants.py` व `tools/file_size_ratchet.py` | `PASS` | `exit 0`; सभी 23 architectural invariants पास; `FILES_OVER_500_TOTAL_LINES: []` |
| **1. Build Gate** | APK साइज व Android 8/फ़ोन इंस्टॉल | `NOT RUN` | `NO_ANDROID_TOOLCHAIN` |
| **1. Build Gate** | कोई नई permission, analytics, paid SDK या लाइसेंस फ़ाइल नहीं | `PASS` | `NO_ANALYTICS_DEPS`, `FORBIDDEN_PRESENT: []`, `AndroidManifest.xml` में कोई नई permission नहीं |
| **2. Root-Cause Gate** | `AiConnectorStore.connectWebSocket` में `onToolMessage` अब no-op नहीं है | `PASS` (कोड) | `AiConnectorStore.kt:405` → `touchActiveLastUsed()` + `AiToolRouter.handle(frame)` |
| **2. Root-Cause Gate** | समान `id` के साथ जवाब व ब्रिज `totalCalls > 0` | `NOT RUN` (लाइव) | कोड में `AiToolExecutor.sendResult`/`sendError` वही `rawId` लौटाता है; लाइव ब्रिज कैप्चर के लिए फ़ोन आवश्यक |
| **2. Root-Cause Gate** | अज्ञात टूल पर `unsupported_tool` | `PASS` (कोड) / `NOT RUN` (लाइव) | `AiToolExecutor.kt:38` व `AiSystemAndPlanTools.kt:131` दोनों `"unsupported_tool"` लौटाते हैं |
| **2. Root-Cause Gate** | एक टूल एरर पर अगला टूल न रुके | `PASS` (कोड) / `NOT RUN` (लाइव) | `inFlight: ConcurrentHashMap` में प्रत्येक टूल अलग coroutine में चलता है |
| **3. All 32 Tools Gate** | सभी 32 टूल रजिस्टर्ड हैं | `PASS` (कोड) | `AiToolRegistry.kt` में `REGISTERED_TOOLS (32)` सत्यापित |
| **3. All 32 Tools Gate** | वास्तविक फ़ोन पर 32 टूल का रनटाइम परीक्षण | `NOT RUN` | `NO_ANDROID_TOOLCHAIN` — नीचे पूरी 32-टूल तालिका देखें |
| **4. Connection Gate** | Ping→Pong, 20s heartbeat, 45s `Stale`, 75s backoff reconnect | `PASS` (कोड) / `NOT RUN` (लाइव) | `AiBridgeClient.kt` में लागू; वास्तविक 60s नेटवर्क कट व 5m बैकग्राउंड टेस्ट फ़ोन पर बाकी |
| **4. Connection Gate** | `get-bridge-health` ईमानदारी | `PASS` (कोड) / `NOT RUN` (लाइव) | 45s चुप्पी पर `isStale = true`, `socketState = "stale"` |
| **5. Revoke Gate** | `DELETE /api/device/connectors/{id}`, token wipe, Keystore SHA-256 hash, ग्रे पंक्ति, isolation, `token_revoked` | `PASS` (कोड) / `NOT RUN` (लाइव) | `AiConnectorStore.revokeConnector`, `AiConnectorPersistence.kt`, `AiDeviceKeyStore.kt`, `SettingsAiConnectorCard.kt` |
| **6. ✨ Menu Gate** | Manual JSON UI और 7 पुरानी स्ट्रिंग्स हटाई गईं | `PASS` (कोड) | `AiFormAssistantSheet.kt`, `values/strings.xml`, `values-ru/strings.xml` |
| **6. ✨ Menu Gate** | केवल connected मॉडल, 3+ पर `Show all (n)`, tap-to-activate, long-press menu, empty state | `PASS` (कोड) / `NOT RUN` (स्क्रीनशॉट) | `AiFormAssistantSheet.kt` में सत्यापित |
| **7. Pause Gate** | ~44dp draggable non-blocking बटन, `"Paused • mm:ss"` पिल, 3s auto-pause | `PASS` (कोड) / `NOT RUN` (फ़ोन) | `AiPauseOverlay.kt`, `AiRunPauseController.kt`, `MainActivity.kt` |
| **7. Pause Gate** | मिड-टूल Pause पर 10+ मिनट तक कोई error/timeout न भेजना | `PASS` (कोड) / `NOT RUN` (लाइव) | इस QA राउंड में `runWithPauseAwareTimeout` से ठीक किया गया |
| **8. Safety & Regression** | कोई auto-submit/OTP/CAPTCHA/file upload/payment नहीं; बैंकिंग/UPI/UIDAI/incognito ब्लॉक; AI default OFF | `PASS` (कोड) | `SensitiveDomainGuard.kt`, `AiNavAndTabTools.kt` (`http/https` + target-tab guard), `KEY_AI_ENABLED` default `false` |
| **8. Safety & Regression** | ब्रांडिंग व ग्लो अखंड | `PASS` (कोड) | `NavAI`, `"A Next Generation AI Automation Browser"`, `"Developed by Pravej Ahmad"`, `"Feedback, privacy"`, `AiConnectedGlow.kt` (`Working`, `4480ms`, `0.5.dp`) |
| **8. Safety & Regression** | `values`/`values-ru` key parity व प्रत्येक फ़ोल्डर में एक ही `strings.xml` | `PASS` | `STRINGS_OK: 606 / 606`, `VALUES_STR_FILES: ['strings.xml']`, `VALUES_RU_STR_FILES: ['strings.xml']` |

---

## 3. सभी 32 टूल की तालिका

| # | टूल नाम | लागू? | कैसे जाँचा गया | परिणाम | त्रुटि / नोट |
|---|---|---|---|---|---|
| 1 | `open-url` | हाँ | स्थिर कोड + सुरक्षा सुधार | `NOT RUN — NO_ANDROID_TOOLCHAIN` | डबल लोड व योजना/इनकॉग्निटो जाँच ठीक |
| 2 | `browser-back-forward` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 3 | `reload-page` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 4 | `list-tabs` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 5 | `open-tab` | हाँ | स्थिर कोड + सुरक्षा सुधार | `NOT RUN — NO_ANDROID_TOOLCHAIN` | `http/https` व `SensitiveDomainGuard` जोड़ा |
| 6 | `switch-tab` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 7 | `close-tab` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 8 | `close-duplicate-tabs` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 9 | `inspect-screen` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 10 | `read-viewport` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 11 | `read-full-page` | हाँ | स्थिर कोड जाँच (30s timeout) | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 12 | `extract-table` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 13 | `extract-cards` | हाँ | स्थिर कोड + ES5 सुधार | `NOT RUN — NO_ANDROID_TOOLCHAIN` | Android 8 `?.` क्रैश ठीक |
| 14 | `extract-links-and-media` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 15 | `read-pdf-or-canvas` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | टेक्स्ट लेयर न होने पर `not_supported` |
| 16 | `get-page-diff` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 17 | `scroll-page` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 18 | `scroll-to-element` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 19 | `click-target` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 20 | `type-text` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 21 | `fill-form-steps` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | कोई auto-submit नहीं |
| 22 | `select-option` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 23 | `set-date-or-slider` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 24 | `press-key` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 25 | `wait-for-condition` | हाँ | स्थिर कोड (45s + pause-aware) | `NOT RUN — NO_ANDROID_TOOLCHAIN` | मिड-रन pause अब timeout नहीं करेगा |
| 26 | `control-media` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | strict action allowlist + finite volume |
| 27 | `find-in-page` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 28 | `get-clock-and-locale` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 29 | `get-bridge-health` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 30 | `request-human-step` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |
| 31 | `execute-step-plan` | हाँ | स्थिर कोड + `unsupported_tool` | `NOT RUN — NO_ANDROID_TOOLCHAIN` | अज्ञात टूल अब `unsupported_tool` देता है |
| 32 | `clear-highlights` | हाँ | स्थिर कोड जाँच | `NOT RUN — NO_ANDROID_TOOLCHAIN` | फ़ोन रनटाइम बाकी |

---

## 4. अभी क्या कमज़ोर है (ईमानदार जोखिम)

- **CI बिल्ड व फ़ोन रनटाइम अभी बाकी:** जब तक GitHub Actions पर APK बिल्ड होकर असली Android फ़ोन और लाइव Cloudflare ब्रिज से नहीं जुड़ता, 32 टूल के वास्तविक वेब-पेज व्यवहार (जैसे `httpbin.org/forms/post`, `example.com`, लाइव 60s नेटवर्क कट, 5m बैकग्राउंड) को प्रमाणित नहीं कहा जा सकता।
- **`AiToolExecutor` के Unit Tests अभी नहीं हैं:** भविष्य में Robolectric/JVM टेस्ट जोड़कर `AiToolRouter`, `AiToolExecutor` (pause-aware timeout) और `AiConnectorPersistence` (revoked hash block) को CI में ऑटो-टेस्ट करना बेहतर होगा।

---

## 5. इस सत्यापन राउंड में बदली गईं फ़ाइलें

- `app/src/main/java/com/jestk/browser/ai/AiToolExecutor.kt`
- `app/src/main/java/com/jestk/browser/ai/tools/AiSystemAndPlanTools.kt`
- `app/src/main/java/com/jestk/browser/ai/tools/AiReadAndExtractTools.kt`
- `app/src/main/java/com/jestk/browser/ai/tools/AiNavAndTabTools.kt`
- `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`
- `VERIFY_REPORT_HINDI.md`
- `MISTAKES_LOG.md`
- `WORKLOG.md`
