# NAVAI — मास्टर वेरिफाई रिपोर्ट (`VERIFY_MASTER_REPORT_HINDI.md`)

**BUILD: `NOT RUN — NO_ANDROID_TOOLCHAIN`**
*(इस वातावरण में `java`, `javac`, `gradle`, `adb`, `aapt`, `apksigner` में से कोई भी मौजूद नहीं है — इसलिए Gradle बिल्ड, यूनिट टेस्ट रन, APK साइज़, HWUI फ़्रेम बार, लाइव WebView हेडर, TalkBack और स्क्रीन रिकॉर्डिंग की जाँच नहीं हो सकी। कोई झूठा PASS नहीं लिखा गया है।)*

- **तारीख़:** 2026-12-21
- **भूमिका:** स्वतंत्र QA इंजीनियर (P1 होम + P2 शीट/Translate/Reader/Zoom/Shield + P3 डेस्कटॉप/मोबाइल/Site Settings)
- **कुल बिंदु:** **61**

## सारांश तालिका (तीनों फेज़ की गिनती)

| खंड | बिंदु सीमा | कुल | PASS (स्टैटिक/कोड) | FAIL (ईमानदार कमी) | NOT RUN |
|---|---|---:|---:|---:|---:|
| 1. बिल्ड, गार्ड और डेटा-सुरक्षा | 1–12 | 12 | 8 | 1 | 3 |
| 2. फेज़ 1 — होम (सुधार 1) | 13–24 | 12 | 9 | 0 | 3 |
| 3. फेज़ 2 — शीट (सुधार 2) | 25–39 | 15 | 12 | 1 | 2 |
| 4. फेज़ 3 — डेस्कटॉप/मोबाइल (सुधार 3) | 40–54 | 15 | 8 | 0 | 7 |
| 5. तीनों मिलकर (क्रॉस-इफ़ेक्ट) | 55–61 | 7 | 6 | 0 | 1 |
| **कुल योग** | **1–61** | **61** | **43** | **2** | **16** |

> **इस राउंड में पकड़ा और ठीक किया गया दोष (M52):**
> - **बिंदु #10 (`PageActionsSheet.kt`):** `PageActionsSheet` composable **227 लाइन** का था (>200 सीमा)। `rememberTranslateRowText` और `launchReaderExtraction` helper निकालकर **184 लाइन** किया गया (फाइल: **416 non-blank लाइन**, string/comment-aware balance `OK`, `guardrails.sh` **6/6 PASS**)।

## सभी FAIL बिंदुओं का विवरण (जो खुले हैं)

| बिंदु # | क्या टूटा / बाकी है | फाइल | क्या किया / अगली स्थिति |
|---:|---|---|---|
| **10** | P1–P3 की सभी बदली/नई फाइलें अब सीमा में हैं (`PageActionsSheet` **227→184 लाइन**, fixed **M52**), पर **पुरानी अछूती फाइलें** सीमा से ऊपर हैं: **2 फाइलें >500 non-blank** (`TabStripDragState.kt` 774, `SearchEngineReorderList.kt` 693) और **5 composables >200 लाइन** (`SearchOverlay` 429, `CleanVideoPlayerOverlay` 350, `ReorderableSearchEngineRow` 258, `TabStripDragOverlays` 253, `WorkspacesOverviewScreen` 211)। | `TabStripDragState.kt`, `SearchEngineReorderList.kt`, `SearchOverlay.kt`, `CleanVideoPlayerOverlay.kt`, `TabStripDragOverlays.kt`, `WorkspacesOverviewScreen.kt` | जाँच के दौरान अछूते पुराने कोड को बिना पूछे नहीं छेड़ा गया; `PageActionsSheet` (जो P2/P3 का हिस्सा था) **ठीक कर दिया गया**। |
| **30** | Reader में पूरा पेज, Light/Sepia/Dark थीम, A−/A+ फ़ॉन्ट %, Serif/Sans टॉगल, Settings गियर और मूल पेज की सुरक्षित वापसी मौजूद है — लेकिन **`autoReader` (ऑटो-रीडर) टॉगल/सेटिंग कोड या `strings.xml` में कहीं मौजूद नहीं है**। | `ReaderOverlay.kt`, `strings.xml` | सत्यापन में नई सुविधा जोड़ना मना है, इसलिए ईमानदारी से **FAIL** दर्ज किया गया (कोड में `autoReader`/`AutoReader`/`auto_reader` = **0 hit**)। |

