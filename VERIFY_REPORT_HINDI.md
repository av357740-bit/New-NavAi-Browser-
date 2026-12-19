# NavAI Browser — Independent Verification Report (Hindi, Round 2)

> **जाँचकर्ता नोट:** हर परिणाम वास्तविक कोड, वास्तविक कमांड आउटपुट और वास्तविक फ़ाइल जाँच पर आधारित है। जहाँ JDK/Gradle/`adb`/फ़ोन उपलब्ध नहीं है वहाँ ईमानदारी से **`NOT RUN`** लिखा गया है — कोई झूठा टिक नहीं।

---

## 1. BUILD GATE
- [ ] `assembleDebug` / `assembleRelease` — **NOT RUN** (`which java javac gradle adb` → `NO_ANDROID_TOOLCHAIN`; GitHub Actions `.github/workflows/build.yml` पर चलाना ज़रूरी है)।
- [ ] APK sizes / Android 8 & current phone install — **NOT RUN** (डिवाइस/एमुलेटर अनुपलब्ध)।
- [x] `tools/check_invariants.py` व 500-लाइन रैचेट — **PASS** (`All architectural invariants satisfied`, `RATCHET_OK`; सबसे बड़ी बदली हुई फ़ाइल `AiConnectorStore.kt` = **487** लाइन)।
- [x] कोई नई permission या Firebase/analytics/paid SDK नहीं — **PASS** (`app/build.gradle.kts` जाँच में केवल OkHttp 4.12, WorkManager, AndroidX, Compose, Room, Coil)।

---

## 2. CONNECTION GATE
- [x] टोकन फ़ॉर्मैट रेजेक्स जाँच — **PASS** (Python से `^navai_(live|cid|code|oat|ort)_[a-z0-9-]+_[a-f0-9]{12,}$` टेस्ट: `prefix=navai_live_ray len=32 match=True`, `prefix=navai_oat_nava len=39 match=True`, `prefix=navai_FAKE1234 len=34 match=False`, `prefix=navai_live_ab_ len=19 match=False`)।
- [x] `GET /api/device/ping` (`X-Device-Id`, `X-Device-Secret`) व Keystore पहचान — **CODE PASS / LIVE NOT RUN** (`AiDeviceKeyStore.kt` में AES-256-GCM; `AiBridgeClient.createConnector()` पहले `pairDevice()` कॉल करता है)।
- [x] `POST /api/device/connectors` व कोई स्थानीय नकली टोकन नहीं — **PASS** (grep जाँच में `SecureRandom` केवल `deviceId`/`deviceSecret` के लिए और `UUID` केवल स्थानीय सूची `id` के लिए; टोकन केवल ब्रिज के JSON से)।
- [x] **दोष मिला व ठीक किया गया (2.4):** पहले `AiBridgeClient.onOpen()` तुरंत `ConnectedIdle` सेट कर रहा था। **सुधार:** अब `onOpen()` में `Connecting` रहता है और `onMessage()` में वास्तविक `bridge_connected` फ़्रेम आने पर ही `ConnectedIdle` होता है; `onClosed`/`onFailure` पर `Disconnected`। *(लाइव WS ड्रॉप टेस्ट: NOT RUN — फ़ोन/ब्रिज चाहिए)*।
- [ ] `POST /api/v1/browser/list-tabs` लाइव `200` + 3 त्रुटि मोड ट्रिगर — **CODE PASS / LIVE NOT RUN** (`testAuthenticatedConnection()` केवल `POST /api/v1/browser/list-tabs` `{}` से पुष्टि करता है, `GET /` से नहीं; 5 अलग `AiBridgeErrorKind` मैप हैं)।
- [x] **दोष मिला व ठीक किया गया (2.7):** `lastUsedAtMs` केवल RAM में अपडेट होता था और `testActiveConnector` इसे अपडेट नहीं करता था। **सुधार:** `AiConnectorStore.touchActiveLastUsed()` जोड़ा जो `beginWork()`, `onToolMessage`, और सफल `list-tabs` टेस्ट पर एन्क्रिप्टेड स्टोरेज में सेव करता है। *(लाइव रोटेशन टेस्ट: NOT RUN)*।

