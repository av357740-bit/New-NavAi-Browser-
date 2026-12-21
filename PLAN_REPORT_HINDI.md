# NAVAI — फेज़ 3 / 3 रिपोर्ट (`NAVAI_P3_PLAN`)

> **ईमानदारी नोट:** इस कंटेनर में Android toolchain (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt`) मौजूद नहीं है। इसलिए सभी Gradle/APK/Lint/Unit-test रन और डिवाइस जाँच **`NOT RUN — NO_ANDROID_TOOLCHAIN`** हैं।

## 17-बिंदु चेकलिस्ट
1. [x] पाँचों कारण पढ़कर पुष्टि की (`Workspaces.setTabWebPrefs` nulling · global `SiteDesktopModeSync.setDomain` लिखना · कोई redirect-safe reload नहीं · Client Hints `Sec-CH-UA` · viewport `useWideViewPort`/`loadWithOverviewMode`)
2. [x] पेज की परत सिर्फ़ मेमोरी में (`PageDesktopOverrides`, `ConcurrentHashMap` + reactive `version` `StateFlow`); नेविगेशन/Home reset/tab close/workspace delete पर हटती है
3. [x] साइट का नियम PSL registrable domain पर (`normalizeRegistrableDomain` → OkHttp `topPrivateDomain()`); `indexOf('.')` dot-कटौती हटाई; `SiteDesktopModeSync.removeDomain` जोड़ा
4. [x] `PageActionsSheet` और `Workspaces.setTabWebPrefs` से वैश्विक `SetDomainDesktopMode` / `SiteDesktopModeSync.setDomain` लिखना बंद; incognito सुरक्षित
5. [x] प्राथमिकता सत्य-तालिका का यूनिट टेस्ट लिखा (`DesktopModePolicyTest.precedenceTruthTable_matchesExactOrder`) — **रन:** `NOT RUN — NO_ANDROID_TOOLCHAIN`
6. [x] वर्कस्पेस टॉगल ऑन = सभी गैर-exempt साइटें डेस्कटॉप (बिना पेज override); ऑफ़ = सामान्य (साइट नियम न हो तो)
7. [x] वर्कस्पेस टॉगल दोनों दिशाओं में पेज का चुनाव नहीं रोकता (`DesktopModePolicyTest` + `TabCoordinatorWorkspaceTest`) — **रन:** `NOT RUN — NO_ANDROID_TOOLCHAIN`
8. [x] `userAgentString` + `WebSettingsCompat.setUserAgentMetadata` दोनों लागू; `USER_AGENT_METADATA` न हो तो UI टॉगल बंद + स्पष्ट संदेश (UA `X11; Linux x86_64` और Client Hints `platform="Linux"` एकसमान रखे ताकि फिंगरप्रिंट न टूटे)
9. [x] `useWideViewPort = true` + `loadWithOverviewMode = true` डेस्कटॉप पर लागू और मोबाइल पर restore (`WorkspaceWebPrefs.kt`)
10. [x] रीलोड **रीडायरेक्ट-पूर्व URL** पर `loadUrl(preRedirectUrl)` से (`NestedWebView.preRedirectUrl` + `isMobileRedirectPair`); `onPageStarted` में UA बदलाव नहीं
11. [x] Exemption सूची (`accounts.google.com`, `myaccount.google.com`, YouTube/Google sign-in, बैंकिंग/UPI/UIDAI `SensitiveDomainGuard.isSensitiveHost` से, remote-config hook) + UI में साफ़ EN/RU संदेश
12. [x] `onHostResolved` से host-memo (`lastAutoDesktopHost`), UA बदलाव, और `reload()` हटाया; नया `onBeforeMainFrameNavigation` हुक `shouldOverrideUrlLoading` में जोड़ा (लूप नहीं)
13. [x] `applyWebPrefs` से अंधी `state.prefs == prefs` जल्दी-वापसी हटाई — UA, JS, viewport, metadata, और exemption divergence जाँचता है
14. [x] `TabMenuSiteSettings.kt` से **सिर्फ़** Desktop site और Zoom (सारांश, दोनों row, अनाथ `SiteZoomRow`, और unused import) हटाए; Ad blocking, JavaScript, Back, `onWebPrefsChange`, और `TabContextMenuSections.TabMenuWebPrefsRows` सुरक्षित
15. [x] टेस्ट अद्यतन (`TabContextMenuSiteActionsTest`, `WorkspaceWebPrefsTest`, `TabCoordinatorWorkspaceTest`) + नया `DesktopModePolicyTest` — **रन:** `NOT RUN — NO_ANDROID_TOOLCHAIN`
16. [ ] `lintDebug` + `assembleDebug` + `assembleRelease` + `testDebugUnitTest` — **`NOT RUN — NO_ANDROID_TOOLCHAIN`**
17. [x] `MEMORY.md`, `MISTAKES.md`, `WORKLOG.md`, `PLAN_REPORT_HINDI.md` अपडेट + बदली फाइलों की सूची + साफ़ zip तैयार

## वैकल्पिक डेटा नोट (§5 जोखिम)
`site_desktop_mode` टेबल की पुरानी पंक्तियाँ जानबूझकर नहीं मिटाई गईं (यूज़र डेटा सुरक्षा)। यदि आप पुराने साइट-नियम एक बार साफ़ करना चाहते हैं, तो बताइए — मैं अलग से सुरक्षित विकल्प/बटन जोड़ दूँगा।

## बदली/नई फाइलें (GitHub अपलोड के लिए)
- `app/src/main/java/com/jestk/browser/engine/DesktopModePolicy.kt` *(नई)*
- `app/src/main/java/com/jestk/browser/ai/SensitiveDomainGuard.kt`
- `app/src/main/java/com/jestk/browser/engine/SiteDesktopMode.kt`
- `app/src/main/java/com/jestk/browser/engine/TabProfiles.kt`
- `app/src/main/java/com/jestk/browser/engine/NestedWebView.kt`
- `app/src/main/java/com/jestk/browser/engine/WorkspaceWebPrefs.kt`
- `app/src/main/java/com/jestk/browser/engine/WebViewClientHooks.kt`
- `app/src/main/java/com/jestk/browser/engine/JestkWebViewClient.kt`
- `app/src/main/java/com/jestk/browser/ui/views/WebViewClientBinder.kt`
- `app/src/main/java/com/jestk/browser/ui/viewmodel/tabs/Workspaces.kt`
- `app/src/main/java/com/jestk/browser/ui/viewmodel/tabs/PageEvents.kt`
- `app/src/main/java/com/jestk/browser/ui/viewmodel/tabs/TabClosing.kt`
- `app/src/main/java/com/jestk/browser/ui/navigation/TabPill.kt`
- `app/src/main/java/com/jestk/browser/ui/navigation/TabMenuSiteSettings.kt`
- `app/src/main/java/com/jestk/browser/ui/overlays/PageActionsSheet.kt`
- `app/src/main/java/com/jestk/browser/ui/overlays/PageActionsSheetRows.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-ru/strings.xml`
- `app/src/test/java/com/jestk/browser/engine/DesktopModePolicyTest.kt` *(नई)*
- `app/src/test/java/com/jestk/browser/engine/WorkspaceWebPrefsTest.kt`
- `app/src/test/java/com/jestk/browser/ui/navigation/TabContextMenuSiteActionsTest.kt`
- `app/src/test/java/com/jestk/browser/ui/viewmodel/TabCoordinatorWorkspaceTest.kt`
- `MEMORY.md`, `MISTAKES.md`, `WORKLOG.md`, `PLAN_REPORT_HINDI.md`
