# NAVAI Browser (Prosto-main) — Full Verification Report (Hindi)

> **जाँच का दायरा:** केवल Android APK (`Prosto-main/`) — Windows/Desktop कोई बदलाव नहीं।
> **सिद्धांत:** केवल वास्तविक कोड और इस मशीन पर चले हुए कमांड आउटपुट के आधार पर रिपोर्ट। जो चीज़ स्थानीय स्तर पर नहीं चल सकी (जैसे `gradlew`, Android डिवाइस टेस्ट, KSP), उसे स्पष्ट रूप से **`NOT TESTED`** लिखा गया है।

---

## 1. गेट-बाय-गेट सत्यापन तालिका (Exact Evidence के साथ)

| गेट | स्थिति | प्रमाण / वास्तविक आउटपुट |
|---|---|---|
| **Gate 1 — Build & CI** | **PARTIAL (स्थानीय Gradle नहीं)** | `java`, `javac`, `gradle`, `adb` इस कंटेनर में इंस्टॉल नहीं हैं → `./gradlew assembleDebug assembleRelease` **NOT TESTED**। `Prosto-main/.github/workflows/build.yml` मौजूद (JDK 17, invariant checks, Debug + Release APK, `KEYSTORE_BASE64` fallback)। `Prosto-main/app/proguard-rules.pro` (769 B) मौजूद। तीनों `.so` फ़ाइलें `readelf -lW` से **16 KB aligned (`0x4000`)** सत्यापित: `arm64-v8a` (4 LOAD, `0x4000`), `armeabi-v7a` (4 LOAD, `0x4000`), `x86_64` (4 LOAD, `0x4000`)। |
| **Gate 2 — Rebrand** | **PARTIAL / FIXED** | `app/build.gradle.kts`: `namespace = "com.jestk.browser"` (line 18), `applicationId = "com.navai.browser"` (line 22), `versionCode = 1` (line 25), `versionName = "1.0.0"` (line 26)। `res/values/strings.xml` और `values-ru/strings.xml` में **551/551 की समान संख्या** (`missing_in_ru=[]`, `extra_in_ru=[]`)। `prosto` अब `res/values*` में केवल `about_based_on_title`/`about_based_on_summary` (GPL-3.0 श्रेय) में है। `SettingsAboutSection.kt:22` का `PRIVACY_POLICY_URL` `https://github.com/av357740-bit/navai-browser#privacy` पर अपडेट किया गया। **कमज़ोर बिंदु:** `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png` अभी भी मूल (mtime `14:12`) हैं; केवल `drawable/ic_launcher_foreground.xml` व `ic_launcher_monochrome.xml` (`15:22`) अपडेट हुए हैं। `app/src/main/java/` में 267 लाइनों में आंतरिक/कम्पैटिबिलिटी `prosto` पहचानकर्ता शेष हैं (नीचे देखें)। |
| **Gate 3 — Hardening** | **FIXED / PARTIAL** | `WebViewFactory.kt`: `allowFileAccess = false` (line 30), `allowContentAccess = false` (line 31), `mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW` (line 41)। `JestkWebViewClient.kt:234`: `onSafeBrowsingHit` मौजूद। `network_security_config.xml:3`: `<base-config cleartextTrafficPermitted="false">`. **फ़िक्स:** `AndroidManifest.xml:100` से विरोधाभासी `android:usesCleartextTraffic="true"` हटाया गया। **नोट:** `AndroidManifest.xml:27` में अपस्ट्रीम से आया `android.permission.QUERY_ALL_PACKAGES` अभी भी मौजूद है (बाहरी ऐप खोलने की सुविधा के लिए)। |
| **Gate 4 — Zoom** | **FIXED (runtime NOT TESTED)** | `TabMenuSiteSettings.kt:63` व `234`: अब `stringResource(R.string.tab_context_zoom_percent, ...)` (कोई hardcoded `"%"` नहीं)। `Workspaces.kt:197-201`: ज़ूम-ओनली बदलाव पर अनलोडेड टैब को `markReloadPending` नहीं किया जाता। **डिवाइस पर दृश्य सत्यापन:** **NOT TESTED** (emulator/adb अनुपलब्ध)। |
| **Gate 5 — Desktop-Site** | **FIXED (runtime NOT TESTED)** | **फ़िक्स किए गए बड़े बग:** (1) `TabProfiles.kt:49` का डुप्लीकेट mid-file import हटाया। (2) `PageEventHandler.kt:62` में छूटा हुआ `is SetDomainDesktopMode` ब्रांच जोड़ा (exhaustive `when`)। (3) `SiteDesktopMode.kt` में `SiteDesktopModeSync.setDomain()` जोड़ा और `Workspaces.kt:189,208` से कॉल किया (incognito टैब को छोड़कर)। (4) `ActiveTabPill.kt` में `isDesktopMode` पैरामीटर जोड़ा और `TabPill.kt` से पास किया ताकि मेनू बंद होने पर भी `"Desktop"` बैज दिखे (tab override → domain pref → workspace default)। (5) `WebViewClientBinder.kt:113-127` में `lastAutoDesktopHost` गार्ड के साथ cross-domain UA स्विच व सिंगल रीलोड। **डिवाइस पर UA/साइट जाँच:** **NOT TESTED**। |
| **Gate 6 — AI Form Automation** | **FIXED (runtime NOT TESTED)** | **फ़िक्स:** (1) `AiFormAssistantSheet.kt:86` में अस्तित्वहीन `R.string.a11y_close` → `R.string.dismiss`। (2) `JestkApplication.kt:41-42` में `AiConnectorStore.init()` व `SensitiveDomainGuard.init()` कॉल जोड़े। (3) `AiConnectorStore.kt` में `isSheetVisible`, `openSheet()`, `closeSheet()` जोड़े। (4) `TabPill.kt` से `ActiveTabPill.onAiClick` वायर किया (केवल AI ON और non-home टैब पर)। (5) `JestkApp.kt` में `HumanPauseBanner` (`Alignment.TopCenter`, `statusBarsPadding()`) और `ModalBottomSheet` के अंदर `AiFormAssistantSheet` माउंट किए। (6) `SettingsAiSection.kt:87-90` में `ai_settings_terminate_connector` ("Disconnect & Clear") बटन जोड़ा। (7) `DomBridgeController.kt`: `selectDropdown()` में `12 × 250ms` (3s) पोलिंग, और `fillFields()`/`clickElement()` के Allow/Stop कॉलबैक में `buildRemoveHighlightScript()` क्लीनअप। **गोपनीयता:** `app/src/main/java/com/jestk/browser/ai/` में `Log.` / `println` hits = **`0`**। |
| **Gate 6A — AI Connected Edge Glow (Task H)** | **DEFERRED (लागू नहीं)** | उपयोगकर्ता ने पिछले टर्न में Task H को अगली फ़ाइल आने तक रोका था (`"अभी उसे शुरू मत करो"`)। कोडबेस में `EdgeGlow|ConnectedGlow|ai_edge_glow` hits = **`0`**। |
| **Gate 7 — Regression & Static Checks** | **PASS (static)** | `python3 Prosto-main/tools/check_invariants.py`: **All 23 architectural invariants satisfied (exit 0)**। `python3 Prosto-main/tools/file_size_ratchet.py`: **exit 0** (सभी संशोधित `.kt` फ़ाइलें < 500 लाइनें: `ActiveTabPill.kt` 434, `DomBridgeController.kt` 384, `JestkApp.kt` 333, `WebViewClientBinder.kt` 218, `AiConnectorStore.kt` 129, `TabPill.kt` 92, `JestkApplication.kt` 67)। Python `R.*` ऑडिट: **`MISSING_R_REFS=0`**, **`MID_FILE_IMPORTS=0`**। वेब शोकैस (`compile_applet` + `lint_applet`): दोनों सफल (`tsc --noEmit` exit 0)। |
| **Gate 7A — Cleanup & Essentials** | **PASS** | `ic_update_notif` या `com.jestk.browser.yml` का कोई टूटा संदर्भ (`DANGLING_DELETED=NONE`)। आवश्यक फ़ाइलें सुरक्षित: `LICENSE` (32,475 B), `NOTICE` (812 B), `LICENSES/*`, तीनों `libadblock_jni.so`, `proguard-rules.pro` (769 B), Room schemas `8.json`–`21.json`, फ़िल्टर सूचियाँ, `values-ru`। |

