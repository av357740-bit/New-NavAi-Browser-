# NAVAI BROWSER — MASTER PROMPT (Prosto base → Android APK only)
### Upload the full `Prosto-main.zip`, then paste this entire file into AI Studio.

> **Scope lock:** this round produces an **Android APK only**. Do **not** create, touch or plan any Windows/desktop build. No Flutter, no Electron, no PC artefacts.

---

## 0. GROUND TRUTH ABOUT THE SOURCE (verified, do not re-litigate)
- 1,263 files, ~66 MB. Kotlin + Jetpack Compose + Android System WebView. One module `:app`. Package root `com.jestk.browser` with `util/ ui/ engine/ data/ di/ domain/`.
- Toolchain: Gradle wrapper **8.14.5**, AGP **8.13.2**, Kotlin **2.0.21**, KSP **2.0.21-1.0.28**, Compose BOM **2025.12.00**, Java **17**, `compileSdk 36`, `targetSdk 36`, `minSdk 26`, `versionName "0.19.0"`, `versionCode 24`.
- CI already exists: `.github/workflows/ci.yml` (tests + lint only) and `release.yml` (tag `v*.*.*`, four signing secrets). **There is no workflow that builds an APK** — that is the first blocker.
- 16 KB page-size alignment is already correct: the three committed `.so` files (`arm64-v8a`, `armeabi-v7a`, `x86_64`) all have `p_align = 0x4000`. Do not touch them.
- No NDK/Rust build is needed: `libadblock_jni.so` is prebuilt and committed; Rust only appears in `tools/build_native.sh` and the F-Droid recipe.
- Licence **GPL-3.0**: keep `LICENSE`, keep the upstream credit, and remember that distributing the APK obliges publishing the modified source.

---

## 1. NON-NEGOTIABLE RULES
1. **₹0 only.** No paid SDK/API/host. No Firebase, no Play Services analytics, no Crashlytics/Sentry, no ads SDK. The app currently has none — keep it that way.
2. **No new telemetry or remote control.** The only endpoints allowed after this round: the existing ad-block filter-list downloads, site-icon fetching from the site's own origin, and **only** an AI endpoint the owner explicitly configures (default OFF, clearly disclosed).
3. **Zero personal data on disk.** AI form values live in RAM only, wiped in a `finally` block. No logs of typed values.
4. **Manual-only file uploads.** Never auto-fill `<input type="file">`.
5. **Never auto-submit / auto-pay / auto-OTP / auto-CAPTCHA.** Hard pause with a visible Allow/STOP banner.
6. **Banking, UPI, UIDAI domains and incognito tabs are hard-blocked** from automation.
7. **No redesign.** Keep the dock, tab overview, workspaces, menus and colours exactly as they are. Only the accent colour and icons change.
8. **Must compile at every step.** `./gradlew assembleDebug` green before you move on.
9. **Respect the repo's own invariants:** `tools/check_invariants.py` and `tools/file_size_ratchet.py` (500-line cap per file). If you add a bridge file, register it in `invariants_engine.py` (~line 156). Every new user-visible string must also exist in `values-ru`.

---

## 2. TASK A — COMPLETE REBRAND (1,094 files touch the old identity)
Verified counts: **983 files** contain `com.jestk.browser`, **178 files** contain `prosto` (2 false positives), **5,637 identity tokens** (5,051 `jestk`, 565 `Prosto`, 21 `Supscott`), **47 user-visible strings** (34 resource entries across `values`, `values-ru`, `values-debug`; 13 hardcoded in Kotlin — 6 literals, 7 URLs), **16 functional identifiers**, **62 artwork files**.

