# NAVAI BROWSER — स्वतंत्र QA वेरिफ़िकेशन रिपोर्ट v6 (`VERIFY_REPORT_HINDI.md`)

> **सत्यता घोषणा:** इस कंटेनर में Android टूलचेन (`java`, `javac`, `gradle`, `adb`) मौजूद नहीं है (`NO_ANDROID_TOOLCHAIN`)। इसलिए Gradle APK बिल्ड (`assembleDebug assembleRelease`), APK साइज़, स्क्रीनशॉट तुलना, और रियल फ़ोन रनटाइम टेस्ट **`NOT RUN — NO_ANDROID_TOOLCHAIN`** दर्ज किए गए हैं। कोई भी अन-रन गेट टिक नहीं किया गया है।

---

## 0. इस QA राउंड में पकड़ी व ठीक की गई 5 असली कमियाँ

1. **`DomainIdentityOverrides` अनवायर्ड था (गंभीर):** `applyForUrl(...)` लिखा व Settings में जोड़ा गया था पर कहीं कॉल नहीं हो रहा था। **सुधार:** `WorkspaceWebPrefs.kt` में `applyDomainIdentityForUrl` जोड़कर `JestkWebViewClient.kt` (`shouldOverrideUrlLoading` + `onPageStarted`) में वायर किया गया (`DOMAIN_IDENTITY_WIRE_HITS: 4`)।
2. **`SystemBarsEffects.kt` में deprecated बार सेटर बाकी थे:** `grep` में 2 हिट्स (`window.statusBarColor =`, `window.navigationBarColor =`) मिले थे। **सुधार:** दोनों लाइन्स और अप्रयुक्त `toArgb` इम्पोर्ट हटाए गए (`BAR_COLOR_SETTER_HITS: []`)।
3. **`AiAutomationService` में `WakeLock` लॉग गायब थे:** §2.3 के तहत acquire/release प्रमाण के लिए लॉग ज़रूरी थे। **सुधार:** `Log.d(TAG, "WakeLock acquired/released ...")` जोड़े गए (`WAKELOCK_LOG_HITS: 3`)।
4. **`AiQuestionController.ask(...)` का कोई कॉलर नहीं था:** §3 के अनुसार Pause के दौरान URL बदलने पर पॉपअप पूछना चाहिए। **सुधार:** `AiResumeChangeChecker.kt` में URL बदलने पर 3 सुझावों वाला पॉपअप जोड़ा गया (`QUESTION_CALLER_HITS: 1`)।
5. **`AiActionTools.typeText` में smooth scroll नहीं था (F3):** टाइपिंग से पहले एलिमेंट को स्क्रीन पर स्क्रॉल नहीं किया जा रहा था। **सुधार:** `scrollIntoView({behavior:'smooth',block:'center'})` + `delay(300L)` जोड़ा गया।

---

## 1. BUILD GATE

| चेक | स्थिति | प्रमाण / कारण |
|---|---|---|
| `bash ./gradlew assembleDebug assembleRelease` | **NOT RUN — NO_ANDROID_TOOLCHAIN** | `which java javac gradle adb` → कुछ नहीं मिला (`NO_ANDROID_TOOLCHAIN`)। |
| `tools/check_invariants.py` व `tools/file_size_ratchet.py` | **PASS** | दोनों exit 0; सभी 23 इनवेरिएंट संतुष्ट। |
| कोई फ़ाइल > 500 लाइनें नहीं | **PASS** | अधिकतम `wc -l`: `JestkApp.kt` = **493**, `AiConnectorStore.kt` = **492**, `JestkWebViewClient.kt` = **475**, `SettingsAiSection.kt` = **446**। |
| APK साइज़ व Android 8/नए फ़ोन पर इंस्टॉल | **NOT RUN — NO_ANDROID_TOOLCHAIN** | SDK/डिवाइस अनुपलब्ध। |
| कोई लाइसेंस फ़ाइल नहीं / कोई एनालिटिक्स नहीं | **PASS** | `LICENCE_FILES_ROOT: []`; नई परमिशन (`FOREGROUND_SERVICE_SPECIAL_USE`, `WAKE_LOCK`) `AiAutomationService` (V6 §2.3) द्वारा जस्टिफ़ाइड। |

