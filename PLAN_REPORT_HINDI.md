# PLAN REPORT HINDI — NavAI Browser (Master Plan v4)

**तारीख:** 2026-12-19  
**दायरा:** Android APK केवल (`com.navai.browser`, `namespace = com.jestk.browser`, `versionName = 1.0.0`)  
**बिल्ड वातावरण स्थिति:** `NO_ANDROID_TOOLCHAIN` (`java`, `javac`, `gradle`, `adb` इस कंटेनर में इंस्टॉल नहीं हैं)। इसलिए **`bash ./gradlew assembleDebug assembleRelease`**, **`testDebugUnitTest`**, और लाइव फ़ोन/Cloudflare ब्रिज पर 32 टूल के रनटाइम टेस्ट इस वातावरण में **नहीं चलाए गए (`NOT RUN`)**।

---

## 1. मास्टर प्लान v4 चेकलिस्ट

### सेक्शन 1 — असली टूल एक्सीक्यूटर (32 टूल)
- [x] `AiToolRouter.kt` बनाया — `tool`, `tool_call`, और JSON-RPC `tools/call` तीनों फ़ॉर्मैट पार्स कर `id`, `name`, `arguments` निकालता है। (`app/src/main/java/com/jestk/browser/ai/AiToolRouter.kt`)
- [x] `AiToolRegistry.kt` बनाया — सभी 32 टूल के असली हैंडलर, per-tool timeout (`15s` डिफ़ॉल्ट, `read-full-page` `30s`, `wait-for-condition` `45s`, `request-human-step` `10m+`) और आवश्यक तर्क (required args) जाँच। (`app/src/main/java/com/jestk/browser/ai/AiToolRegistry.kt`)
- [x] `AiToolExecutor.kt` बनाया — concurrent coroutine dispatch (`ConcurrentHashMap` in-flight), disconnect पर cancel, हमेशा वही exact JSON-RPC `id` लौटाता है, और Pause/Resume गेट का पालन करता है। (`app/src/main/java/com/jestk/browser/ai/AiToolExecutor.kt`)
- [x] `AiConnectorStore.connectWebSocket` में no-op `onToolMessage` हटाकर `touchActiveLastUsed()` + `AiToolRouter.handle(frame)` जोड़ा गया। (`app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`)
- [x] सॉकेट खुलने पर `{"type":"device_hello","deviceId":...,"version":"1.0.0","tools":[...]}` भेजा जाता है। (`app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`)
- [x] `AiBrowserBridge.kt` के ज़रिए `BrowserViewModel` और `WebViewPool` को `WeakReference` से सुरक्षित रूप से जोड़ा गया। (`app/src/main/java/com/jestk/browser/ai/AiBrowserBridge.kt`, `app/src/main/java/com/jestk/browser/ui/JestkApp.kt`)
- [x] `get-bridge-health` में ईमानदार स्नैपशॉट: `socketState`, `isStale`, `lastFrameAtMs`, `lastFrameId`, `lastRoundTripMs`, `framesReceived`, `framesAnswered`, `activeConnectorId`, `uptimeMs`, `reconnectAttempt`। (`app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`, `app/src/main/java/com/jestk/browser/ai/tools/AiSystemAndPlanTools.kt`)

### सेक्शन 2 — मज़बूत कनेक्शन, Heartbeat और सख़्त Revoke
- [x] आने वाले `ping` का तुरंत `pong` जवाब (उसी `id` के साथ), हर 20 सेकंड में `{"type":"heartbeat"}`, 45 सेकंड तक कोई फ़्रेम न आने पर `Stale`, और 75 सेकंड पर force close + reconnect। (`app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`, `app/src/main/java/com/jestk/browser/ai/AiModels.kt`)
- [x] Exponential backoff reconnect (`1, 2, 4, 8, 16, 30s`), UI में `Reconnect attempt` काउंटर और `Reconnect now` बटन। (`app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`)
- [x] `AiBridgeClient.kt` को 500-लाइन नियम के अंदर रखने के लिए REST HTTP कॉल `AiBridgeHttp.kt` में अलग किए गए (`361` + `211` लाइनें)। (`app/src/main/java/com/jestk/browser/ai/AiBridgeHttp.kt`)
- [x] **सख़्त Revoke:** `DELETE /api/device/connectors/{id}`, एन्क्रिप्टेड स्टोरेज से टोकन साफ, Keystore में SHA-256 hash स्थायी रूप से सेव (`KEY_REVOKED_HASHES`, `clearAll` में सुरक्षित), सॉकेट केवल तभी बंद जब वह कनेक्टर सक्रिय हो, स्थानीय सूची में ग्रे `REVOKED` पंक्ति सुरक्षित, और अन्य कनेक्टर पर कोई असर नहीं। (`app/src/main/java/com/jestk/browser/ai/AiDeviceKeyStore.kt`, `app/src/main/java/com/jestk/browser/ai/AiConnectorPersistence.kt`, `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiConnectorCard.kt`)
- [x] Revoked टोकन से activate / rotate / reconnect करने पर `token_revoked` एरर। (`app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`)
- [x] ईमानदार स्टेटस रंग: हरा (`Connected`/`Working` ताज़ा फ़्रेम ≤ 45s), एम्बर (`Stale`/`Connecting`), ग्रे (`REVOKED`/`Disconnected`)। (`app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiConnectorCard.kt`)