Do these in order:
1. **Identity values:** `applicationId = "com.navai.browser"`, `namespace = "com.navai.browser"`, `versionName "1.0.0"`, `versionCode 1`.
2. **Package move (only if you also rebuild the native glue):** moving `java/com/jestk/**` → `java/com/navai/**` is safe **only** if you also rename the 10 JNI exports in `native/adblock-jni/src/glue.rs` (`Java_com_jestk_browser_engine_adblock_AdblockNative_*`) **and** rebuild all three `.so` files, or provide `Java_com_navai_…` wrapper symbols. If you cannot rebuild the native library in this environment, **keep `namespace` as `com.jestk.browser` and change only `applicationId`** — then say so explicitly in the report. A package rename without the JNI fix compiles, installs, browses, and then throws `UnsatisfiedLinkError` on the first ad-block call.
3. **Strings:** `res/values/strings.xml` → `app_name` = `NavAI Browser`; fix all 34 resource entries (default-browser prompt, "About Prosto", blocked-page text, external-app confirm, feedback card, onboarding/tutorial, share text, notifications) and the 13 hardcoded Kotlin strings.
4. **Functional identifiers (these are not cosmetic):** DB name `jestk_browser.db`, notification channels `prosto_background_playback` / `hori_downloads` / `hori_downloads_completed`, backup token `prosto-backup`, schemes `prosto-block://` and `prosto-debug://`, JS globals `prostoScriptlets` / `prostoProcedural` (asserted in `AdBlockerScriptTest.kt:273–303`), the two User-Agent strings, and `tools/device.sh` → `MAIN_APP="com.navai.browser"`. If you rename the JS globals, update the tests in the same commit.
5. **Theme/manifest references:** `Theme.JestkBrowser` in both `themes.xml` files, `.JestkApplication` in the manifest, and the Room schema directory `app/schemas/com.jestk.browser.data.local.AppDatabase/` (13 JSONs) — the schema path follows the namespace, so handle it together with step 1/2.
6. **ProGuard:** `app/proguard-rules.pro` lines ~16–17 keep `com.jestk.browser.domain.model.**` and `…data.local.entity.**`. Update them or the release build fails at runtime with no debug symptom.
7. **Artwork (62 files):** launcher icons at every density, adaptive icon in `mipmap-anydpi-v26`, monochrome/themed variant if present, and the seasonal (Santa-hat) icon variant. NavAI palette: deep navy `#0B132B`, cyan `#00D4FF`. Keep identical file names and pixel sizes.
8. **Links:** About/GitHub/feedback/Play-Store-fallback URLs → `github.com/av357740-bit/navai-browser`. Also update `fdroid/com.jestk.browser.yml` (it is named after the package).
9. **Do NOT global-replace "prosto".** 16 legitimate third-party ad/tracker domains contain it (`prosto.cn.ua`, `prostopleer.com`, `forexprostools.com`, …). Replace only the app's own identity tokens; leave filter lists intact.
10. **Files that do not exist — do not hunt for them:** no `assetlinks.json`, no `network_security_config.xml`, no `shortcuts.xml`, no widget, no SplashScreen API.

## 3. TASK B — BUILD A WORKING APK PIPELINE (first blocker)
11. Add `.github/workflows/build.yml` that on push/PR/`workflow_dispatch` runs: JDK 17 → Gradle cache → `assembleDebug` → `assembleRelease` → upload both APKs as artifacts (`retention-days: 7`). Keep `ci.yml` for tests/lint.
12. Fix the known CI risks: `ci.yml`'s 15-minute timeout (realistic 13–22 min cold) and `release.yml`'s 25 minutes; enable the Gradle build cache; keep `--no-daemon` only where it already is.
13. Signing: `release` has no `signingConfig`, so CI signs post-hoc. Support four secrets — `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD` — and fall back to an auto-generated debug-signed APK when they are absent.
14. R8: add the `-dontwarn` lines the release build needs (OkHttp, Coil) and keep `@JavascriptInterface` / Room / DTO classes.
15. Robolectric is pinned to `sdk=35` (`robolectric.properties`) — keep it; it caps at SDK 35.
16. Report real numbers: APK size (debug and release), build time, and whether the APK installs on Android 8 and on a current Android phone.

## 4. TASK C — HARDENING (7 small, verified items)
17. `WebViewFactory.kt:39` — `mixedContentMode` should be `MIXED_CONTENT_NEVER_ALLOW`.
18. Set `allowFileAccess = false` and `allowContentAccess = false` explicitly (they default ON for API 26–29).
19. Add `onSafeBrowsingHit` → back to safety + a plain message.
20. Delete the dead `res/drawable/ic_update_notif.xml`.
21. Add a minimal `network_security_config.xml` (cleartext off by default).
22. Neutralise the icon-fetch User-Agent `ProstoBrowser/1.0` if it reveals the old identity.
23. Do not add permissions. Current set stays as-is (INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE*, POST_NOTIFICATIONS, VIBRATE, CAMERA, RECORD_AUDIO, MODIFY_AUDIO_SETTINGS, REQUEST_INSTALL_PACKAGES).