## ईमानदार डिज़ाइन/व्यवहार नोट्स (छिपाया नहीं गया)
- **बिंदु #26 (ज़ूम स्लाइडर):** P2 में शीट के अंदर का स्लाइडर हटाकर `OpenZoomBanner` रखा गया है, जो शीट बंद करके लाइव फ़्लोटिंग `PageZoomBanner` खोलता है (इसलिए इसे `NOT RUN` दर्ज किया गया)।
- **बिंदु #48 (टैब आइसोलेशन):** `PageDesktopOverrides` मेमोरी-ओनली `(tabId, urlKey)` पर है — दूसरी साइट पर नेविगेट करने, टैब बंद करने या ऐप रीस्टार्ट करने पर साफ़ हो जाता है, और टैब B को टैब A का विकल्प नहीं दिखता। दूसरे टैब पर सिर्फ़ झाँककर लौटने पर टैब A का विकल्प मिटाया नहीं जाता।
- **पुराने डेटा:** `site_desktop_mode` की पुरानी पंक्तियाँ नहीं मिटाई गईं; डेटाबेस `VERSION = 22` और `BackupFileCodec.VERSION = 1` अपरिवर्तित हैं।

---

## बिंदु-दर-बिंदु जाँच (1–61)

### 1. बिल्ड, गार्ड और डेटा-सुरक्षा (1–12)
1. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: `bash ./gradlew :app:lintDebug` (`java`/`gradle` अनुपस्थित)।
2. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: `bash ./gradlew assembleDebug assembleRelease` (APK साइज़ उपलब्ध नहीं)।
3. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: `bash ./gradlew testDebugUnitTest` (डिवाइस/JVM रन उपलब्ध नहीं)।
4. **PASS**: `python3 tools/check_invariants.py` (`INV_EXIT=0`, 23/23 invariants), `python3 tools/file_size_ratchet.py` (`RATCHET_EXIT=0`), `bash tools/guardrails.sh` (`GUARD_EXIT=0`, 6/6 PASS)।
5. **PASS** *(स्टैटिक)*: `PageCoverTest` बनाम `BrowserUiState` → `BrowserUiState_FIELDS=100`, `MISSING=[]`। (रनटाइम टेस्ट `NOT RUN — NO_ANDROID_TOOLCHAIN`.)
6. **PASS** *(स्टैटिक)*: `SettingKeys` कुल **35** = `PORTABLE_SETTINGS` (**26**) + `SERVICE_SETTINGS` (**9**), `UNCOVERED=[]` (`BackupData.kt` + `BackupRepositoryTest.kt` में दोनों मौजूद)।
7. **PASS**: `AppDatabase.VERSION = 22`, `migrations=15`, नवीनतम स्कीमा `app/schemas/.../22.json` (`23.json` नहीं है)।
8. **PASS**: `BackupFileCodec.VERSION = 1`।
9. **PASS**: `grep -rnE '\b(BrowserTab|titleMd|FestiveClock)\b' app/src` → **`EMPTY`**।
10. **FAIL** *(आंशिक रूप से ठीक — M52)*: `PageActionsSheet` **227 → 184 लाइन** (फाइल `416` non-blank) कर दिया गया; पर ऊपर सूचीबद्ध **2 पुरानी अछूती फाइलें (>500)** और **5 पुराने अछूते composables (>200)** अभी भी बड़े हैं। अन्य P1/P2/P3 माप: `HomeCollapsingHeader` 121, `HomeScreen` 55, `HomeScrollableContent` 133, `PageTranslateSheet` 116, `SiteShieldSheet` 147, `ReaderOverlay` 114, `ReaderAppearanceSheet` 172, `PageZoomBanner` 108।
11. **PASS**: `strings.xml` **EN = 733** (`725 <string>` + `8 <plurals>`) · `values-ru/strings.xml` **RU = 733** (`725 <string>` + `8 <plurals>`), `ONLY_EN=[]`, `ONLY_RU=[]`।
12. **PASS** *(स्टैटिक डेटा-सुरक्षा)*: `git revert` पर **डेटा सुरक्षित रहेगा** क्योंकि `AppDatabase.VERSION=22` और `BackupFileCodec.VERSION=1` अपरिवर्तित हैं। *(नोट: workspace में `.git` न होने से वास्तविक `git revert` कमांड `NOT RUN`।)*