---

## 2. इस ऑडिट में पकड़े और ठीक किए गए प्रमुख दोष (Defects Found & Fixed)

1. **CI बिल्ड तोड़ने वाली 3 हार्ड कंपाइल त्रुटियाँ ठीक की गईं:**
   - `TabProfiles.kt:49` — डुप्लीकेट mid-file `import com.jestk.browser.util.UrlSecurityUtils` हटाया।
   - `PageEventHandler.kt:62` — sealed `PageUiEvent` के `when` में छूटा हुआ `is SetDomainDesktopMode` जोड़ा।
   - `AiFormAssistantSheet.kt:86` — अस्तित्वहीन `R.string.a11y_close` को `R.string.dismiss` से बदला।
2. **सुरक्षा और नीति सुधार:**
   - `AndroidManifest.xml:100` से विरोधाभासी `android:usesCleartextTraffic="true"` हटाया।
   - `SettingsAboutSection.kt:22` का पुराना `https://prostobrowser.com/privacy` हटाकर GitHub URL डाला और GPL-3.0 श्रेय पंक्ति (`about_based_on_title`/`about_based_on_summary`) जोड़ी (`values/` और `values-ru/` दोनों में)।
3. **Desktop-Site और Zoom सुधार:**
   - `SiteDesktopMode.kt` + `Workspaces.kt` — पर-डोमेन डेस्कटॉप मोड अब Room में सेव होता है (incognito को छोड़कर)।
   - `ActiveTabPill.kt` + `TabPill.kt` — `"Desktop"` बैज अब कॉन्टेक्स्ट मेनू बंद रहने पर भी सही स्थिति दिखाता है।
   - `WebViewClientBinder.kt` — क्रॉस-डोमेन नेविगेशन पर UA स्विच/रिवर्ट और `lastAutoDesktopHost` रीलोड-लूप गार्ड।
   - `TabMenuSiteSettings.kt:63` — hardcoded `"${prefs.textZoom}%"` → `stringResource(R.string.tab_context_zoom_percent, prefs.textZoom)`।
   - `Workspaces.kt:197-201` — ज़ूम-ओनली बदलाव पर अनलोडेड टैब को अनावश्यक `markReloadPending` नहीं किया जाता।