## 5. TASK D — PER-TAB ZOOM (add, do not rebuild)
24. Use `WebSettings.textZoom` (no reload, no reflow damage). Carry it inside `WebPrefs` as a new `textZoom` field; add `TabEntity.textZoomOverride`, a `MIGRATION_20_21`, the mapper/backup plumbing, and apply it in `applyWebPrefs`.
25. UI: a zoom row in `TabMenuSiteSettings.kt` (~lines 72–115) with − / % / +, and show the percentage in the summary at ~52–57. Pinch-zoom must already work via the existing settings — verify it.
26. Two traps: the `state.prefs == prefs` early return will swallow a zoom-only change (handle it), and zoom must **not** mark the tab as needing a reload.
27. Zoom is per tab, resets to 100% on a new tab, survives a reload of the same tab.

## 6. TASK E — DESKTOP SITE, REMEMBERED PER DOMAIN (the toggle already exists)
28. A per-tab desktop toggle **already exists** (`WebPrefs.desktopUa`, `Tab.desktopUaOverride`, `UserAgentSanitizer.desktop()`, client-hint sync in `UserAgentMetadataProvider.toDesktop`, applied at `WorkspaceWebPrefs.kt:55–72`). Do not rebuild it.
29. What is missing: **per-domain persistence**. Add a `site_desktop_mode` table, mirror it in the same style as `SiteAllowlistSync`, and apply precedence in `TabProfiles.webPrefsFor`.
30. Re-apply on cross-domain navigation: hook `JestkWebViewClient.onPageStarted` (~180–214) → new `WebViewClientHooks.onHostResolved` → `WebViewClientBinder.kt` (~55). Add the reload-loop guards (only reload when the effective mode actually changed).
31. Show a small "Desktop" badge in the address bar while active.

## 7. TASK F — AI FORM AUTOMATION (the differentiator)
Attach at the existing hooks, not in new plumbing:
- Bridge creation: `WebViewFactory.kt:48–57` (the app already adds narrow `@JavascriptInterface` classes with random names, captured and deleted by the document-start bootstrap — follow that pattern).
- On-demand injection: `JestkWebViewClient.injectPageScripts:318–328`; never inject on security-challenge pages (`isSecurityChallengePage:424`).
- Bridge templates to copy: `ContentBlockingBridge.kt`, `PendingBlobDownloads.kt`.
- Address-bar entry point: `ActiveTabPill.kt:263–290` (add a ✨ button next to the menu).
- Settings entry: `SettingsCategoryList.kt:46` + a new `SettingsAiSection.kt`.
- New package `ai/` with five files: `AiBridge.kt`, `DomBridgeController.kt`, `SensitiveDomainGuard.kt`, `HumanStepPause.kt`, `AiConnectorStore.kt`. Keep each under the 500-line ratchet; register the bridge asset in `invariants_engine.py`.

Behaviour required:
32. `getScreenState()` — URL, title, visible inputs/selects/radios/checkboxes/buttons, with `manualOnly` flags for password, OTP, CAPTCHA and `input[type=file]`.
33. `fillFields()` — text/number/date/textarea; for React/Angular inputs use the native prototype setter → `input` → `change` → `blur`, and verify with a state signal (e.g. submit button enabled), never by reading the value back.
34. `selectDropdown()` — wait for the exact option (cascading State → District), never silently pick a wrong one.
35. `clickElement()` — safe clicks only.
36. **Three safety gates, layered:** in-page `submit`/`requestSubmit` guard, native cancellation in `shouldOverrideUrlLoading` (~70) for gesture-less navigations, and the challenge-page exemption. Any one of them alone is not enough.
37. **Human pause banner** for CAPTCHA, OTP, password, file upload, payment, final submit — green highlight on the field, Allow/STOP buttons, nothing proceeds without the owner's tap.
38. **Domain guard** — banking/UPI/UIDAI, incognito tabs, and any domain the owner adds; stored locally.
39. **Two AI modes:** (a) **Zero-relay copy-paste** — copy the page snapshot, paste the AI's JSON reply, fill; works with no server at all. (b) **Connector** — generate a token, point at the owner's bridge (`https://navai-browser.av357740.workers.dev`), rotate/terminate, with the URL in one constant. Default **OFF**, and the endpoint must be disclosed in the About/privacy screen because it would be the app's first third-party endpoint.
40. **Privacy:** no typed value in logcat, on disk, or in any analytics. Grep-proof it before you finish.

