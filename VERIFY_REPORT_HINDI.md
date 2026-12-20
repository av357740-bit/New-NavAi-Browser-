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

## 5. लाइव Cloudflare ब्रिज v1.4.0 वायर प्रोटोकॉल जाँच (2026-12-20T00:41Z)

Node.js (v22 native `WebSocket`) से अस्थायी `navai-e2e-*` डिवाइस पर **असली लाइव ब्रिज** (`https://navai-browser.av357740.workers.dev`) के साथ जांच करने पर **5 असली प्रोटोकॉल बग** पकड़े और ठीक किए गए:

1. **`callId` बनाम `id`:** लाइव ब्रिज `{"type":"tool_call","callId":"...","name":"navai_get_clock_and_locale","arguments":{}}` भेजता है — `AiToolRouter.kt` अब `callId` पढ़ता है।
2. **`navai_*` टूल नाम:** सभी 32 लाइव नाम `navai_...` snake_case में आते हैं — `AiToolRegistry.lookup` अब `navai_` हटाकर `_` को `-` में बदलता है (32/32 मैच)।
3. **जवाब फ़ॉर्मैट:** ब्रिज JSON-RPC अनदेखा करता है; केवल **`{"type":"tool_result","callId":"...","result":{...}}`** से `HTTP 200` मिलता है (`AiToolExecutor.kt`)।
4. **एरर फ़ॉर्मैट:** नेस्टेड `error: {code, message}` पर ब्रिज timeout करता था; केवल स्ट्रिंग `"error": "$code: $message"` स्वीकार होती है (`AiToolExecutor.kt`)।
5. **Heartbeat से खुद सॉकेट कट रहा था:** ब्रिज `{"type":"heartbeat"}` का जवाब नहीं देता, इसलिए हमारा ही watchdog 45s पर `Stale` और 75s पर `cancel()` कर देता था! अब **`{"type":"ping"}`** भेजा जाता है जिसका ब्रिज **59ms में `{"type":"pong"}`** जवाब देता है (`AiBridgeClient.kt`)। साथ ही `AiBridgeHttp.kt` अब `"status":"ACTIVE"` भी पढ़ता है।

**लाइव वायर प्रमाण (अस्थायी डिवाइस, टेस्ट के बाद `DELETE` किया गया):**
- `CREATE`: `201 status=ACTIVE`
- `HANDSHAKE`: `bridge_connected navai-v1.4.0`
- `PING -> PONG`: `59 ms`
- `get-clock-and-locale`: **`HTTP 200` in `217 ms`**
- Error reply: **`HTTP 200` in `215 ms`** (कोई 40s hang नहीं)
- `HEALTH`: `online: true, socketState: "connected", totalCalls: 2, drops: 0, avgLatencyMs: 100`
- `REVOKE` + दोबारा इस्तेमाल: `TERMINATED` और **`HTTP 401 authorization_required (terminatedForever: true)`**

**अभी भी जो बाकी है (ईमानदार स्थिति):**
- ये सुधार **कोड और लाइव वायर प्रोटोकॉल में पास** हो चुके हैं, पर **आपके फ़ोन पर अभी पुराना APK इंस्टॉल है**। GitHub Actions से नया APK बनाकर फ़ोन पर इंस्टॉल करने के बाद ही फ़ोन का असली कनेक्शन व 32 टूल चलेंगे।
- **बैकग्राउंड में सॉकेट ज़िंदा रखने के लिए Foreground Service** अभी नहीं जोड़ी गई है — इसलिए जब आप दूसरे ऐप (जैसे AI चैट) पर स्विच करते हैं, Android बैटरी सेवर सॉकेट को काट सकता है। अभी NavAI को खुला/recent रखें।

---

## 6. दोबारा पूर्ण सत्यापन + सख़्त Connected AI लिस्ट + असली GIF WebP ग्लो (2026-12-20T00:57Z)