4. **AI Form Automation वायरिंग सुधार:**
   - `JestkApplication.kt` — `AiConnectorStore.init()` व `SensitiveDomainGuard.init()` कॉल।
   - `AiConnectorStore.kt` — `isSheetVisible`, `openSheet()`, `closeSheet()`।
   - `TabPill.kt` + `JestkApp.kt` — `onAiClick`, `HumanPauseBanner`, और `ModalBottomSheet(AiFormAssistantSheet)` पूरी तरह माउंट किए गए।
   - `SettingsAiSection.kt` — "Disconnect & Clear" (`ai_settings_terminate_connector`) बटन जोड़ा।
   - `DomBridgeController.kt` — कैस्केडिंग ड्रॉपडाउन के लिए 12×250ms पोलिंग और pause Allow/Stop पर हाईलाइट हटाना।

---

## 3. अभी भी कमज़ोर / ध्यान देने योग्य / स्थगित बिंदु (Honest Risks & Weak Items)

1. **Room Schema `21.json` का `identityHash`:** `20.json` और `21.json` दोनों का `identityHash` अभी समान (`b12945dbe192cb4d58fc9bd5822cdfc4`) है क्योंकि `21.json` KSP के बिना तैयार हुआ था। CI पर पहली बिल्ड के बाद KSP द्वारा जनरेट `21.json` से इसे अपडेट करना ज़रूरी है, वरना Room `MigrationTestHelper` इसे फ़ेल कर सकता है।
2. **लॉन्चर रास्टर PNG आइकन:** `res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png` अभी भी मूल Prosto आइकन (mtime `14:12`) हैं; केवल वेक्टर XML (`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`) अपडेट हुए हैं। पुराने Android डिवाइसों (API < 26 या रास्टर आइकन फ़ॉलबैक) पर पुराना आइकन दिख सकता है।
3. **`QUERY_ALL_PACKAGES` अनुमति:** `AndroidManifest.xml:27` में अपस्ट्रीम से मौजूद है। Google Play पर इसे जस्टिफाई करना पड़ता है; साइडलोड APK के लिए यह काम करता है।
4. **आंतरिक / कम्पैटिबिलिटी पहचानकर्ता:** `jestk_browser.db`, `prosto_background_playback`, `hori_downloads`, `prosto-block://`, `prosto-debug://`, `prostoScriptlets`, `prostoProcedural`, `prosto-backup` डेटा/एक्ज़िस्टिंग लॉजिक सुरक्षित रखने के लिए जानबूझकर नहीं बदले गए हैं।
5. **कम्युनिटी लिंक असत्यापित:** `FeedbackBottomSheet.kt:51` में `TELEGRAM_COMMUNITY_URL = "https://t.me/navai_browser"` और `DISCORD_COMMUNITY_URL = "https://github.com/av357740-bit/navai-browser"` लाइव HTTP सत्यापित नहीं हैं।
6. **Task H (Gate 6A — AI Edge Glow):** उपयोगकर्ता के निर्देश पर स्थगित (`NOT IMPLEMENTED`)।
7. **स्थानीय रनटाइम सीमा (NOT TESTED):** इस वातावरण में JDK/Gradle/adb न होने के कारण `./gradlew assembleDebug assembleRelease`, यूनिट/Robolectric टेस्ट, स्क्रीनशॉट व FPS माप स्थानीय रूप से नहीं चले। इन्हें GitHub Actions (`build.yml`) और वास्तविक Android फ़ोन पर चलाना होगा।