### सेक्शन 3 — ✨ मेन्यू (Manual Copy/Paste JSON हटाया गया)
- [x] `AiFormAssistantSheet.kt` से copy snapshot बटन, paste JSON बॉक्स, run fill बटन और उनसे जुड़ी 7 अप्रयुक्त स्ट्रिंग्स (`values` + `values-ru`) पूरी तरह हटाई गईं। (`app/src/main/java/com/jestk/browser/ui/overlays/AiFormAssistantSheet.kt`, `app/src/main/res/values/strings.xml`, `app/src/main/res/values-ru/strings.xml`)
- [x] केवल जुड़े/पेयर्ड (गैर-revoked) मॉडल दिखते हैं: नाम, provider label, रंगीन स्टेटस डॉट और सक्रिय पर चेक निशान। (`app/src/main/java/com/jestk/browser/ui/overlays/AiFormAssistantSheet.kt`)
- [x] 2 से ज़्यादा होने पर पहले 2 + `Show all (n)` expandable स्क्रॉलेबल सूची दिखती है (नोट: ठीक 2 होने पर दोनों पहले से दिख जाते हैं ताकि अनावश्यक बटन न दिखे)।
- [x] पंक्ति पर टैप → सक्रिय करें (एक बार में एक); long-press → `Reconnect`, `Rotate token`, `Revoke`।
- [x] खाली स्थिति: `"No AI connected"` + `"Open AI settings"` बटन (Settings खोलता है)।

### सेक्शन 4 — Pause और Resume
- [x] `AiRunPauseController.kt` बनाया — hold-not-fail (`CompletableDeferred`) गेट; pause होने पर पेंडिंग टूल फ़्रेम को एरर/timeout नहीं भेजता (10 मिनट+ तक रोककर रखता है) और resume पर उसी फ़्रेम/स्टेप से जारी रखता है। (`app/src/main/java/com/jestk/browser/ai/AiRunPauseController.kt`)
- [x] ऐप बैकग्राउंड में जाने के 3 सेकंड बाद auto-pause (सॉकेट नहीं काटता); लौटने पर paused रहता है जब तक Settings में `Auto-resume after background` चालू न हो। (`app/src/main/java/com/jestk/browser/ui/MainActivity.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`)
- [x] `AiPauseOverlay.kt` बनाया — ~44 dp semi-transparent draggable फ़्लोटिंग बटन (स्क्रीन बाउंड्स के भीतर clamp, पेज टच ब्लॉक नहीं करता), पतली `"Paused • mm:ss"` पिल के साथ। (`app/src/main/java/com/jestk/browser/ui/components/AiPauseOverlay.kt`, `app/src/main/java/com/jestk/browser/ui/JestkApp.kt`)

### सेक्शन 5 — सुरक्षा (अपरिवर्तित)
- [x] कोई auto-submit, auto-OTP, auto-CAPTCHA, file upload या payment नहीं।
- [x] बैंकिंग/UPI/UIDAI और incognito टैब पर ऑटोमेशन ब्लॉक (`SensitiveDomainGuard` + `guardSensitiveAndChallenge`)।
- [x] AI डिफ़ॉल्ट रूप से बंद; फ़ॉर्म डेटा केवल RAM में।
- [x] कोई नई Android permission नहीं जोड़ी गई; कोई लाइसेंस फ़ाइल दोबारा नहीं जोड़ी गई।

### सेक्शन 6 — डिलीवरी व बिल्ड स्थिति
- [ ] `bash ./gradlew assembleDebug assembleRelease` — **NOT DONE (`NO_ANDROID_TOOLCHAIN`)**: इस कंटेनर में JDK/Gradle/Android SDK उपलब्ध नहीं है। APK साइज उपलब्ध नहीं। कृपया GitHub Actions CI (`build.yml`) पर चलाकर हरा बिल्ड और APK जाँचें।
- [ ] लाइव फ़ोन + `https://navai-browser.av357740.workers.dev` ब्रिज एंड-टू-एंड जाँच — **NOT DONE (`NO_ANDROID_TOOLCHAIN`)**।
- [x] स्थिर जाँच (`tools/check_invariants.py` = PASS, `tools/file_size_ratchet.py` = PASS, `values`/`values-ru` key parity = `606/606`, missing `R.string` = `0`, forbidden files = `0`, `compile_applet` = PASS, `lint_applet` = PASS)।