### 2. फेज़ 1 — होम (13–24)
13. **PASS** *(कोड)*: `HomeScreen.kt` `LazyVerticalGrid` + `HomeCollapsingHeader` (188dp → 52dp sticky, कभी गायब नहीं)। *(विजुअल रन `NOT RUN`.)*
14. **PASS** *(कोड)*: `HOME_HEADER_SNAP_THRESHOLD = 0.5f`, `LaunchedEffect` में `animateScrollToItem` + `computeHomeHeaderSnapOffsetPx` (कोई bounce spring नहीं)।
15. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: 8 या कम बुकमार्क पर स्क्रॉल न होना वास्तविक स्क्रीन ऊँचाई और दिख रहे कार्ड्स (Tutorial/Privacy/Feedback) पर निर्भर है; कोड में `COLLAPSED_COUNT = 2 * 4 = 8` सही है।
16. **PASS** *(कोड)*: `contentPadding.top = topBarOffset + HOME_HEADER_EXPANDED_HEIGHT_DP.dp + 14.dp`, GPU-scaled `scaleY` बैक़ड्रॉप + ठोस `topPadding` spacer (शीर्षक ढकता नहीं)।
17. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: स्क्रॉल झटका / HWUI bars (डिवाइस/रिकॉर्डिंग अनुपस्थित)।
18. **PASS** *(कोड)*: `HomeFavoritesSection.kt`: `COLLAPSED_COUNT = 8`, `shown = if (isExpanded) favorites else favorites.take(8)`, `favorites.size > 8` पर Show-all/Show-less।
19. **PASS** *(कोड)*: `HomeFavoritesSection.kt:90-92`: `if (favorites.isEmpty()) AddFavoriteDial(...)`।
20. **PASS** *(कोड)*: `PageActionsSheetRows.kt:119-133`: Default browser पंक्ति `page_actions_settings` के ठीक ऊपर; `shouldShowDefaultBrowserRow(isDefaultBrowser) = isDefaultBrowser == false`।
21. **PASS** *(कोड)*: `null` और `true` दोनों पर `false` — पहले फ्रेम में फ्लैश नहीं (`shouldShowDefaultBrowserRow_onlyShowsWhenExplicitlyFalse` टेस्ट मौजूद)।
22. **PASS** *(कोड)*: `HomeScreen.kt` `isPreview` पथ `HomePreviewHeader` + `HomePreview.homePreviewState` उपयोग करता है। *(विजुअल चेक `NOT RUN`.)*
23. **PASS** *(कोड)*: `rememberLazyGridState()` (`rememberSaveable`) + `derivedStateOf` `collapseFraction` — रोटेशन पर साथ restore। *(डिवाइस रोटेशन `NOT RUN`.)*
24. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: डार्क/लाइट, फ़ॉन्ट स्केल 1.3–2.0, डॉक ऊपर/नीचे, नॉच विजुअल मैट्रिक्स।