---

## 3. MULTI-MODEL GATE
- [x] कोई हार्ड कैप नहीं — **PASS** (grep जाँच में `MAX_CONNECTORS` या `1..10` कोई सीमा नहीं; `take()` केवल HTTP error body ट्रंकेशन व मास्क्ड टोकन डिस्प्ले पर)।
- [x] वर्चुअलाइज़्ड सूची (`LazyColumn`), एक सक्रिय कनेक्टर, स्वतंत्र डिलीट/रोटेट, Zero-Relay — **CODE PASS / DEVICE NOT RUN** (`12` कनेक्टर + रीस्टार्ट टेस्ट डिवाइस पर चलाना बाकी)।

---

## 4. SPEED GATE
- [x] डिफ़ॉल्ट `FAST (0ms, 0ms)`, `NORMAL (450ms, 25ms)`, `SLOW (900ms, 55ms)` — **CODE PASS** (`AiModels.kt`, `DomBridgeController.kt`)। *(5-फ़ील्ड लाइव टाइमिंग माप: NOT RUN — फ़ोन चाहिए)*।
- [x] **दोष मिला व ठीक किया गया (4.3):** `DomBridgeController.getScreenState()` पेलोड में `automationSpeed` व `speedInstruction` नहीं थे। **सुधार:** अब दोनों फ़ील्ड स्कैन किए गए JSON में जुड़ते हैं ताकि `"slow down"` / `"धीरे करो"` मॉडल पेलोड तक पहुँचे।
- [x] मिड-रन स्विच — **CODE PASS** (`runStep` हर स्टेप पर लाइव `AiConnectorStore.automationSpeed.value` पढ़ता है)।

---

## 5. VISIBILITY GATE
- [x] कर्सर (`~22dp`, `#00D4FF`, `~250ms` glide), 2dp हाइलाइट रिंग, एक्शन लेबल, `scrollIntoView({behavior:'smooth', block:'center'})`, न दिखने पर pause, टच नॉन-ब्लॉकिंग, `ANIMATOR_DURATION_SCALE == 0` स्टैटिक फ़ॉलबैक — **CODE PASS / DEVICE NOT RUN** (`AiActionOverlay.kt`, `AiConnectedGlow.kt`, `DomBridgeController.kt`)।

---

## 6. BRANDING GATE
- [x] लॉन्चर नाम `NavAI` और अंदर `NavAI Browser` — **PASS** (`AndroidManifest.xml` + `strings.xml`)।
- [x] `Pravej Ahmad` 4 जगहों पर — **PASS** (`NavAiIntroOverlay.kt`, `SettingsAboutSection.kt`, `SettingsCategoryList.kt`, `HomeScreen.kt`)।
- [ ] **एक ही आइकन हर जगह (कमज़ोरी / आंशिक):** नई आइकन इमेज फाइल अभी नहीं मिली है, इसलिए UI स्लॉट `R.drawable.ic_launcher_foreground` साझा करते हैं और मौजूदा `mipmap-*/ic_launcher*.png` अपरिवर्तित हैं।
- [x] इंट्रो (`~1.45s`, डीप लिंक पर स्किप) व Exit डायलॉग (इनकॉग्निटो चेतावनी सहित) — **CODE PASS / DEVICE NOT RUN** (`MainActivity.kt`, `NavigationCommandEffect.kt`, `JestkApp.kt`)।
- [x] `values` ↔ `values-ru` समता — **PASS** (`598 / 598`, `MISSING_R_STRING_GLOBAL: []`)।

---

## 7. SAFETY REGRESSION GATE
- [x] कोई auto-submit/OTP/CAPTCHA/file-upload नहीं (`HumanStepPause` + `installFormSubmitGuard`) — **PASS**।
- [x] Banking/UPI/UIDAI और incognito ब्लॉक (`SensitiveDomainGuard.kt`) — **PASS**।
- [x] AI डिफ़ॉल्ट रूप से बंद (`_isAiEnabled = MutableStateFlow(false)`) और कोई AI लॉग नहीं (`NO_AI_LOGS`) — **PASS**।

