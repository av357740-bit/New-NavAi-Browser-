# NAVAI PLAN V6 — हिंदी डिलीवरी रिपोर्ट (`PLAN_REPORT_HINDI.md`)

> **ईमानदार बिल्ड नोट:** इस कंटेनर में Android टूलचेन (`java`, `javac`, `gradle`, `adb`) मौजूद नहीं है (`NO_ANDROID_TOOLCHAIN`)। इसलिए Gradle APK बिल्ड (`assembleDebug assembleRelease`) और रियल फ़ोन रनटाइम टेस्ट **`NOT RUN — NO_ANDROID_TOOLCHAIN`** हैं। सभी Kotlin/XML/Manifest बदलाव, Python इनवेरिएंट चेक, EN↔RU स्ट्रिंग पैरिटी, और स्टैटिक यूनिट जाँच सत्यापित की गई हैं।

---

## 1. V6 चेकलिस्ट स्थिति (Red List + §2 + §3 + §4 + §5)

| आइटम | स्थिति | बदली / जोड़ी गई फ़ाइलें व विवरण |
|---|---|---|
| **R1 / §2.1 सरकारी पोर्टल (`http→https`, viewport, per-domain UA, SSL log)** | ✅ Done (कोड) | `JestkWebViewClient.kt` (`.gov.in`/`.nic.in`/`.gov` के लिए main-frame `http://`→`https://` अपग्रेड, query व cookie सुरक्षित, `UrlForLog.redact` लॉग); `WebViewFactory.kt` (`useWideViewPort=true`, `loadWithOverviewMode=true`, `textZoom=100`); `DomainIdentityOverrides.kt` (default OFF, DuckDuckGo मॉडल) + `SettingsAiSection.kt` + `JestkApplication.kt`; `LoadFailureWebViewClient.kt` (redacted SSL warning, `handler.proceed()` कभी नहीं)। |
| **R2 Main-thread WebView क्रैश** | ✅ Done (कोड) | `AiToolRegistry.kt` (`requiresMainThread = true` सभी WebView टूल्स पर) + `AiToolExecutor.kt` (`withContext(Dispatchers.Main.immediate)`)। |
| **R3 `request-human-step` स्व-मंज़ूरी** | ✅ Done (कोड) | `AiSystemAndPlanTools.kt` (`withTimeoutOrNull(MAX_PAUSE_HOLD_MS)` से ब्लॉक; टाइमआउट या Stop पर `needs_human` एरर, कभी self-approve नहीं)। |
| **R4 `extract-cards` 0 रिजल्ट** | ✅ Done (कोड) | `AiReadAndExtractTools.kt` (`article`, `[class*='card']`, `div[class*='item']`, `li` + 3 या अधिक दोहराए गए siblings स्कैन, 100% ES5-safe)। |
| **R5 `read-pdf-or-canvas`** | ✅ Done (कोड) | `AiReadAndExtractTools.kt` (टेक्स्ट लेयर रहित PDF पर साफ़ `pdf_not_supported` कोड व संदेश)। |
| **R6 `control-media`** | ✅ Done (कोड) | `AiSystemAndPlanTools.kt` (`play`, `pause`, `mute`, `unmute`, `volume`, `seek`, `status` + 80ms बाद लाइव `paused/muted/volume/currentTime/duration` रीडबैक)। |
| **R7 `find-in-page` (`query`/`text`)** | ✅ Done (कोड) | `AiToolRegistry.kt` व `AiSystemAndPlanTools.kt` (`query` और `text` दोनों स्वीकार)। |
| **R8 डुप्लिकेट strings फ़ाइल** | ✅ Done & Verified | प्रति फ़ोल्डर केवल एक `strings.xml`; `values/strings.xml` और `values-ru/strings.xml` में exact parity। |
| **R9 काल्पनिक टाइप नाम** | ✅ Done & Verified | सभी इवेंट व मॉडल्स `BrowserUiEvent.kt` / `AiModels.kt` से सीधे जाँचकर उपयोग किए गए। |
| **R10 बड़े Composables** | ✅ Done & Verified | नए कंपोनेंट्स छोटे व अलग फ़ाइलों में (`AiStepStatusStrip.kt`, `AiTouchBlockOverlay.kt`, `AiQuestionDialog.kt`); सभी फ़ाइलें ≤ 500 लाइन। |
| **R11 Kotlin/Gradle OOM** | ✅ Done (कोड) | `gradle.properties` (`org.gradle.jvmargs=-Xmx3072m -XX:MaxMetaspaceSize=1024m -Dfile.encoding=UTF-8`, `kotlin.daemon.jvmargs=-Xmx4g`, `org.gradle.parallel=false`)। |
| **R12 Bridge v1.4.0 प्रोटोकॉल** | ✅ Preserved & Verified | पिछले रन में लाइव सत्यापित (`ping`/`pong`, `callId`, `navai_*`, `ok:false`, HTTP 201 `ACTIVE`) बरक़रार। |
| **§2.2 / F1 AI पॉइंटर व ग्लो** | ✅ Done (कोड) | `AiActionOverlay.kt` (`Animatable` + `spring(dampingRatio=1f, stiffness=StiffnessMediumLow)`, `graphicsLayer {}`, `drawWithCache` radial gradient, `hideFromAccessibility()`, reduced motion snap)। `navai_working_glow.webp` (बॉटम ग्लो, 40% धीमा, 20% फ़ेड, केवल `Working`) सुरक्षित। |
| **§2.2 / F2 पतली टॉप स्ट्रिप** | ✅ Done & Tested (Static) | `AiStepStatusStrip.kt` (`~20dp`, `alpha=0.20f`, `1dp` cyan hairline, `hideFromAccessibility()`, zero pointer modifiers) + `AiStepLabelTable.kt` (EN/HI/Hinglish, 150ms debounce, सभी <40 chars, `"thinking"` वर्जित) + `AiStepLabelTableTest.kt`। |
| **§2.3 / F5 बैकग्राउंड रन (`specialUse`)** | ✅ Done (कोड) | `AndroidManifest.xml` (`FOREGROUND_SERVICE_SPECIAL_USE`, `WAKE_LOCK`, `stopWithTask="false"`, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`), `AiAutomationService.kt` (`onTaskRemoved`, `onTimeout`, bounded partial `WakeLock`), `AiConnectorStore.kt` (0↔1 start/stop), `AiToolExecutor.kt` (acquire/release), `ic_stat_navai_service.xml`। *नोट:* `ProcessLifecycleOwner` डिपेंडेंसी नहीं जोड़ी गई ताकि बिल्ड हल्का रहे; फ़ोरग्राउंड/बैकग्राउंड `MainActivity.onPause`/`onResume` से पहले से ट्रैक है। |
| **§2.4 / F4 सिस्टम बार** | ✅ Done (कोड) | `SystemBarsEffects.kt` (केवल बदलने पर icon flags अपडेट, API 35+ पर deprecated setters स्किप), `values/themes.xml` व `values-night/themes.xml` (`windowBackground`, `enforceNavigationBarContrast=false`), `JestkWebViewClient.kt` (`0/120/400 ms` बस्ट + `setBackgroundColor`)। |
| **§3 / F10 नो-टच + Pause + Resume चेंज चेक** | ✅ Done (कोड) | `AiTouchBlockOverlay.kt` (`Working && !isPaused` पर ही लॉक, पहली बार हिंट, `AiPauseOverlay` के नीचे माउंटेड, अनलॉक तुरंत) + `AiResumeChangeChecker.kt` (Pause पर URL+फ़ील्ड स्नैपशॉट, Resume पर diff सारांश, यूज़र की वैल्यू सुरक्षित) + `AiRunPauseController.kt` वायरिंग। |
| **§4 / F7 JS Dialogs (`alert`/`confirm`/`prompt`)** | ✅ Done (कोड) | `JsDialogController.kt` (single-resolve UI guard + 60s watchdog), `JestkWebChromeClient.kt` हुक्स, `AiQuestionDialog.kt` में `JsDialogHost`। |
| **§4 / F8 सवाल पॉपअप (2–3 सुझाव + मैनुअल)** | ✅ Done (कोड) | `AiQuestionController.kt` + `AiQuestionDialog.kt` (यूज़र के जवाब तक AI रुकता है, रन खत्म नहीं करता)। |
| **§4 / F9 5 नए ब्राउज़र UI टूल्स** | ✅ Done (कोड) | `AiUiTools.kt` (`ui-new-tab`, `ui-open-search`, `ui-press-back`, `ui-focus-address`, `ui-open-menu`) + `AiToolRegistry.kt` में रजिस्टर्ड (कुल **37 टूल्स**)। |
| **§5 MEMORY.md & MISTAKES.md** | ✅ Done | `MEMORY.md`, `MISTAKES.md` (बारंबारता गिनती सहित), `MISTAKES_LOG.md` व `PLAN_REPORT_HINDI.md` अपडेटेड। |

---

## 2. संपूर्ण 37 टूल्स तालिका

| # | टूल नाम | लागू? | कैसे जाँचा गया | स्थिति | त्रुटि / नोट |
|---:|---|---|---|---|---|
| 1 | `open-url` | हाँ | स्टैटिक + पिछला लाइव Bridge चेक | PASS (Static) / Device NOT RUN | — |
| 2 | `browser-back-forward` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 3 | `reload-page` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 4 | `list-tabs` | हाँ | स्टैटिक + पिछला लाइव E2E (`200`) | PASS (Static) | — |
| 5 | `open-tab` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 6 | `switch-tab` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 7 | `close-tab` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 8 | `close-duplicate-tabs` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 9 | `inspect-screen` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 10 | `read-viewport` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 11 | `read-full-page` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 12 | `extract-table` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 13 | `extract-cards` | हाँ (V6 अपग्रेड) | ES5-safe सिबलिंग + कार्ड स्कैन जाँच | PASS (Static) / Device NOT RUN | — |
| 14 | `extract-links-and-media` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 15 | `read-pdf-or-canvas` | हाँ (V6 अपग्रेड) | `pdf_not_supported` कोड जाँच | PASS (Static) / Device NOT RUN | PDF टेक्स्ट लेयर न होने पर साफ़ एरर |
| 16 | `get-page-diff` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 17 | `scroll-page` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 18 | `scroll-to-element` | हाँ | स्टैटिक + registry/main-thread जाँच | PASS (Static) / Device NOT RUN | — |
| 19 | `click-target` | हाँ (R2 फ़िक्स) | `requiresMainThread=true` जाँच | PASS (Static) / Device NOT RUN | — |
| 20 | `type-text` | हाँ (R2 फ़िक्स) | `requiresMainThread=true` जाँच | PASS (Static) / Device NOT RUN | — |
| 21 | `fill-form-steps` | हाँ (R2 फ़िक्स) | `requiresMainThread=true` जाँच | PASS (Static) / Device NOT RUN | — |
| 22 | `select-option` | हाँ (R2 फ़िक्स) | `requiresMainThread=true` जाँच | PASS (Static) / Device NOT RUN | — |
| 23 | `set-date-or-slider` | हाँ (R2 फ़िक्स) | `requiresMainThread=true` जाँच | PASS (Static) / Device NOT RUN | — |
| 24 | `press-key` | हाँ (R2 फ़िक्स) | `requiresMainThread=true` जाँच | PASS (Static) / Device NOT RUN | — |
| 25 | `wait-for-condition` | हाँ | `requiresMainThread=true` + pause-aware timeout | PASS (Static) / Device NOT RUN | — |
| 26 | `control-media` | हाँ (R6 अपग्रेड) | `seek`/`status` + post-change रीडबैक जाँच | PASS (Static) / Device NOT RUN | — |
| 27 | `find-in-page` | हाँ (R7 अपग्रेड) | `query` व `text` दोनों स्वीकार | PASS (Static) / Device NOT RUN | — |
| 28 | `get-clock-and-locale` | हाँ | स्टैटिक + registry जाँच | PASS (Static) / Device NOT RUN | — |
| 29 | `get-bridge-health` | हाँ | स्टैटिक + registry जाँच | PASS (Static) / Device NOT RUN | — |
| 30 | `request-human-step` | हाँ (R3 फ़िक्स) | `withTimeoutOrNull` → `needs_human` | PASS (Static) / Device NOT RUN | कभी self-approve नहीं |
| 31 | `execute-step-plan` | हाँ | `requiresMainThread=true` नेस्टेड स्टेप्स | PASS (Static) / Device NOT RUN | — |
| 32 | `clear-highlights` | हाँ | `requiresMainThread=true` जाँच | PASS (Static) / Device NOT RUN | — |
| 33 | `ui-new-tab` | हाँ (नया F9) | `BrowserUiEvent.OpenNewTab` वायरिंग जाँच | PASS (Static) / Device NOT RUN | — |
| 34 | `ui-open-search` | हाँ (नया F9) | `BrowserUiEvent.OpenSearch` वायरिंग जाँच | PASS (Static) / Device NOT RUN | — |
| 35 | `ui-press-back` | हाँ (नया F9) | `BrowserUiEvent.HandleBackPress` वायरिंग जाँच | PASS (Static) / Device NOT RUN | — |
| 36 | `ui-focus-address` | हाँ (नया F9) | `BrowserUiEvent.OpenSearch(currentUrl)` जाँच | PASS (Static) / Device NOT RUN | — |
| 37 | `ui-open-menu` | हाँ (नया F9) | `BrowserUiEvent.SetMenuExpanded` वायरिंग जाँच | PASS (Static) / Device NOT RUN | — |

---

## 3. बिल्ड परिणाम व APK साइज़

- `bash ./gradlew assembleDebug assembleRelease`: **`NOT RUN — NO_ANDROID_TOOLCHAIN`** (इस कंटेनर में `java`/`javac`/`gradle`/`adb` उपलब्ध नहीं हैं)।
- Debug APK साइज़: **`N/A (NOT RUN)`**
- Release APK साइज़: **`N/A (NOT RUN)`**
- GitHub Actions / स्थानीय मशीन पर Android SDK होने पर उपरोक्त कमांड चलाकर अंतिम APK साइज़ सत्यापित किया जाए।

---

## 4. NAVAI PLAN V7 — पुल-डाउन 3-एक्शन पिल चेकलिस्ट (★ Bookmark · ⟳ Refresh · ⛶ Fullscreen)

- [x] `JestkSwipeRefreshLayout.kt` में `PullPillState` (`IDLE` / `ARMED` / `SELECTING`) और `PullPillAction` (`BOOKMARK` / `REFRESH` / `FULLSCREEN`) स्टेट मशीन लागू; threshold पर latch, `dx = rawX - latchedRawX` (±56 dp) से बाएँ-दाएँ चयन ताकि `isLockedHorizontal` चयन न मारे और किसी भी जगह से सीधा खींचने पर ⟳ Refresh डिफ़ॉल्ट रहे।
- [x] **दोनों** `createSwipeRefreshHost` और `updateSwipeRefreshHost` (`WebViewContainerHost.kt`) में callbacks इंस्टॉल किए गए; मृत `setOnChildScrollUpCallback` हटाकर `isPullBlocked` को सीधे `canChildScrollUp()` में जोड़ा गया।
- [x] `PullActionPill.kt` (नया कंपोज़ेबल): `NoticePill` स्टाइल (`CircleShape`, `surfaceContainerHigh`, `FloatingMenuElevation`, min height `48.dp`), `TopCenter` offset `viewportPadding.top + 28.dp`, फ़ेड इन/आउट, zero pointer-consuming modifiers।
- [x] ★ Bookmark → `ToggleTabFavorite(activeTabId)` (केवल `favoritablePageUrl != null` होने पर सक्रिय; इनकॉग्निटो/Home पर dimmed; "Added/Removed" पुष्टि पिल अपने आप)।
- [x] ⟳ Refresh → `ReloadTab(activeTabId)`; सादा खींचने पर auto-refresh और native spinner पूरी तरह बंद (`hideNativeSpinner()`, `progressViewEndOffset` सुरक्षित पॉजिटिव)।
- [x] ⛶ Fullscreen → नया `isPageFullscreen` (`PageFullscreenEvents.kt`, `BrowserUiState.kt`, `OverlayEventHandler.kt`): `SystemBarsEffects.kt` में immersive bars (वीडियो `FLAG_KEEP_SCREEN_ON` से अलग), `PageViewportInsets.kt` में insets शून्य, `DockChrome.kt`/`DockHost.kt` में dock/address bar छिपाना, `BackAction.kt` में पहले फुलस्क्रीन से बाहर आना।
- [x] सामान्य टैब, इनकॉग्निटो (★ dimmed), हर वर्कस्पेस और पॉपअप टैब `WebViewContainer` से ही चलते हैं इसलिए सभी पर लागू।
- [x] Home, वीडियो फुलस्क्रीन, सर्टिफ़िकेट एरर स्क्रीन, ओवरले और **AI टच-लॉक** (`AiSessionState.Working && !isPaused`) के दौरान पिल बंद रहता है।
- [x] डार्क + लाइट थीम (`MaterialTheme.colorScheme`), reduced-motion (`ANIMATOR_DURATION_SCALE == 0`) पर स्टैटिक पिल।
- [x] `values/strings.xml` और `values-ru/strings.xml` में **628 / 628** exact key parity; सभी नए `R.string.*` रेफ़रेंस सत्यापित।
- [x] `PageCoverEffect.kt` में `PullActionPill` रजिस्टर्ड और `DisposableEffect` से cleanup ताकि थंबनेल में कभी न फंसे।
- [x] `CleanVideoPlayerOverlay.kt` (bare WebView) जानबूझकर बाहर रखा गया; `JestkApp.kt` को छुआ नहीं गया।
- [x] `CertificateFailureClientTest.kt` का 4-arg callback सिग्नेचर अपडेट किया गया ताकि CI टेस्ट ग्रीन रहें।
- [ ] Gradle `assembleDebug assembleRelease` व रियल फ़ोन टच टेस्ट: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**।

---

## 5. Bihar RTPS (`serviceonline.bihar.gov.in`) — ईमानदार जाँच व रेड लिस्ट

- **स्क्रीनशॉट में देखा गया वास्तविक एरर:** `"Connection is not secure — The site's certificate is not valid... serviceonline.bihar.gov.in"` (और ऊपर टैब पिल में `"Desktop"` बैज की वजह से डोमेन केवल `"ser"` तक दिख रहा था)।
- **सैंडबॉक्स लाइव टेस्ट सीमा (रेड लिस्ट):**
  - इस कंटेनर में `curl` / `openssl s_client` प्रॉक्सी टनल (`127.0.0.1:47620`) पर `errno=104` / `SSL_ERROR_SYSCALL` देकर रीसेट हो गया — इसलिए लाइव सर्वर की वास्तविक सर्टिफ़िकेट चेन यहाँ से सीधे डाउनलोड नहीं की जा सकी।
  - `NO_ANDROID_TOOLCHAIN` के कारण APK बनाकर रियल फ़ोन पर लाइव `serviceonline.bihar.gov.in` खोलकर टेस्ट भी नहीं किया जा सका।
- **वेब रिसर्च व कोड ऑडिट से पुष्टि कारण:**
  1. **सर्टिफ़िकेट एरर (`SSL_UNTRUSTED`):** कई भारतीय `.gov.in` पोर्टल (जिनमें `serviceonline.bihar.gov.in` रिपोर्ट किया गया है) TLS हैंडशेक में intermediate CA सर्टिफ़िकेट नहीं भेजते। Chrome उन्हें AIA fetch/कैश से लोड कर लेता है, जबकि **Android WebView AIA fetch सपोर्ट नहीं करता**, इसलिए `onReceivedSslError` उसे ब्लॉक कर देता है। **सुरक्षा कारण से कोई भी अंधा `handler.proceed()` बायपास नहीं जोड़ा गया है।**
  2. **पहले आने वाला "Play Store से ऐप डाउनलोड करें" संदेश:** `DomainIdentityOverrides` डिफ़ॉल्ट रूप से OFF होने के कारण Android WebView `; wv` टोकन भेजता है। Settings → Per-domain browser identity में `serviceonline.bihar.gov.in` जोड़कर Chrome मोबाइल पहचान आज़माई जा सकती है।
  3. **लागू सुधार (कोड):**
     - `LoadFailureWebViewClient.kt` → `CertificateErrorScreen.kt` तक `SslError.primaryError` पहुँचाया गया ताकि स्क्रीन अब गलत "date/time" संदेश के बजाय सटीक कारण (`SSL_UNTRUSTED` / `SSL_IDMISMATCH` / `SSL_EXPIRED`) दिखाए।
     - `ActiveTabPill.kt` में `BoxWithConstraints` से तंग टैब पिल (<120 dp) पर `"Desktop"` टेक्स्ट को कॉम्पैक्ट `Computer` आइकन बैज में बदला गया ताकि डोमेन साफ़ दिखे।
- **रेड लिस्ट (रियल फ़ोन पर जाँच बाकी):**
  - 🔴 `https://serviceonline.bihar.gov.in/` का असली `logcat` `LoadFailureClient` `primary=` कोड देखना (अनुमान: `SSL_UNTRUSTED` / 3), और यह जाँचना कि क्या Chrome/फ़ोन पर `Settings → Per-domain browser identity` से Play Store प्रॉम्प्ट बंद होता है या नहीं।

