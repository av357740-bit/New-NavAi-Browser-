# NAVAI Phase 2 (`NAVAI_P2_VERIFY`) — स्वतंत्र QA रिपोर्ट (हिंदी)

> **Toolchain Status:** **`NOT RUN — NO_ANDROID_TOOLCHAIN`** (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` उपलब्ध नहीं हैं)।
> कोई भी Gradle build, lint, APK, unit test execution, या device/TalkBack/recording PASS नहीं लिखा गया है।

## इस QA पास में पकड़ी गई और ठीक की गई 4 असली ग़लतियाँ (M46–M49)
1. **M46 (CRITICAL Test Bug):** `PageActionsSheetLogicTest.kt` में `stepSiteZoom(250, 5) == 250` लिखा था जबकि `SiteZoomPolicy.MAX_PERCENT = 200` है। इसे `200` किया गया (`175→200`, `200→200`, `250→200`) और सभी 6 `ActiveSheet` states पर transition mutual-exclusion टेस्ट जोड़ा गया।
2. **M47 (Double-Click Guard):** `PageActionsSheet`, `PageTranslateSheet`, `SiteShieldSheet`, और `ReaderAppearanceSheet` में तेज़ी से दो बार क्लिक करने पर `after()` दोबारा चल सकता था। अब `PageActionsBottomToolbar.kt` में `rememberSheetDismisser` single-shot guard जोड़कर चारों शीटों में लगाया गया।
3. **M48 (Translate Auto-Dismiss):** `PageTranslateDialog.kt` में अनुवाद शुरू (`onTranslate`) करने पर शीट बंद नहीं होती थी (§5)। अब `dismissWith { onTranslate(targetLang, true) }` से शीट तुरंत बंद होती है।
4. **M49 (Zoom Banner Dock Clearance):** `PageZoomBannerHost` के नीचे केवल `navigationBarsPadding()` था, जिससे वह Dock के पीछे छुप सकता था। अब `uiState.isDockShown()` होने पर `LocalDockBottomChrome.current + 8.dp` का clear offset जोड़ा गया है।
- अतिरिक्त hardening: `SiteZoomEngine.kt` के `broadcastSiteZoom` में `readerView.url` खाली होने पर pooled tab URL का fallback जोड़ा गया।

## 12-अनुभाग QA स्थिति तालिका

| # | अनुभाग | स्थिति | सबूत / टिप्पणी |
|---|---|---|---|
| 1 | बिल्ड और गार्ड | **PARTIAL (Static PASS / Build NOT RUN)** | `guardrails.sh` **6/6 PASS** (`VERSION=22`), `BackupData` **26+9=35**, `BANNED=EMPTY` (`titleMd`/`BrowserTab`/`FestiveClock`)। Gradle `lintDebug`/`assembleDebug`/`assembleRelease`/`testDebugUnitTest`: **`NOT RUN — NO_ANDROID_TOOLCHAIN`** |
| 2 | शीट खुद बंद होती है + double-click | **STATIC PASS (Device NOT RUN)** | सभी actions `rememberSheetDismisser` (`hide → wait → !isVisible → onClosed → after` + single-shot double-click guard) से wired। नोट: Phase 2 में Page Zoom row शीट बंद करके लाइव `PageZoomBanner` खोलता है (इनलाइन स्लाइडर की जगह); यदि पुरानी शीट-खुली-रहे अपेक्षा चाहिए हो तो फेज़ 3 में निर्णय लें |
| 3 | एक समय में एक सतह & Back | **STATIC PASS (Recording NOT RUN)** | `ActiveSheet` sealed class + `BackAction.kt` (`ReaderSheet > Reader > Feedback/Folder/Translate/Shield > ... > PageActionsSheet > ZoomBanner`)। Screen recording: **`NOT RUN — NO_ANDROID_TOOLCHAIN`** |
| 4 | AI सुरक्षा-गार्ड | **STATIC PASS (Device NOT RUN)** | `isAiCurrentlyWorking` सभी 5 नई सतहों (`PageActionsSheetHost`, `TranslateSheetHost`, `ShieldSheetHost`, `PageZoomBannerHost`, `ReaderOverlay`) पर; `PageCoverage.kt` & `WebViewContainerHost.kt` दोनों में pull-pill block जुड़ा |
| 5 | Translate | **STATIC PASS (Device NOT RUN)** | Compact half-sheet, अब `onTranslate` भी `dismissWith` से बंद होता है (M48), `Show Original`, Google web fallback, वास्तविक `Never translate site/lang` switches |
| 6 | Reader | **STATIC PASS (Device NOT RUN)** | Profile-aware `WebViewPool.createReaderWebView` (incognito अलग profile) + `R.id.web_prefs` tag + `readerWebViews` zoom broadcast (blank URL fallback सहित), `!isReaderVisible` in `isFindBarShown()`, failure message strings। **ईमानदार नोट:** इस ऐप में Auto-Reader toggle/feature मौजूद नहीं है (इसलिए नक़ली toggle नहीं जोड़ा गया) |
| 7 | Page Zoom | **STATIC PASS (Device NOT RUN)** | `PageZoomBannerHost` + `PageLayer.ZoomBanner` (thumbnail से बाहर), `LocalDockBottomChrome` clearance (M49), single-source `SiteZoomStore.resolveForUrl`, `SiteZoomPolicy.MAX_PERCENT = 200` (M46 fixed), no pill auto-dismiss timeout |
| 8 | शील्ड | **STATIC PASS (Device NOT RUN)** | `SetSiteBlocking(reload = false)` + non-forced `"Reload to apply"`, first-frame `isSiteAllowlisted`, total blocked stats स्पष्ट रूप से Home Privacy Card से मेल खाते हुए |
| 9 | पहुँच-योग्यता और रूप | **STATIC PASS (TalkBack NOT RUN)** | `paneTitle` चारों `ModalBottomSheet` roots पर (`page_actions_sheet`, `translate_sheet`, `site_shield_sheet`, `reader_appearance_sheet`), ≥48dp targets, zero extra borders/shadows। TalkBack / fontScale 2.0 device check: **`NOT RUN — NO_ANDROID_TOOLCHAIN`** |
| 10 | टेस्ट | **STATIC PASS (Execution NOT RUN)** | `PageActionsSheetLogicTest` (M46 fixed + transition mutual-exclusion), `ResolveBackPressTest`, `PageCoverTest`, `FindInPageBarPreviewTest`, `SiteAllowlistEventsTest` — कोई टेस्ट हटाया नहीं। **नोट:** Compose UI `waitUntil { ...isEmpty() }` व hand-off integration test अभी जुड़े नहीं हैं क्योंकि Android/Robolectric toolchain उपलब्ध नहीं है |
| 11 | कुछ और न टूटे | **STATIC PASS (Device NOT RUN)** | `EN=723 / RU=723 (DIFF=[])`, `FLAG_MUTATIONS=EMPTY`, Phase 1 header/bookmark/Default browser row और DB `VERSION=22` सुरक्षित |
| 12 | रिपोर्ट और Zip | **DONE** | `VERIFY_REPORT_HINDI.md`, `MEMORY.md`, `MISTAKES.md` (M46–M49), `WORKLOG.md`, `navai_p2_verified_files_20261221.zip` |