---

## 7A. LICENCE-REMOVAL GATE (private build)
- [x] `LICENSE`, `NOTICE`, `LICENSES/` हटाए गए; `fdroid/` पहले से नहीं है — **PASS** (`ls` में चारों `No such file or directory`)।
- [x] `SettingsLicensesRows.kt` डिलीट, `SettingsAboutSection.kt` से रो हटाई, `SettingsContentBlockingPreviewTest.kt` से संबंधित टेस्ट हटाया, `values`/`values-ru` से `about_licenses_*` हटाए — **PASS**।
- [x] `grep -rn "LICENSE\|LICENSES\|SettingsLicensesRows\|about_license" app/ README.md` — **PASS** (ऐप कोड व `README.md` में **0** हिट; केवल थर्ड-पार्टी फ़िल्टर-लिस्ट कमेंट `app/src/main/assets/filters/...` और AGP `packaging.resources.excludes` `app/build.gradle.kts:76-77` सुरक्षित रखे गए हैं ताकि बिल्ड/फ़िल्टर न टूटे)।
- [x] `README.md` के बाकी सभी सेक्शन सुरक्षित (केवल GPL बैज, लाइसेंस पंक्ति और `## License` सेक्शन हटाए):
  `# Prosto`, `## Quick facts`, `## Features`, `### And also`, `## Install`, `### Join the closed test`, `## Privacy`, `## Known limitations`, `## Build from source`, `### Tech stack`, `## Planned`, `## Contributing`।
- [x] `Settings → About` में एक क्रेडिट लाइन: `"Based on Prosto Browser by Supscott"` (`values` व `values-ru` दोनों में) — **PASS**।
- [x] अतिरिक्त सुधार: `SettingsAboutSectionTest.kt:47` को पुरानी `prostobrowser.com/privacy` से `PRIVACY_POLICY_URL` पर सिंक किया।
- [ ] रिमूवल के बाद Gradle बिल्ड — **NOT RUN** (`NO_ANDROID_TOOLCHAIN`)।

> **कानूनी नोट (संक्षेप):** `LICENSE`/`NOTICE`/`LICENSES/` हटाना केवल आपके अनुरोधित प्राइवेट बिल्ड के अनुसार किया गया है; यदि भविष्य में यह ऐप पब्लिक रूप से वितरित करें तो GPL-3.0 / MPL-2.0 शर्तें लागू होंगी।

---

## 7B. फ़ीचर-वार "मैंने कैसे जाँचा" नोट (How I Checked It)
- **Connection:** `AiBridgeClient.kt` हैंडशेक व त्रुटि मैप पढ़ा, regex Python से जाँचा, `bridge_connected` और `touchActiveLastUsed` ठीक किए (लाइव ब्रिज टेस्ट: not run — डिवाइस/नेटवर्क आवश्यक)।
- **Multi-model list:** `SettingsAiSection.kt` व `AiConnectorStore.kt` में `LazyColumn` व लिमिट grep जाँचा (12 कनेक्टर रीस्टार्ट: not run)।
- **Speed modes:** `AiModels.kt`, `DomBridgeController.kt`, `AiFormAssistantSheet.kt` पढ़े और `getScreenState` पेलोड में स्पीड फ़ील्ड जोड़े (लाइव टाइमिंग: not run)।
- **Cursor / Highlight / Auto-scroll:** `AiActionOverlay.kt` व `DomBridgeController.kt` में `scrollIntoView`, `ANIMATOR_DURATION_SCALE`, नॉन-ब्लॉकिंग टच और पॉज़ लॉजिक जाँचा (डिवाइस रेंडर: not run)।
- **Intro / Exit dialog / Launcher label / Developer credit:** `MainActivity.kt`, `NavigationCommandEffect.kt`, `JestkApp.kt`, `AndroidManifest.xml`, `SettingsAboutSection.kt`, `SettingsCategoryList.kt`, `HomeScreen.kt` व `strings.xml` पढ़े व `598/598` समता सत्यापित की (डिवाइस टैप: not run)।
- **Licence removal:** फ़ाइलें हटाईं, grep व `README.md` हेडिंग कमांड से सत्यापित किया, `check_invariants.py` पास कराया।

