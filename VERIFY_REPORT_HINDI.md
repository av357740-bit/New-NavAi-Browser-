# NavAI Browser — VERIFY REPORT v7 (गहरी स्वतंत्र जाँच + सुधार)

> ईमानदारी नियम: इस कंटेनर में Android toolchain (`java`, `javac`, `gradle`, `adb`) उपलब्ध नहीं है (`NO_ANDROID_TOOLCHAIN`)। इसलिए Gradle build, APK साइज, असली फोन टेस्ट और लाइव `serviceonline.bihar.gov.in` TLS टेस्ट को स्पष्ट रूप से **NOT RUN** लिखा गया है — कोई फ़र्ज़ी टिक नहीं है।

---

## A. डीप ऑडिट में पकड़े गए और ठीक किए गए असली बग (जो प्रॉम्प्ट से बाहर खुद खोजे गए)

1. **`PageCoverTest.kt` (CI बिल्ड/टेस्ट ब्रेकर):** V7 में `PageLayer.PullActionPill` और `BrowserUiState` के `isPageFullscreen`/`isPullPillVisible` जोड़े गए थे, लेकिन `PageCoverTest.kt` अपडेट नहीं हुआ था। इससे exhaustive `when (layer)` कम्पाइल फ़ेल और `everyFieldOfTheUiStateWasCheckedForALayer` टेस्ट फ़ेल होता। **ठीक किया गया** (`MISSING_IN_PAGE_COVER_TEST: []`, `EXTRA_IN_PAGE_COVER_TEST: []`, 22/22 `PageLayer` मैच)।
2. **`isPageFullscreen` लीक बग:** Home, Search, History, Tab Grid, Settings, Downloads, Overlay, Certificate Error, Video Fullscreen, Clean Video Player और दूसरे टैब पर स्विच करने पर `isPageFullscreen` साफ़ नहीं हो रहा था, जिससे सिस्टम बार छुपे रहते और डॉक गायब रह सकता था। **ठीक किया गया:** `BrowserUiState.isPageFullscreenActive` गार्ड जोड़ा और सभी 7 उपभोक्ताओं (`SystemBarsEffects`, `PageViewportInsets`, `DockChrome`, `DockHost`, `BackAction`, `FindInPageHost`, `AppNotificationPills`, `WebViewContainer`) को उस पर शिफ्ट किया; साथ ही `OverlayEventHandler`, `MediaEventHandler`, `CertificateErrors`, `TabActivation`, `TabOpening` में स्पष्ट रीसेट जोड़ा।
3. **`FindInPageHost.kt` ओवरलैप और Back बग:** Find-in-Page खुला होने पर ⛶ Fullscreen चालू करने से Find bar स्क्रीन के नीचे खुला रहता था और Back दबाने पर Fullscreen के बजाय Find bar बंद होता था। **ठीक किया गया** (`!isPageFullscreenActive` + `findInPageTabId = null`)।
4. **`AppNotificationPills.kt` फ़्लोटिंग ऑफ़सेट बग:** Page fullscreen के दौरान डॉक छुपा होने पर भी "Added to favorites" पिल हवा में डॉक की ऊँचाई पर दिखती थी। **ठीक किया गया** (`effectiveBottomBarVisible = isBottomBarVisible && !uiState.isPageFullscreenActive`)।
5. **बुकमार्क डुप्लीकेट रेस और केस-सेंसिटिविटी (`FavoriteRepositoryImpl.kt`, `PageFavoriteState.kt`):** तेज़ी से दो बार ★ खींचने पर Room Flow अपडेट से पहले दो रो इन्सर्ट हो सकती थीं और `HTTPS://` जैसा केस अलग URL गलत नॉर्मलाइज़ होता था। **ठीक किया गया:** `Mutex` + `normalizeFavoriteUrl(..., ignoreCase = true)`।
6. **Pull-down gesture एज-केस (`JestkSwipeRefreshLayout.kt`):**
   - रोटेशन/रीसाइज़ पर अटका हुआ पिल रोकने के लिए `onSizeChanged` रीसेट जोड़ा।
   - मल्टी-टच/पिंच-ज़ूम (`ACTION_POINTER_DOWN` व `pointerCount > 1`) पर पिल को स्थायी रूप से कैंसल (`cancelCurrentGesture = true` को `resetStateOnly()` के बाद) किया ताकि गलती से एक्शन न चले।
   - `ACTION_UP` पर `SELECTING` होने पर WebView के नीचे गलती से लिंक क्लिक रोकने के लिए `MotionEvent.ACTION_CANCEL` (सिंथेटिक, `recycle()` सहित) फ़ॉरवर्ड किया।
   - `ACTION_MOVE`/`ACTION_UP` में लाइव `isPullBlocked` चेक और `lastObservedRawY` फ़ॉलबैक जोड़ा।