---

## 2. RESEARCH GATES

### 2.1 सरकारी पोर्टल
- Bihar RTPS + 2 राज्य पोर्टल मोबाइल टेस्ट: **NOT RUN — NO_ANDROID_TOOLCHAIN** (रियल डिवाइस आवश्यक)।
- `http://`→`https://` अपग्रेड कोड + redacted लॉग (`UrlForLog.redact`): **PASS (Static)** (`JestkWebViewClient.kt`: `maybeUpgradeHttpToHttps`, `.gov.in`/`.nic.in`/`.gov`)।
- मोबाइल viewport (`useWideViewPort=true`, `loadWithOverviewMode=true`, `textZoom=100`): **PASS (Static)** (`WebViewFactory.kt:38-40`); Chrome साइड-बाय-साइड स्क्रीनशॉट: **NOT RUN**।
- कोई ग्लोबल फ़ेक UA नहीं; पर-डोमेन ओवरराइड default OFF व Settings में संपादन योग्य व **अब वास्तव में वायर्ड**: **PASS (Static)** (`DOMAIN_IDENTITY_WIRE_HITS: 4`)।
- `intent://` / `market://` इंटरसेप्शन व `S.browser_fallback_url`: **PASS (Static)** (`ExternalNavigationHandler.kt`)।
- `onReceivedSslError` बिना `proceed()` के लॉग करता है: **PASS (Static)** (`LoadFailureWebViewClient.kt`, `handler.proceed()` = **0 हिट्स**)।

### 2.2 पॉइंटर और टॉप स्ट्रिप
- ओवरले `AndroidView` के बाद sibling है; `pointerInput`/`clickable` शून्य: **PASS (Static)** (`OVERLAY_POINTER_HITS: []`)।
- एरो के नीचे लिंक टैप करना / 3 स्क्रीनशॉट / 200ms ग्लाइड विज़ुअल: **NOT RUN — NO_ANDROID_TOOLCHAIN**।
- टॉप स्ट्रिप `20.dp`, `alpha = 0.20f`, `1.dp` cyan hairline, `"thinking"` शून्य, `hideFromAccessibility()`: **PASS (Static)** (`AiStepStatusStrip.kt`, `BAD_WORD: []`)।
- यूनिट टेस्ट (`< 40` अक्षर EN/HI/Hinglish): **PASS (Static)** (`AiStepLabelTableTest.kt`, `LABEL_ENTRIES: 38`, `BAD_LEN: []`, `BAD_WORD: []`); Gradle JUnit रन: **NOT RUN**।
- `ANIMATOR_DURATION_SCALE = 0` स्टैटिक हैंडलिंग: **PASS (Static)** (`AiActionOverlay.kt` `snapTo`, `AiStepStatusStrip.kt` `durationMillis = 0`)।

### 2.3 बैकग्राउंड रन (`specialUse`)
- Manifest में केवल `specialUse` (`FOREGROUND_SERVICE_SPECIAL_USE`, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, `stopWithTask="false"`): **PASS (Static)** (`AndroidManifest.xml:11,146-151`)।
- 6+ मिनट स्क्रीन-ऑफ़ रन / Recents से हटाने पर बंद / नोटिफ़िकेशन दिखना-हटना: **NOT RUN — NO_ANDROID_TOOLCHAIN**।
- बाउंडेड `WakeLock` केवल टूल चलते समय + लॉग लाइनें: **PASS (Static)** (`AiToolExecutor.kt:47,87`, `WAKELOCK_LOG_HITS: 3`)।