### 3. फेज़ 2 — शीट (25–39)
25. **PASS** *(कोड)*: `PageActionsSheet.kt` में सभी एक्शन पंक्तियाँ व बॉटम टूलबार बटन `dismissWith { ... }` कॉल करते हैं।
26. **NOT RUN — डिज़ाइन अंतर**: शीट में इनलाइन ज़ूम स्लाइडर के बजाय `OpenZoomBanner` है जो शीट बंद करके लाइव `PageZoomBanner` खोलता है।
27. **PASS** *(कोड)*: `rememberSheetDismisser` सिंगल-शॉट डबल-क्लिक गार्ड चारों शीट्स (`PageActionsSheet`, `PageTranslateSheet`, `SiteShieldSheet`, `ReaderAppearanceSheet`) में जुड़ा है।
28. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: स्क्रीन रिकॉर्डिंग उपलब्ध नहीं। *(स्टैटिक कोड में `ActiveSheet` mutually exclusive है + `activeSheet_flagsAreMutuallyExclusiveAcrossTransitions` टेस्ट मौजूद।)*
29. **PASS** *(कोड)*: `PageTranslateDialog.kt` — कंटेंट-साइज़्ड `ModalBottomSheet(skipPartiallyExpanded = true)`, `dismissWith { onTranslate(targetLang, true) }`, और अनुवाद के बाद `translate_show_original` बटन।
30. **FAIL**: Reader पूरा पेज, थीम (Light/Sepia/Dark), A−/A+, Serif/Sans फ़ॉन्ट, Settings गियर और बिना रीलोड वापसी मौजूद है — **पर `autoReader` (ऑटो-रीडर) सुविधा/टॉगल कोड में नहीं है**।
31. **PASS** *(कोड)*: `WebViewPool.createReaderWebView` टैब का `profileName` जोड़ता है (incognito डिफ़ॉल्ट प्रोफ़ाइल नहीं छूता), `javaScriptEnabled = false` रखता है और `applyWebPrefs` से ज़ूम लागू करता है।
32. **PASS** *(कोड)*: `PageZoomBanner.kt` एकल स्रोत `SiteZoomStore.shared.resolveForUrl` का उपयोग करता है, `PageLayer.ZoomBanner` से थंबनेल में नहीं आता, और कोई auto-dismiss टाइमर नहीं है। *(लाइव ड्रैग `NOT RUN`.)*
33. **PASS** *(कोड)*: `SiteShieldSheet.kt` — शीट बंद होकर पैनल खुलता है, सिर्फ़ ऐप विकल्प, टॉगल के बाद ईमानदार `shield_reload_hint` + `shield_reload_button`।
34. **PASS** *(कोड)*: दोनों (`SiteShieldSheet` व `HomePrivacyCard`) एक ही `uiState.blockedAdsCount` + `uiState.blockedTrackersCount` दिखाते हैं और `shield_total_stats_note` कुल आँकड़ों की स्पष्ट सूचना देता है। *(विजुअल ओवरलैप `NOT RUN`.)*
35. **PASS** *(कोड)*: `isAiCurrentlyWorking` चेक और auto-dismiss पाँचों सतहों (`PageActionsSheetHost`, `TranslateSheetHost`, `ReaderOverlay`, `PageZoomBannerHost`, `ShieldSheetHost`) में मौजूद।
36. **PASS** *(कोड)*: `WebViewContainerHost.kt` में `isPullPillBlockedFor` और `swipeRefresh.applyPageCoverage(isPageCoveredByOverlay(uiState))` दोनों जुड़े हैं।
37. **PASS** *(कोड)*: `BackAction.kt:65-93` क्रम (`CleanPlayer > ReaderSheet > Reader > Tutorial > Feedback > Folder > Translate/Shield > InsecureHttp > BlockedAd > ... > FullscreenCustomView > isPageFullscreenActive > PageActionsSheet > ZoomBanner > Menu > SearchHistory > Overlay > GoBack`); `FindInPageHost.kt:59` `!isReaderVisible` जाँचता है।
38. **PASS** *(कोड)*: चारों शीट्स की जड़ पर `paneTitle` मौजूद। *(TalkBack रनटाइम `NOT RUN`.)*
39. **PASS** *(कोड)*: पंक्तियाँ/बटन `heightIn(min = 48.dp)` / `size(48.dp)` / `heightIn(min = 52.dp)`। *(डार्क/लाइट रेंडर `NOT RUN`.)*