7. **`WebViewContainerHost.kt` ↔ `WebViewContainer.kt` सिंक गैप:** `cleanPlayerVideoId != null` दोनों जगह जोड़ा, `WebViewContainer.isPullAllowed` में `!uiState.isVideoPlaying` जोड़ा, और `updateSwipeRefreshHost` के `isBlocked` लैम्ब्डा में लाइव `isAiTouchLockActive()` चेक जोड़ा।
8. **`ResolveBackPressTest.kt`:** सक्रिय page fullscreen और Home/TabGrid पर stale `isPageFullscreen` के 3 नए यूनिट टेस्ट जोड़े।

---

## B. गेट 1–8 सत्यापन तालिका (सबूत सहित)

| गेट | जाँच | स्थिति | प्रमाण |
|---|---|---|---|
| **1. Build Gate** | `bash ./gradlew assembleDebug assembleRelease` | **NOT RUN — NO_ANDROID_TOOLCHAIN** | `which java javac gradle adb` खाली |
| **1. Build Gate** | `tools/check_invariants.py` व `tools/file_size_ratchet.py` | **PASS (Static)** | दोनों `rc=0`, सभी 23 इनवेरिएंट पास, हर फ़ाइल ≤ 500 लाइन |
| **1. Build Gate** | APK साइज, Android 8 और असली फोन पर लॉन्च | **NOT RUN — NO_ANDROID_TOOLCHAIN** | GitHub Actions CI + असली डिवाइस आवश्यक |
| **1. Build Gate** | लाइसेंस फ़ाइलें नहीं, नई permission/dependency नहीं | **PASS (Static)** | `LICENCE_FILES_ROOT: []` |
| **2. Gesture Gate** | स्टेट मशीन (`IDLE/ARMED/SELECTING`), `±56dp` ज़ोन, `ACTION_CANCEL` on release, `onSizeChanged`, `ACTION_POINTER_DOWN`, 120dp नियम | **PASS (Static) / डिवाइस टेस्ट NOT RUN** | `JestkSwipeRefreshLayout.kt` (384 लाइन), `NestedWebView.kt:280` (`MAX_PTR_INITIAL_DOWN_Y_DP = 120f`); असली उँगली जेस्चर असली फोन पर जांचें |
| **3. Action Gate (★)** | `Mutex` + `ignoreCase` normalizer, Home/internal/incognito पर बंद/dimmed | **PASS (Static) / डिवाइस टेस्ट NOT RUN** | `FavoriteRepositoryImpl.kt`, `PageFavoriteState.kt`, `PullActionPill.kt` |
| **3. Action Gate (⟳)** | केवल `SELECTING` पर `ReloadTab`; plain pull पर auto-reload नहीं | **PASS (Static) / डिवाइस टेस्ट NOT RUN** | `JestkSwipeRefreshLayout.kt:116-120` no-op refresh listener |
| **3. Action Gate (⛶)** | डॉक/सिस्टम बार/FindInPage/AppNotificationPills/Back सभी `isPageFullscreenActive` का पालन करते हैं | **PASS (Static) / डिवाइस टेस्ट NOT RUN** | `ResolveBackPressTest.kt` + नीचे दी गई लाइन संख्याएँ |
| **4. Coverage Gate** | सामान्य, दूसरा, incognito, दूसरा workspace, popup टैब | **PASS (Static) / डिवाइस टेस्ट NOT RUN** | `tabId`/`isPullAllowed`/`onSizeChanged`/`onReset` रीसेट वायरिंग |
| **5. No-Regression** | पिल में `pointerInput`/clickable नहीं; AI touch-lock पर ब्लॉक; `PageCoverEffect` व `PageCoverTest` में रजिस्टर्ड; reduced-motion सपोर्ट | **PASS (Static)** | `PULL_PILL_POINTER_INPUT: []`, `PULL_PILL_REDUCED_MOTION: True`, `PageCoverEffect.kt:46`, `PageCoverTest.kt` 22/22 |
| **6. Strings / Theme** | EN/RU समता, शून्य missing `R.string.*`, कोई hard-coded hex नहीं | **PASS (Static)** | `EN_COUNT=628 RU_COUNT=628 EN_ONLY=[] RU_ONLY=[]`, `MISSING_R_STRING_REFS: []` (`android.R.string.ok` ही केवल मिला), `PULL_PILL_HEX_COLORS: []` |
| **7. Code-Health** | Dead `setOnChildScrollUpCallback` हटा; दोनों host फ़ंक्शन में callbacks; `isPageFullscreenActive` लाइनें; `PageLayer` रजिस्टर्ड | **PASS (Static)** | `DEAD_CHILD_SCROLL_CB_HITS: []`, `BAR_COLOR_SETTER_HITS: []`, `SSL_PROCEED_HITS: []` |
| **8. Report Gate** | `MEMORY.md`, `MISTAKES.md`, `MISTAKES_LOG.md`, `WORKLOG.md`, पूर्ण GitHub फ़ाइल सूची | **PASS** | सभी दस्तावेज़ अपडेट |