### 2.4 सिस्टम बार
- `setStatusBarColor`/`setNavigationBarColor`/`.statusBarColor=`/`.navigationBarColor=`/`windowOptOutEdgeToEdgeEnforcement` grep: **PASS** (`BAR_COLOR_SETTER_HITS: []`)।
- Dark/Light `windowBackground` + `enforceNavigationBarContrast=false` + only-if-changed गार्ड + `0/120/400 ms` बस्ट + `setBackgroundColor`: **PASS (Static)** (`themes.xml`, `values-night/themes.xml`, `SystemBarsEffects.kt`, `JestkWebViewClient.kt`)।
- डार्क/लाइट 3-बटन नेव स्क्रीनशॉट व फुलस्क्रीन वीडियो इनसेट जाँच: **NOT RUN — NO_ANDROID_TOOLCHAIN**।

---

## 3. NO-TOUCH / PAUSE / RESUME GATE (F10)
- `AiTouchBlockOverlay` केवल `Working && !isPaused` पर लॉक, `AiPauseOverlay` के नीचे माउंटेड, अंत/एरर/डिस्कनेक्ट पर तुरंत अनलॉक: **PASS (Static)** (`JestkApp.kt:249`, `AiTouchBlockOverlay.kt`)।
- Pause पर URL+फ़ील्ड स्नैपशॉट, Resume पर diff सारांश, URL बदलने पर `AiQuestionController.ask(...)` पॉपअप: **PASS (Static)** (`AiResumeChangeChecker.kt`, `QUESTION_CALLER_HITS: 1`)।
- 60s Pause होल्ड / रियल टच-लॉक डिवाइस टेस्ट: **NOT RUN — NO_ANDROID_TOOLCHAIN**।

---

## 4. EXISTING FEATURE GATES & RED-LIST RE-TEST
- **F3** smooth scroll (`click-target` व `type-text`): **PASS (Static)** (`DomBridgeController.kt:249`, `AiActionTools.kt:92-94`)।
- **F6** 6+ स्टेप सत्यापन / **F7** `alert`/`confirm`/`prompt` रनटाइम / **F8** पॉपअप रनटाइम / **F9** 5 नए UI टूल्स रनटाइम: कोड वायरिंग **PASS (Static)**; रियल पेज टेस्ट **NOT RUN — NO_ANDROID_TOOLCHAIN**।
- **R2** (`requiresMainThread=true` + `Dispatchers.Main.immediate`): **PASS (Static)**।
- **R3** (`request-human-step` timeout → `needs_human`): **PASS (Static)**।
- **R4** (`extract-cards` repeated siblings ES5): **PASS (Static)**।
- **R5** (`read-pdf-or-canvas` → `pdf_not_supported`): **PASS (Static)**।
- **R6** (`control-media` `seek`/`status` + रीडबैक): **PASS (Static)**।
- **R7** (`find-in-page` `query`/`text`): **PASS (Static)**।
- **R8** (एक `strings.xml` प्रति फ़ोल्डर, exact parity): **PASS** (`values/strings.xml` & `values-ru/strings.xml` = **619 / 619**)।
- **R12** (`201` success, `readTimeout(0)`, `socketConnectingOrOpen`, `bridge_connected`): **PASS (Static)** (`AiBridgeHttp.kt:78`, `AiBridgeClient.kt:34,131,210`)।

---

## 5. SAFETY, WEB GLOW & DOCUMENTS
- **Safety:** `SensitiveDomainGuard.kt` (SBI/HDFC/ICICI/Paytm/PhonePe/BHIM/UIDAI/incognito), `KEY_AI_ENABLED` default `false`: **PASS (Static)**।
- **Bottom Working Glow:** `app/src/main/res/raw/navai_working_glow.webp` सुरक्षित (**589,654** bytes), 40% धीमा, 20% फ़ेड, केवल `Working` पर: **PASS**।
- **Documents:** `MEMORY.md`, `MISTAKES.md` (गिनती बढ़ी: M23=2, M24=2, M28=2, M30=2, नया M31=1), `MISTAKES_LOG.md`, `WORKLOG.md`, `PLAN_REPORT_HINDI.md`, `VERIFY_REPORT_HINDI.md` सभी अपडेटेड।
- **AI Studio host check:** `compile_applet` **PASS**, `lint_applet` (`tsc --noEmit`) **PASS**।