### 4. फेज़ 3 — डेस्कटॉप/मोबाइल (40–54)
40. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: 3 साइट प्रकारों पर लाइव मोबाइल → डेस्कटॉप → मोबाइल।
41. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: लाइव `navigator.userAgentData.mobile == false` (कोड: `UserAgentMetadataProvider.toDesktop` `.setMobile(false)` सेट करता है)।
42. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: नेटवर्क हेडर `Sec-CH-UA-Mobile: ?0` / `Sec-CH-UA-Platform` echo या `chrome://inspect` सबूत।
43. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: लाइव `Sec-CH-UA` और वाइड-व्यू रेंडर (कोड में `"Android WebView"` हटाया जाता है और `useWideViewPort`/`loadWithOverviewMode` सेट होते हैं)।
44. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: लाइव `m.` रीडायरेक्ट लूप जाँच (कोड: `preRedirectUrl` + `isMobileRedirectPair` + `loadUrl(preRedirect)` + यूनिट टेस्ट)।
45. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: `getCurrentWebViewPackage` वर्ज़न (डिवाइस अनुपस्थित)।
46. **PASS** *(कोड)*: `resolveDesktopMode` + `precedenceTruthTable_matchesExactOrder` यूनिट टेस्ट।
47. **PASS** *(कोड)*: चारों संयोजन में `pageOverride` को `workspaceDesktop` से ऊपर रखा गया (`workspaceToggleNeverBlocksPageChoiceInEitherDirection`)।
48. **PASS** *(कोड + ऊपर का आइसोलेशन नोट)*: `PageDesktopOverrides` केवल मेमोरी में है; `navigateToUrl`/`resetToHome`/`forgetTabCaches` पर साफ़ होता है और ऐप रीस्टार्ट पर याद नहीं रहता।
49. **PASS** *(कोड)*: `SiteDesktopMode.kt` OkHttp PSL `topPrivateDomain()` इस्तेमाल करता है; `Workspaces.setTabWebPrefs` ग्लोबल DB नियम नहीं लिखता (`siteDesktopModeUsesPslNotDotTrimming`)।
50. **PASS** *(कोड)*: `DesktopModeExemptions.isExempt` Google साइन-इन और संवेदनशील/बैंक डोमेन को रोकता है और UI में `page_actions_desktop_exempt` दिखाता है।
51. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: लॉगिन के बाद मोड बदलने पर लाइव कुकी/हिस्ट्री जाँच (कोड में WebView सुरक्षित रहता है और कुकी/हिस्ट्री क्लियर नहीं होती)।
52. **PASS**: `TabMenuSiteSettings.kt` में `SiteZoomRow`/`desktop`/`Desktop`/`zoom`/`Zoom`/`tab_context_user_agent`/`tab_context_zoom` = **0 hit**; Ad blocking, JavaScript, Back और सारांश साफ़ बचे हैं। (`TabContextMenuSections.TabMenuWebPrefsRows` अछूता है।)
53. **PASS** *(स्टैटिक)*: अनाथ `SiteZoomRow` = **0**, `check_invariants.py` Unused Imports **PASS**। *(Gradle `lintDebug` `NOT RUN`.)*
54. **PASS** *(कोड)*: `PageActionsSheet.kt` में `onToggleDesktopUa` `dismissWith { SetTabWebPrefs(...) }` करता है; `WorkspaceWebPrefs.kt` `loadUrl` या `reload()` में से सिर्फ़ एक चलाता है।