---

## 4. इस वेरीफिकेशन राउंड में बदली / बनाई गई फ़ाइलें (GitHub अपलोड सूची)

### संशोधित फ़ाइलें (`Prosto-main/` के अंदर)
- `Prosto-main/app/src/main/AndroidManifest.xml`
- `Prosto-main/app/src/main/res/values/strings.xml`
- `Prosto-main/app/src/main/res/values-ru/strings.xml`
- `Prosto-main/app/src/main/java/com/jestk/browser/JestkApplication.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ai/DomBridgeController.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/engine/SiteDesktopMode.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/engine/TabProfiles.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/JestkApp.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/navigation/ActiveTabPill.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/navigation/TabMenuSiteSettings.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/navigation/TabPill.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/overlays/AiFormAssistantSheet.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/screens/SettingsAboutSection.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/viewmodel/events/PageEventHandler.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/viewmodel/tabs/Workspaces.kt`
- `Prosto-main/app/src/main/java/com/jestk/browser/ui/views/WebViewClientBinder.kt`

### नई / अपडेट रिपोर्ट व लॉग फ़ाइलें
- `Prosto-main/VERIFY_REPORT_HINDI.md`
- `VERIFY_REPORT_HINDI.md` (रूट कॉपी)
- `MISTAKES_LOG.md` (रूट लॉग अपडेट)

### डिलीट फ़ाइलें (इस राउंड में)
- कोई सोर्स फ़ाइल डिलीट नहीं की गई (`Prosto-main/tools/__pycache__` अस्थायी कैश हटाया गया)।