---

## 8. जो अभी कमज़ोर / लंबित है
1. इस कंटेनर में JDK/Gradle/`adb` न होने से वास्तविक APK बिल्ड, यूनिट टेस्ट रन, और डिवाइस/लाइव ब्रिज जाँच अभी GitHub Actions + असली फ़ोन पर बाकी हैं।

---

## 9. राउंड 3 अपडेट — असली NavAI आइकन, Quetta-स्टाइल होम हेडिंग और वर्कस्पेस ब्रांडिंग
- [x] **हर जगह एक ही आइकन (`image_c2d80ca0.png` → सभी डेंसिटी):**
  - `app/src/main/res/drawable-nodpi/navai_logo.png` (`512×512` सर्कुलर PNG) — सभी इन-ऐप लोगो के लिए (`NavAiIntroOverlay.kt`, `SettingsAboutSection.kt`, `HomeScreen.kt`, `WorkspacesOverviewChrome.kt`)।
  - `app/src/main/res/drawable-nodpi/ic_launcher_foreground.png` (`432×432`, `288×288` सेफ़ ज़ोन) — Android Adaptive Icon; पुराना `drawable/ic_launcher_foreground.xml` हटाया गया।
  - `mipmap-mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi` में `ic_launcher.png` व `ic_launcher_round.png` (`48`, `72`, `96`, `144`, `192 px`)।
  - `app/src/main/res/values/colors.xml` में `ic_launcher_background` = `#0A1C2A` (PNG के किनारों से मेल खाता)।
  - `app/src/main/res/drawable/ic_launcher_monochrome.xml` को पुराने `'N'` की जगह वास्तविक रिंग + स्टार + नेविगेशन एरो सिल्हूट से बदला।
  - *(नोट: Android 8+ स्टेटस-बार नियम के अनुसार डाउनलोड/मीडिया नोटिफ़िकेशन के लिए मोनोक्रोम `ic_download_notif.xml` व `ic_media_play` सुरक्षित रखे गए हैं।)*
- [x] **Quetta-स्टाइल `NavAI` हीरो हेडिंग (हर वर्कस्पेस के होम पेज पर):** `HomeScreen.kt` के शीर्ष पर `navai_logo`, चौड़े अक्षर-अंतराल के साथ बोल्ड **`NavAI`**, और **`NavAI Browser · Developed by Pravej Ahmad`** उपशीर्षक। नीचे **`Powered by Pravej Ahmad`** फुटर में भी `navai_logo`।
- [x] **वर्कस्पेस ओवरव्यू में `NavAI Browser` + `Pravej Ahmad`:** `WorkspacesOverviewChrome.kt` में `WorkspacesBrandFooter` जोड़कर `WorkspacesOverviewScreen.kt` में `NewWorkspaceButton` के साथ रिस्पॉन्सिव `Row` में रखा।
- [x] **सत्यापन (`PASS`):**
  - विज़ुअल जाँच (`view_file`) से `navai_logo.png` और `ic_launcher_foreground.png` में बाहरी रिंग साफ़ और बिना कटे दिखी।
  - `values` ↔ `values-ru` समता: `600 / 600`, `ONLY_EN: []`, `ONLY_RU: []`।
  - `FG_FILES`: केवल 1 फ़ाइल (`drawable-nodpi/ic_launcher_foreground.png`), कोई डुप्लीकेट नहीं।
  - XML पार्स चेक: `colors.xml`, `ic_launcher_monochrome.xml`, `mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` सभी OK।
  - `SettingsAboutSection.kt` व `HomeScreen.kt` के 3 अप्रयुक्त इम्पोर्ट हटाकर `tools/check_invariants.py` और `tools/file_size_ratchet.py` पास कराए।
  - `assembleDebug` / `assembleRelease` व डिवाइस इंस्टॉल: **`NOT RUN`** (`NO_ANDROID_TOOLCHAIN`)।