---

## C. सटीक लाइन संख्या प्रमाण (`grep` आउटपुट)

- `WebViewContainerHost.kt`:
  - `37: internal fun createSwipeRefreshHost(` → `69: installPullPillCallbacks(`
  - `112: internal fun updateSwipeRefreshHost(` → `135: installPullPillCallbacks(` + `137: isBlocked = { blocked || isAiTouchLockActive() },`
- `isPageFullscreenActive` उपभोक्ता:
  - `BrowserUiState.kt:194`
  - `SystemBarsEffects.kt:63`
  - `PageViewportInsets.kt:36`
  - `DockChrome.kt:41`
  - `DockHost.kt:102`
  - `FindInPageHost.kt:59`
  - `AppNotificationPills.kt:56`
  - `BackAction.kt:74`
  - `WebViewContainer.kt:206`
- `PageLayer` रजिस्ट्रेशन: `PageCoverEffect.kt:46` (`PullActionPill(PageCover.Pills, { it.isPullPillVisible })`)

---

## D. बिहार RTPS (`serviceonline.bihar.gov.in`) स्थिति (ईमानदारी से)

- सैंडबॉक्स से बाहरी नेटवर्क कनेक्शन ब्लॉक होने के कारण लाइव TLS जाँच **NOT RUN (egress blocked, `errno=104`)**।
- सुरक्षा नियम के अनुसार `handler.proceed()` **नहीं** जोड़ा गया (`SSL_PROCEED_HITS: []`)। `LoadFailureWebViewClient` और `CertificateErrorScreen` सटीक `SslError.primaryError` (untrusted chain / mismatch / expired) दिखाते हैं और संकीर्ण हेडर में `ActiveTabPill.kt` `Desktop` बैज को `<120dp` पर आइकन में बदलता है।

---

## E. सभी पिछले राउंड्स (V3 + V4 + Bridge v1.4.0 + Glow + V6 + V7 + RTPS) की दोबारा जाँच