1. **पकड़े और ठीक किए गए 3 और असली बग:**
   - **`AiToolExecutor.kt` (`"ok": false` मिसिंग था):** लाइव री-वेरिफिकेशन में पाया कि बिना `"ok": false` के Cloudflare Bridge v1.4.0 एरर स्ट्रिंग निगलकर `HTTP 200 {"ok":true}` लौटा रहा था। अब `sendError` में `.put("ok", false)` जुड़ने के बाद लाइव **`502 {"ok":false,"offline":false,"tool":"navai_list_tabs","error":"unsupported_tool: Unknown tool: test"}`** लौटा।
   - **`AiConnectorStore.kt` (`touchActiveLastUsed`):** पहले किसी भी गैर-टूल फ्रेम पर `touchActiveLastUsed()` कॉल हो जाता था। अब यह केवल तभी चलता है जब `AiToolRouter.handle(frame)` `true` लौटाए।
   - **सख़्त Connected AI लिस्ट (`AiToolRouter.kt`, `AiConnectorStore.kt`, `AiFormAssistantSheet.kt`, `SettingsAiConnectorCard.kt`, `SettingsAiSection.kt`):** पहले `AiFormAssistantSheet` हर गैर-revoked कनेक्टर दिखा रहा था चाहे वह offline/pending हो। अब **`verifiedConnectorKeys` (RAM-only)** ट्रैक होता है (असली `tool_call` के `connectorId` या सफल `Test connection` से) और **"Connected AI"** लिस्ट व हरा बिंदु **केवल तभी** दिखता है जब कनेक्टर वास्तव में लाइव कनेक्टेड हो और काम कर रहा हो (`ConnectedIdle`/`Working` + `ACTIVE` + `enabled` + verified)। डिस्कनेक्ट/`Stale`/disable/revoke होते ही तुरंत हट जाता है।
2. **असली GIF से बना बॉटम वर्किंग-टाइम ग्लो (`app/src/main/res/raw/navai_working_glow.webp`, `AiConnectedGlow.kt`):**
   - यूज़र के भेजे गए GIF (`347×684`, `129 frames`, `5800 ms`) से बिना बेज़ल और बिना काले बैकग्राउंड के केवल नीचे की इलेक्ट्रिक ब्लू प्लाज़्मा वेव क्रॉप कर **`216×65` 8-bit अल्फा Animated WebP (`576 KB`)** तैयार किया गया।
   - **40% धीमी स्पीड:** सभी 129 `ANMF` फ्रेम delays को सटीक `0.60x` स्पीड पर पैच किया गया (`5800 ms` → **`9667 ms`**, `SPEED_FACTOR = 0.60`)।
   - **20% फेड:** `WORKING_GLOW_ALPHA = 0.80f` (80% opacity)।
   - **केवल वर्किंग टाइम:** `AiSessionState.Working` पर ही `navigationBarsPadding()` के ऊपर बॉटम में दिखता है; idle/disconnected/connecting/stale पर बिल्कुल नहीं दिखता।
   - **ईमानदार सीमा:** Android 9+ (`API 28+`) पर `AnimatedImageDrawable` से असली WebP फ्रेम चलते हैं। Android 8.0–8.1 (`API 26–27`) पर `AnimatedImageDrawable` उपलब्ध नहीं है, इसलिए वहाँ सुरक्षित हल्का cyan बॉटम लाइन फ़ॉलबैक चलता है।
3. **ताज़ा लाइव व स्टैटिक प्रमाण:**
   - `CREATE`: `201 status=ACTIVE` | `HANDSHAKE`: `bridge_connected` | `PING->PONG`: `47 ms`
   - `SUCCESS_CALL`: `200 in 156 ms (connectorIdMatched=true)`
   - `ERROR_CALL_OK_FALSE`: `502 {"ok":false,"offline":false,"tool":"navai_list_tabs","error":"unsupported_tool: Unknown tool: test"}`
   - `OPENAPI_MATCH`: `32 / 32` (`EXACT_32_MATCH: true`)
   - `DELETE`: `200 TERMINATED` | `REUSE_REVOKED`: `401 authorization_required`
   - `check_invariants.py`: **ALL 23 PASS** | `file_size_ratchet.py`: **PASS** (`AiConnectorStore.kt` = `488` lines)

---

## 7. इस सत्यापन राउंड में बदली / जोड़ी गईं फ़ाइलें

- `app/src/main/res/raw/navai_working_glow.webp` *(नई फ़ाइल)*
- `app/src/main/java/com/navai/browser/ui/effects/AiConnectedGlow.kt`
- `app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`
- `app/src/main/java/com/jestk/browser/ai/AiToolExecutor.kt`
- `app/src/main/java/com/jestk/browser/ai/AiToolRouter.kt`
- `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`
- `app/src/main/java/com/jestk/browser/ui/overlays/AiFormAssistantSheet.kt`
- `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiConnectorCard.kt`
- `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-ru/strings.xml`
- `VERIFY_REPORT_HINDI.md`
- `MISTAKES_LOG.md`
- `WORKLOG.md`