## 7A. TASK G — DELETE EVERYTHING UNUSED (strict, mandatory before delivery)
The owner uploads the finished project as a zip; every dead file makes that zip heavier for no reason. So, **after** the rebrand and the three features work and the build is green, clean the tree completely.

**Delete:**
- Dead resources and code: unused drawables/layouts/strings arrays, the leftover `res/drawable/ic_update_notif.xml`, unused Kotlin files, unused helper scripts, commented-out or orphaned classes.
- Unused assets and duplicates: duplicate images/icons at the wrong densities, sample or demo pages, mock HTML, screenshots, `.aistudio/` artefacts, `public/assets/aistudio/` leftovers, backup copies (`.bak`, `.orig`, `~`, `*_old`, `*_copy`), any build outputs committed by mistake (`build/`, `.gradle/`, `*.apk`, `*.aab`).
- Docs that are not needed to build or to comply: extra notes, old checklists, changelogs the owner did not ask for. Keep only `README.md`, `LICENSE`, `LICENSES/` and what the build or CI actually reads.
- Optional folders you must decide on and state: `fdroid/` (only keep if the owner will publish on F-Droid), `tools/` (keep only the scripts CI or the invariants actually run — `check_invariants.py`, `file_size_ratchet.py`, `invariants_engine.py` and anything they import).

**Never delete (build or legal would break):**
`LICENSE`, `LICENSES/`, the ad-block filter lists and their licence file, the three prebuilt `.so` files, the Gradle wrapper (`gradle/`, `gradlew`, `gradlew.bat`), `.github/workflows/*`, `res/values-ru` (the invariants require it), Room schema JSONs the migrations need, `proguard-rules.pro`, and every file the app or CI references.

**How to delete safely:**
1. Before removing any file, grep the whole tree for its name/class/resource ID; if anything references it, either fix the reference or keep the file.
2. Delete in small batches, then run `./gradlew assembleDebug` (and `assembleRelease`) after each batch. A red build means restore that batch and investigate.
3. Run `tools/check_invariants.py` and `tools/file_size_ratchet.py` at the end.
4. Report: the exact list of deleted files with their sizes, the total MB removed, and the project size before/after. If you chose to keep something borderline, say why in one line.

## 7B. TASK H — "AI CONNECTED" EDGE GLOW (exact visual spec, do not redesign it)
The owner has a reference clip (a phone frame): a thin rounded border around the whole screen, plus a soft cyan light that rises from the bottom edge, fades, and repeats. He wants the **same effect**, moved to the **top**, **60% slower**, with the **border half as thin**, shown **only while an AI connector is connected and working**. Recreate the look, do not invent a new one.

**Exact behaviour**
1. **Trigger:** the effect appears the moment an AI connector becomes connected, and stays while the AI is actually working (a tool call / fill in progress). When the AI goes idle for more than ~8 seconds, or is disconnected or terminated, it fades out over ~600 ms. Never show it when no connector exists.
2. **Position:** the glow hugs the **top edge** of the browser, edge-to-edge, drawn over the page but under the system status bar insets. It must not cover the address bar or dock.
3. **Speed:** the reference cycle is roughly 1.0–1.2 s. Make it **60% slower** → one full rise-and-fade cycle in about **2.6–3.0 s**, and the border's own shimmer in the same slow rhythm. Nothing may flicker or strobe.
4. **Border:** keep the existing rounded outline but at **50% of the current stroke width**, low opacity (about 25–35%), cyan `#00D4FF` fading to transparent at the corners. It should read as a faint light line, not a drawn frame.
5. **Realism (no cartoon):** soft radial/linear gradients only, additive glow, blur of 8–20 dp, alpha never above ~0.35, no hard-edged shapes, no bouncing blobs, no sparkles bigger than a few pixels. It should look like light bleeding from the edge of the glass, exactly like the reference.
6. **While working vs idle:** brightness may pulse very slightly (≤10% alpha) while a tool call is running, and settle to a steady faint line when the AI is connected but waiting.