| राउंड | स्थिति | सटीक प्रमाण |
|---|---|---|
| **V3 (ब्रांडिंग, CI, लाइसेंस, बड़े Composables)** | **PASS (Static)** | `NavAI`/`com.navai.browser`/`minSdk=26`/`targetSdk=36`, `LICENCE_FILES_ROOT: []`, `SettingsLicensesRows.kt` अनुपस्थित, `build.yml` (`bash ./gradlew`), `gradle-daemon-jvm.properties` (`toolchainVersion=17`), `home_hero_subtitle` मूल। **`SettingsAiSection` (363→121 अधिकतम लाइन) भी अब विभाजित।** |
| **V4 (32+5 टूल्स, Pause, सुरक्षा)** | **PASS (Static)** | `AiToolRegistry`: **37 टूल्स**, `AiStepLabelTable`: **38 लेबल** (`OVER_39: []`, `HAS_THINKING: False`, `TOOLS_MISSING_FROM_LABEL_TABLE: []`), ES5-safe JS (`[]`), `unsupported_tool`, `runWithPauseAwareTimeout`। |
| **Bridge v1.4.0 & Connected List** | **PASS (Static)** | `ping`/`pong` (stale `heartbeat` संदेश नहीं भेजा जाता), `callId`, `navai_*`, `tool_result`, `ok: false`, HTTP `201` + `status` फ़ॉलबैक, `readTimeout=0`/`pingInterval=25`, `socketConnectingOrOpen`, `bridge_connected`, `verifiedConnectorKeys`, `isConnectorConnectedAndWorking`, `touchActiveLastUsed` gated on `AiToolRouter.handle`। |
| **Bottom Working Glow (GIF → WebP)** | **PASS (Static)** | `app/src/main/res/raw/navai_working_glow.webp` (`589,654` बाइट), `AiConnectedGlow.kt` में `WORKING_GLOW_ALPHA = 0.80f`, `Alignment.BottomCenter`, केवल `AiSessionState.Working`। |
| **V6 (Android 15/16, F1–F10)** | **PASS (Static)** | `gradle.properties` (`-Xmx4g`/`-Xmx3072m`/`parallel=false`), `specialUse` FGS + `stopWithTask="false"` + `3` WakeLock लॉग, `DomainIdentityOverrides` वायर, `AiQuestionController.ask` वायर, `AiActionTools.typeText` `scrollIntoView` + `300ms`, `AiActionOverlay` (`Animatable`+`spring`, `graphicsLayer`, `drawWithCache`, `hideFromAccessibility`, zero `BlurMaskFilter`), `AiStepStatusStrip` (`20dp`, `0.20f`, `1dp` hairline), `BAR_COLOR_SETTER_HITS: []`। |
| **V7 (Pull-Down Pill + RTPS + ActiveTabPill)** | **PASS (Static)** | `DEAD_CHILD_SCROLL_CB_HITS: []`, `PULL_PILL_POINTER_INPUT: []`, `PULL_PILL_HEX: []`, `ActiveTabPill` `BoxWithConstraints`, `SSL_PROCEED_HITS: []`, `PageCoverTest` `22/22` व `MISSING_IN_PAGE_COVER_TEST: []`, `EN/RU strings.xml` **`627/627`** (dead `ai_sheet_title` हटाई गई), `MISSING_APP_R_STRING_REFS: []`। |
| **नया मिला & ठीक किया गया (इस राउंड में)** | **2 सुधार** | (1) `values/strings.xml` + `values-ru/strings.xml` से unused `ai_sheet_title` हटाई (`627/627`), (2) `SettingsAiSection.kt` का 363-लाइन `@Composable` 4 छोटे composables (अधिकतम 121 लाइनें) में विभाजित किया। |
| **Gradle / APK / असली फ़ोन / लाइव RTPS** | **NOT RUN** | `NO_ANDROID_TOOLCHAIN` (`java`/`javac`/`gradle`/`adb` नहीं हैं) और सैंडबॉक्स नेटवर्क ईग्रेस ब्लॉक (`errno=104`)। |