---

## 2. सभी 32 टूल की तालिका (ईमानदार स्थिति)

> **स्पष्टीकरण:** क्योंकि इस वातावरण में Android SDK / Gradle / फ़ोन / लाइव Cloudflare ब्रिज उपलब्ध नहीं है, इसलिए कोई भी टूल बिना वास्तविक रन के `PASS` मार्क नहीं किया गया है।

| # | टूल नाम | लागू किया गया? | कैसे जाँचा गया | परिणाम |
|---|---|---|---|---|
| 1 | `open-url` | हाँ (`AiNavAndTabTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 2 | `browser-back-forward` | हाँ (`AiNavAndTabTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 3 | `reload-page` | हाँ (`AiNavAndTabTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 4 | `list-tabs` | हाँ (`AiNavAndTabTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 5 | `open-tab` | हाँ (`AiNavAndTabTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 6 | `switch-tab` | हाँ (`AiNavAndTabTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 7 | `close-tab` | हाँ (`AiNavAndTabTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 8 | `close-duplicate-tabs` | हाँ (`AiNavAndTabTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 9 | `inspect-screen` | हाँ (`AiReadAndExtractTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 10 | `read-viewport` | हाँ (`AiReadAndExtractTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 11 | `read-full-page` | हाँ (`AiReadAndExtractTools.kt`, 30s timeout) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 12 | `extract-table` | हाँ (`AiReadAndExtractTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 13 | `extract-cards` | हाँ (`AiReadAndExtractTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 14 | `extract-links-and-media` | हाँ (`AiReadAndExtractTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 15 | `read-pdf-or-canvas` | हाँ (`AiReadAndExtractTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 16 | `get-page-diff` | हाँ (`AiReadAndExtractTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 17 | `scroll-page` | हाँ (`AiActionTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 18 | `scroll-to-element` | हाँ (`AiActionTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 19 | `click-target` | हाँ (`AiActionTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 20 | `type-text` | हाँ (`AiActionTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 21 | `fill-form-steps` | हाँ (`AiActionTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 22 | `select-option` | हाँ (`AiActionTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 23 | `set-date-or-slider` | हाँ (`AiActionTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 24 | `press-key` | हाँ (`AiActionTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 25 | `wait-for-condition` | हाँ (`AiActionTools.kt`, 45s timeout) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 26 | `control-media` | हाँ (`AiSystemAndPlanTools.kt`, allowlist सुरक्षा सहित) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 27 | `find-in-page` | हाँ (`AiSystemAndPlanTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 28 | `get-clock-and-locale` | हाँ (`AiSystemAndPlanTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 29 | `get-bridge-health` | हाँ (`AiSystemAndPlanTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 30 | `request-human-step` | हाँ (`AiSystemAndPlanTools.kt`, 10m+ hold) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 31 | `execute-step-plan` | हाँ (`AiSystemAndPlanTools.kt`, 45s timeout) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |
| 32 | `clear-highlights` | हाँ (`AiSystemAndPlanTools.kt`) | स्थिर कोड जाँच + रजिस्ट्री मैप | `NOT RUN — NO_ANDROID_TOOLCHAIN` |

---

## 3. इस राउंड में बदली / नई फ़ाइलों की पूरी सूची

- `app/src/main/java/com/jestk/browser/ai/AiModels.kt`
- `app/src/main/java/com/jestk/browser/ai/AiDeviceKeyStore.kt`
- `app/src/main/java/com/jestk/browser/ai/AiRunPauseController.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/AiBrowserBridge.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/AiToolExecutor.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/AiToolRouter.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/AiToolRegistry.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/AiBridgeHttp.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`
- `app/src/main/java/com/jestk/browser/ai/AiConnectorPersistence.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`
- `app/src/main/java/com/jestk/browser/ai/tools/AiToolHelpers.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/tools/AiNavAndTabTools.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/tools/AiReadAndExtractTools.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/tools/AiActionTools.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/tools/AiSystemAndPlanTools.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ui/overlays/AiFormAssistantSheet.kt`
- `app/src/main/java/com/jestk/browser/ui/components/AiPauseOverlay.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`
- `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiConnectorCard.kt`
- `app/src/main/java/com/jestk/browser/ui/MainActivity.kt`
- `app/src/main/java/com/jestk/browser/ui/JestkApp.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-ru/strings.xml`
- `PLAN_REPORT_HINDI.md` *(नई)*
- `MISTAKES_LOG.md`
- `WORKLOG.md`
