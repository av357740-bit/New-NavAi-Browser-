# NavAI Browser — पूर्ण प्लान रिपोर्ट (NAVAI_1 + NAVAI_3 + Final Sync)

> **बिल्ड / टेस्ट स्थिति:** **`NOT RUN — NO_ANDROID_TOOLCHAIN`** (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` इस कंटेनर में उपलब्ध नहीं हैं)। कृपया GitHub Actions पर `Build Android APKs` और `CI (Test & Lint)` चलाकर पुष्टि करें।

---

## §5 मुख्य चेकलिस्ट (`NAVAI_AI_STUDIO_FINAL_PROMPT.md`)

1. [x] `MEMORY.md`, `MISTAKES.md` (गिनती सहित M01–M41), और `WORKLOG.md` पढ़े व अपडेट किए।
2. [x] `NAVAI_MY_CHANGES_AND_FIXES.md` पढ़ा और उसके सभी 8 नियम माने (और 7 अटैच फ़ाइलें + `JestkApp.kt` का `State<Float>` रिग्रेशन फिक्स किया)।
3. [x] §1 की दसों grep-जाँचें चलाईं — सब हरीं (विस्तृत आउटपुट `VERIFY_REPORT_HINDI.md` में)।
4. [x] `NAVAI_1_PLAN` चेकलिस्ट बनाई और हर बिंदु की वास्तविक स्थिति लिखी।
5. [x] `NAVAI_2_VERIFY` के हर गेट पर सबूत दिया।
6. [x] `NAVAI_3_PLAN` चेकलिस्ट बनाई (Translate / Reader / Real CSS Page Zoom / Backup)।
7. [x] `NAVAI_4_VERIFY` के हर गेट पर सबूत दिया।
8. [x] जो कमियाँ मिलीं उसी समय ठीक कीं:
   - `app/src/main/java/com/jestk/browser/ui/JestkApp.kt:333` — `festiveFade: Float` → `State<Float>` + `import androidx.compose.runtime.State`।
   - `app/src/main/java/com/jestk/browser/engine/JestkWebViewClient.kt:265` — `SafeBrowsingResponse.backToSafety` पर `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1` गार्ड + `import android.os.Build`।
   - `settings.gradle.kts` — `foojay-resolver-convention` प्लगिन हटाया।
   - `.github/workflows/build.yml:59` व `.github/workflows/release.yml:65` — ABI splits में `'*universal*.apk'` को प्राथमिकता।
   - `README.md`, `LICENSE`, `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md` — उपयोगकर्ता के नए Prosto-मुक्त प्रोप्राइटरी संस्करण सिंक किए।
9. [ ] हर फिक्स के बाद `lintDebug` + `assembleDebug`/`assembleRelease` — **`NOT RUN — NO_ANDROID_TOOLCHAIN`**। (इसके स्थान पर `bash tools/guardrails.sh` [6/6 PASS], `python3 tools/file_size_ratchet.py` [EXIT 0], `python3 tools/room_migration_gate.py` [PASS] चलाए गए।)
10. [x] स्ट्रिंग्स दोनों भाषाओं में बराबर: `values/strings.xml` = **705**, `values-ru/strings.xml` = **705**, `plurals` = **8 / 8**, `MISSING_R_PLURALS: []`, `FORMAT_DIFF (excl formatted=false): []`।
11. [x] सभी 5 दस्तावेज़ (`README.md`, `LICENSE`, `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`) Prosto-मुक्त (`0` hits) और `LICENSE` प्रोप्राइटरी (कोई OSS टेक्स्ट नहीं)।
12. [x] बदली फ़ाइलों की पूरी सूची + `PLAN_REPORT_HINDI.md` + `VERIFY_REPORT_HINDI.md` + नई zip (`navai_changed_files_20261220.zip`) तैयार।

---

## NAVAI_1_PLAN — स्थिति सारांश

- [x] `PageActionsSheet` (Material 3 `ModalBottomSheet`, `skipPartiallyExpanded = true`, `WindowInsets.safeDrawing`, `paneTitle`, `dragHandle` hidden from a11y, कोई `TextField`/`imePadding()` नहीं, AI `Working` पर कंपोज़िशन से बाहर) — `ui/overlays/PageActionsSheet.kt`, `PageActionsSheetRows.kt` — **मौजूद**
- [x] `PageActionsBottomToolbar` (5 स्लॉट: Back, Bookmark, Exit → `RequestExitApp`, AI, Refresh/Stop; `≥48.dp`, `8.dp` गैप) — `ui/overlays/PageActionsBottomToolbar.kt`, `ui/JestkApp.kt` — **मौजूद**
- [x] `FavoritesScreen` (`ScreenType.FAVORITES`, workspace-filtered `LazyColumn`, `FavoritesEmptyState`, `48.dp` बटन) — `ui/screens/FavoritesScreen.kt`, `ui/app/AppOverlays.kt` — **मौजूद**
- [x] `DockLayout.DOCK_TOP` डिफ़ॉल्ट + एक-बार का `migrateDockLayoutDefaultOnce()` (`SettingKeys.DOCK_LAYOUT_DEFAULT_TOP_V1`) — `domain/model/BrowserSettings.kt`, `data/mapper/Mappers.kt`, `data/repository/SettingsRepositoryImpl.kt` — **मौजूद**
- [x] **Play Protect (§4):** `applicationId = "com.navai.browser"`, `signingConfigs.release` (v1+v2+v3, कोई debug fallback नहीं), SHA-256 पिन, `aapt dump permissions` प्रतिबंधित अनुमति चेक, और `build.yml`/`release.yml` में `'*universal*.apk'` प्राथमिकता — `app/build.gradle.kts`, `.github/workflows/{build,ci,release}.yml` — **मौजूद (FIXED)**
- [x] **पाँच जोखिम (§4.5):** `exportSchema = true` + `app/schemas/.../22.json`, कोई `fallbackToDestructiveMigration()` नहीं (केवल `OnDowngrade`), `TabEntity.workspaceId` पर `@ColumnInfo(defaultValue = "'default_personal'")`, `resolveBackAction` + `ResolveBackPressTest.kt`, शीट में कोई `TextField` नहीं, AI STOP बटन सुरक्षित — **मौजूद**
- [x] **लाइसेंस व R8 (§4.6):** प्रोप्राइटरी 10-धारा `LICENSE`, `README.md` कॉपीराइट, `isMinifyEnabled = true`, `isShrinkResources = true`, `mapping.txt` 90-दिन अपलोड, `proguard-rules.pro` में Room (`@Entity`/`@Dao`), `@JavascriptInterface` और ML Kit keep नियम — **मौजूद (SYNCED)**

---

## NAVAI_3_PLAN — स्थिति सारांश

- [x] **Translate (§1):** `com.google.mlkit:translate:17.0.3` (कोई `translate-play-services` नहीं), ABI splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `isUniversalApk = true`), `translate.googleapis.com` का कोई सक्रिय कॉल नहीं (केवल कमेंट व ad-filter allowlist में), प्रति-टैब `TabTranslationState`, `OnDocumentStarted` पर स्टेट रीसेट, `WeakReference<WebView>` `700 ms` drain loop। *(नोट: `pa/ml/or/as` ऑफ़लाइन समर्थित नहीं; स्पष्ट संदेश + Google Translate वेब fallback। `translateNeverSites`/`translateNeverLangs` सेव होते हैं और डायलॉग/Settings में दिखते हैं; अनुवाद केवल मैनुअल टैप से चलता है।)* — **मौजूद**
- [x] **Show Reader (§2):** आधिकारिक Mozilla Readability v0.6.0 (`Readability.js` 89,980 B, `Readability-readerable.js` 4,271 B), `isProbablyReaderable` गेट, `document.cloneNode(true)` पर parse, `evaluateJavascript` से इंजेक्ट, `ReaderOverlay` (`javaScriptEnabled = false`), CSP मेटा टैग, HTML escaping, Light/Sepia/Dark, 100–250% फ़ॉन्ट, `readerOverlayState?.tabId == activeTabId` स्कोपिंग। — **मौजूद**
- [x] **Real CSS Page Zoom (§3):** `WebViewCompat.addDocumentStartJavaScript` से CSS `zoom`, **कोई `setInitialScale` नहीं** (0 hits), `textZoom` अलग (`fontScale × userTextZoom`), संयुक्त `pageZoom × textZoom ≤ 200%` कैप (`refreshEffectiveTextZoom` + `MainActivity.onConfigurationChanged`), Room `site_zoom` (v22, `MIGRATION_21_22`, `22.json`), इनकॉग्निटो इन-मेमोरी। — **मौजूद**
- [x] **Backup v1:** `BackupFileCodec.VERSION = 1`, वैकल्पिक `siteZoom` एरे, `SETTING_KEYS: 35` (`PORTABLE_SETTINGS = 26`, `SERVICE_SETTINGS = 9`, 0 missing, 0 overlap)। — **मौजूद**
- [x] **ज्ञात सीमाएँ:** CSS `zoom` media queries नहीं बदलता, कुछ popups की स्थिति हल्की खिसक सकती है, fixed-width/`100vh` हेडर अधिक ज़ूम पर overflow कर सकते हैं, raster इमेज थोड़ी blur हो सकती हैं। पहले Android बिल्ड पर `./gradlew kspDebugKotlin` चलाकर `22.json` का `identityHash` ताज़ा करें।