### 5. तीनों मिलकर — क्रॉस-इफ़ेक्ट (55–61)
55. **NOT RUN — `NO_ANDROID_TOOLCHAIN`**: तीनों फेज़ का लाइव एक साथ इंटरैक्शन। *(स्टैटिक गार्ड 6/6 PASS।)*
56. **PASS** *(स्टैटिक)*: टैब/वर्कस्पेस/इनकॉग्निटो/डॉक/एड्रेस बार/AI ओवरले और `TabMenuWebPrefsRows` अक्षुण्ण हैं; सभी 23 invariants PASS।
57. **PASS** *(कोड)*: `HomeScreen.kt` में Tutorial, PrivacyProtectionCard, FeedbackPromptCard और HomeFooterCredit चारों मौजूद। *(लाइव टैप `NOT RUN`.)*
58. **PASS** *(स्टैटिक)*: `BackupFileCodec.VERSION=1`, `SettingKeys` **26+9=35** में कोई नई key नहीं घुसी। *(डिवाइस export/import `NOT RUN`.)*
59. **PASS**: `AppDatabase.VERSION = 22` (`migrations=15`, कोई `23.json` नहीं) — पुराने APK पर डेटा सुरक्षित।
60. **PASS**: नए यूनिट टेस्ट **19 `@Test`** (`HomeCollapsingHeaderLogicTest`: 3 + `PageActionsSheetLogicTest`: 9 + `DesktopModePolicyTest`: 7) + विस्तारित `WorkspaceWebPrefsTest` (13), `TabContextMenuSiteActionsTest` (15), `TabCoordinatorWorkspaceTest` (24) — कोई पुराना टेस्ट हटाया नहीं गया।
61. **PASS**: हर न हो सकने वाला बिंदु और अंतर साफ़-साफ़ `NOT RUN` / `FAIL` के रूप में लिखा गया है।

---

## GitHub अपलोड के लिए बदली / नई फाइलों की पूरी सूची (रास्ते सहित)
*(इस राउंड की zip: **`navai_master_verified_files_20261221.zip`** — इसमें P3 की सभी बदली/नई फाइलें + M52 सुधार वाली `PageActionsSheet.kt` + सभी 4 रिपोर्ट शामिल हैं।)*

1. `app/src/main/java/com/jestk/browser/engine/DesktopModePolicy.kt` *(नई — P3)*
2. `app/src/main/java/com/jestk/browser/ai/SensitiveDomainGuard.kt`
3. `app/src/main/java/com/jestk/browser/engine/SiteDesktopMode.kt`
4. `app/src/main/java/com/jestk/browser/engine/TabProfiles.kt`
5. `app/src/main/java/com/jestk/browser/engine/NestedWebView.kt`
6. `app/src/main/java/com/jestk/browser/engine/WorkspaceWebPrefs.kt`
7. `app/src/main/java/com/jestk/browser/engine/WebViewClientHooks.kt`
8. `app/src/main/java/com/jestk/browser/engine/JestkWebViewClient.kt`
9. `app/src/main/java/com/jestk/browser/ui/views/WebViewClientBinder.kt`
10. `app/src/main/java/com/jestk/browser/ui/viewmodel/tabs/Workspaces.kt`
11. `app/src/main/java/com/jestk/browser/ui/viewmodel/tabs/PageEvents.kt`
12. `app/src/main/java/com/jestk/browser/ui/viewmodel/tabs/TabClosing.kt`
13. `app/src/main/java/com/jestk/browser/ui/navigation/TabPill.kt`
14. `app/src/main/java/com/jestk/browser/ui/navigation/TabMenuSiteSettings.kt`
15. `app/src/main/java/com/jestk/browser/ui/overlays/PageActionsSheet.kt` *(इस राउंड में भी सुधारी — **M52**: 227→184 लाइन)*
16. `app/src/main/java/com/jestk/browser/ui/overlays/PageActionsSheetRows.kt`
17. `app/src/main/res/values/strings.xml`
18. `app/src/main/res/values-ru/strings.xml`
19. `app/src/test/java/com/jestk/browser/engine/DesktopModePolicyTest.kt` *(नई — P3)*
20. `app/src/test/java/com/jestk/browser/engine/WorkspaceWebPrefsTest.kt`
21. `app/src/test/java/com/jestk/browser/ui/navigation/TabContextMenuSiteActionsTest.kt`
22. `app/src/test/java/com/jestk/browser/ui/viewmodel/TabCoordinatorWorkspaceTest.kt`
23. `VERIFY_MASTER_REPORT_HINDI.md` *(नई — इस राउंड की मास्टर रिपोर्ट)*
24. `WORKLOG.md` *(अद्यतन)*
25. `MEMORY.md` *(अद्यतन)*
26. `MISTAKES.md` *(अद्यतन — M52 जोड़ा)*