**How to build it (Kotlin + Compose)**
7. New file `app/src/main/java/com/navai/browser/ui/effects/AiConnectedGlow.kt` (keep it under the 500-line ratchet). Use a single `Canvas`/`Modifier.drawBehind` on the root scaffold — **no layout children**, so touches pass through (`Modifier.fillMaxWidth().height(72.dp)` at the top, with `pointerInput` NOT attached).
8. Drive it with `rememberInfiniteTransition` + `animateFloat` (a single 0→1 progress, ~2800 ms, `LinearEasing` or a gentle `FastOutSlowInEasing`), and draw: a `Brush.verticalGradient` fading down from the top edge, a blurred horizontal band whose vertical offset follows the progress, and a 1 dp outline whose alpha follows the same progress. Do **not** animate with `LaunchedEffect` + `delay` loops and do not rebuild the whole tree per frame.
9. Feed it a single state: expose `AiSessionState` (Disconnected / ConnectedIdle / Working) from the existing AI connector store, collect it once with `collectAsStateWithLifecycle()`, and let the composable derive `isVisible` and `intensity`. Do not read state inside the draw lambda.
10. Performance: keep the blur radius ≤ 16 dp, reuse a single `Paint`/`Brush`, avoid allocations in the draw scope. On low-RAM devices (`ActivityManager.isLowRamDevice`) reduce blur to 8 dp and skip the secondary band. Respect the system "remove animations" setting (`Settings.Global.ANIMATOR_DURATION_SCALE == 0`) by drawing a static faint line instead.
11. Placement: mount it once in the browser root (the same composable that hosts the dock and the page container, e.g. around `BrowserScreen`/`MainActivity` content), so it covers the whole browser and survives tab switches.

**Definition of done for this task**
12. With no connector: nothing on screen. With a connector connected: a slow cyan light from the top edge and a faint thin border. During a tool call: same, slightly brighter. On disconnect/terminate: fades out cleanly.
13. Side-by-side with the reference clip, the only differences allowed are: position (top instead of bottom), speed (60% slower), border (half as thin). Everything else must look the same.

## 8. WHAT NOT TO DO
- No Windows/desktop work of any kind.
- No new permissions, no analytics, no paid dependency, no crash SDK.
- No redesign, no theme overhaul, no new tab system, no workspace changes.
- Do not remove the ad-block lists, their licences, `LICENSE`, or the upstream credit.
- Do not rename the package without rebuilding the JNI symbols (see Task A step 2).

## 9. DELIVERY
1. Every changed/created file with full path (group by task).
2. Final `applicationId`, `namespace`, app name, version — and which package path you chose and why.
3. `assembleDebug` + `assembleRelease` results, APK sizes, build time.
4. Full list of network endpoints the app can contact now.
5. Anything you could not do, plainly.
6. The deleted-file list with sizes and the before/after project size.
7. `UPGRADE_REPORT_HINDI.md` in the canvas with its location.

---

## 10. मालिक की शर्तें — हिंदी में (सब पूरा होना चाहिए)
1. लुक वैसा ही रहे — डॉक, टैब, वर्कस्पेस, मेन्यू, रंग; सिर्फ नाम, आइकन, पहचान बदले।
2. नाम **NavAI Browser**, पैकेज `com.navai.browser`, वर्ज़न 1.0.0।
3. **तीन फीचर + एक इफ़ेक्ट:** ज़ूम इन/आउट, डेस्कटॉप साइट (हर डोमेन याद रहे), AI से फॉर्म भरना, और AI कनेक्ट होने पर ऊपर से निकलने वाली नीली रोशनी (60% धीमी, बॉर्डर आधी मोटी, कार्टून जैसी नहीं)।
4. **जासूसी बिल्कुल नहीं** — कोई analytics/Firebase/ट्रैकिंग नहीं; AI वाला कनेक्शन डिफ़ॉल्ट बंद और साफ बताया हुआ।
5. **पूरा अधिकार मालिक का** — नाम, आइकन, पैकेज, About के लिंक उसके; GPL का credit और सोर्स-प्रकाशन की शर्त बनी रहे।
6. पर्सनल डेटा कहीं सेव नहीं; फॉर्म की वैल्यू सिर्फ RAM में।
7. फाइल अपलोड, OTP, CAPTCHA, पेमेंट, फाइनल सबमिट — हमेशा मैनुअल, ऐप रुककर पूछे।
8. बैंकिंग/UPI और इनकॉग्निटो पर ऑटोमेशन बंद।
9. **₹0** और कोई Play Store नहीं।
10. **सिर्फ Android APK** — इस राउंड में Windows कुछ नहीं।
11. बिल्ड GitHub Actions पर हरा हो, बिना Android Studio।
12. रिपोर्ट हिंदी में, बदली फाइलों की पूरी सूची के साथ।
