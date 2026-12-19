# NAVAI BROWSER — VERIFY PROMPT (after the Prosto rebrand + 3 features, Android only)
### Paste this after the work in `NAVAI_PROSTO_MASTER_PROMPT.md` is finished.

> Scope: Android APK only. Any Windows/desktop change is out of scope and must be reported as such.

---

## 0. FIRST
Read the delivery report, then verify against the real code. Do not trust the checklist. Anything you cannot test, write as "not tested — reason".

## 1. BUILD GATE
- [ ] `./gradlew assembleDebug` and `assembleRelease` both ran **in this round** and passed.
- [ ] A GitHub Actions workflow now builds an APK on push (it did not exist before). Show the run and the artifact names.
- [ ] Release APK is signed (or clearly marked debug-signed when the four secrets are absent).
- [ ] APK size reported (debug and release). It installs on Android 8 and on a current Android phone.
- [ ] R8 release build does not crash on launch and does not strip `@JavascriptInterface`, Room or DTO classes.
- [ ] The three prebuilt `.so` files are untouched and still 16 KB aligned.

## 2. REBRAND GATE (be literal — 1,094 files touch the old identity)
- [ ] `applicationId` = `com.navai.browser`; `versionName 1.0.0`; `versionCode 1`.
- [ ] State exactly which package strategy was used: package renamed **and** JNI symbols rebuilt, or `namespace` left as `com.jestk.browser` with only `applicationId` changed. If the package was renamed, prove the ad-blocker still works (open an ad-heavy page; no `UnsatisfiedLinkError` in logcat).
- [ ] All **47 user-visible strings** changed (34 resource entries across `values`, `values-ru`, `values-debug`; 13 hardcoded in Kotlin). Give the before/after counts.
- [ ] All **16 functional identifiers** handled: DB name, three notification channel IDs, backup token, `prosto-block://`, `prosto-debug://`, JS globals `prostoScriptlets`/`prostoProcedural` (tests updated), both User-Agent strings, `tools/device.sh` `MAIN_APP`.
- [ ] Theme/manifest: `Theme.JestkBrowser` references, `.JestkApplication`, and the Room schema directory all consistent with the chosen namespace.
- [ ] `proguard-rules.pro` keep-rules updated to the new package (release build verified).
- [ ] **62 artwork files** replaced: launcher icon at every density, adaptive icon, monochrome variant, seasonal variant — identical file names and sizes.
- [ ] Links point to `github.com/av357740-bit/navai-browser`; `fdroid/com.jestk.browser.yml` updated or removed.
- [ ] **No collateral damage:** the 16 third-party ad/tracker domains containing "prosto" are still intact in the filter lists; a diff shows no filter rules were altered.
- [ ] `LICENSE` present and unmodified; About screen shows "Based on Prosto Browser (GPL-3.0) by Supscott".

## 3. HARDENING GATE (7 items)
- [ ] `mixedContentMode = MIXED_CONTENT_NEVER_ALLOW`.
- [ ] `allowFileAccess = false` and `allowContentAccess = false` set explicitly.
- [ ] `onSafeBrowsingHit` implemented.
- [ ] Dead `ic_update_notif.xml` removed.
- [ ] `network_security_config.xml` added, cleartext off.
- [ ] Icon-fetch User-Agent no longer reveals the old identity.
- [ ] Permission list unchanged from: INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE(+DATA_SYNC, MEDIA_PLAYBACK), POST_NOTIFICATIONS, VIBRATE, CAMERA, RECORD_AUDIO, MODIFY_AUDIO_SETTINGS, REQUEST_INSTALL_PACKAGES.

## 4. ZOOM GATE
- [ ] Zoom row exists in the tab/site settings menu with − / % / +.
- [ ] Zoom uses `textZoom` and does **not** reload the page.
- [ ] Per tab: zoom tab A, switch to B — B stays at 100%.
- [ ] New tab starts at 100%; zoom survives a reload of the same tab.
- [ ] A zoom-only change is not swallowed by the `state.prefs == prefs` early return, and does not mark the tab as needing reload.
- [ ] Pinch-to-zoom still works.

## 5. DESKTOP-SITE GATE
- [ ] Existing per-tab toggle still works.
- [ ] Per-domain memory: enable desktop mode on a site, close the app, reopen that site — it is still desktop.
- [ ] Cross-domain navigation re-applies the right mode with **no reload loop** (prove it: navigate A→B→A, count reloads).
- [ ] "Desktop" badge appears only while active.
- [ ] Government portal check: RTPS Bihar / e-District login usable in desktop mode (screenshot or exact description).

## 6. AI AUTOMATION GATE
- [ ] ✨ button sits in the address-bar row; a settings entry exists under Settings → AI.
- [ ] Snapshot returns URL, title and all visible fields; password/OTP/CAPTCHA/file marked `manualOnly`.
- [ ] Fill works on plain HTML **and** a React controlled input (value sticks, submit state changes).
- [ ] Cascading dropdown waits for options and selects the right one.
- [ ] **Safety proof by request count:** while the pause banner is open, **0** submits leave the device; after Allow, exactly **1**; no auto-retry after that.
- [ ] CAPTCHA, OTP, password, file upload, payment and final submit each trigger the banner.
- [ ] Banking/UPI domain and an incognito tab both refuse automation with a clear message.
- [ ] Zero-relay copy-paste mode works with no server configured.
- [ ] Connector mode: generate → copy token → rotate → terminate; the bridge rejects a terminated token cleanly (no crash, no silent success).
- [ ] AI is **default OFF** and its endpoint is disclosed in About/privacy.
- [ ] Grep-proof: no typed value in `Log.`, `println`, prefs or Room; RAM map wiped in `finally`.

## 6A. AI-CONNECTED GLOW GATE
- [ ] With **no** connector: nothing is drawn (screenshot as evidence).
- [ ] On connect: a cyan glow appears at the **top edge** and stays while the AI works; fades out on disconnect/terminate within ~1 s.
- [ ] Idle behaviour: connected but not working → faint steady line, no flicker.
- [ ] **Speed measured:** one full rise-and-fade cycle takes ~2.6–3.0 s (≈60% slower than the reference). Report the measured duration, not an estimate.
- [ ] **Border measured:** stroke width is ~50% of the previous value and its opacity stays low; it reads as a light line, not a frame.
- [ ] Look check against the reference clip: soft gradients, blurred, alpha ≤ ~0.35, no hard edges, no cartoon sparkles or bouncing shapes.
- [ ] Placement: covers the full width at the top, under the status bar, does not overlap the address bar or dock, and survives tab switches.
- [ ] Touches pass through — tapping in the glow area still hits the page/UI.
- [ ] No jank: scrolling stays smooth while the effect runs (report frame timing or "visually smooth" with the test used).
- [ ] Low-RAM device path: blur reduced and, with system animations disabled, a static faint line is drawn instead.

## 7. REGRESSION GATE (the browser must still be Prosto-good)
- [ ] Tabs open/close/switch/restore after restart.
- [ ] Workspaces and folders still work.
- [ ] Incognito profile still separate and wiped on close.
- [ ] Ad-block still blocks (known ad-heavy page) and its counter updates; filter-list updater still runs.
- [ ] Downloads, bookmarks, history, find-in-page, reader mode, fullscreen video, background audio, PiP — all still work.
- [ ] Settings screen opens; every toggle still does something.
- [ ] `tools/check_invariants.py` and `file_size_ratchet.py` pass; new strings exist in `values-ru`.

## 7A. CLEANUP GATE (unused files must be gone)
- [ ] A deleted-file list exists, with each file's size and the total MB removed.
- [ ] Project size before/after is reported; the drop is real (compare the numbers).
- [ ] `./gradlew assembleDebug` **and** `assembleRelease` still pass **after** the deletions.
- [ ] No dangling references: grep the tree for every deleted class, resource ID and file name — zero hits.
- [ ] Nothing essential was removed: `LICENSE`, `LICENSES/`, filter lists, the three `.so` files, Gradle wrapper, `.github/workflows/*`, `res/values-ru`, Room schemas, `proguard-rules.pro`.
- [ ] No junk inside the delivered zip: no `build/`, `.gradle/`, `*.apk`, `*.aab`, `.aistudio/`, screenshots, `.bak`/`.orig`/`*_old`/`*_copy` files.
- [ ] `tools/check_invariants.py` and `tools/file_size_ratchet.py` still pass.
- [ ] Any borderline file that was kept is justified in one line in the report.

## 8. REPORT
- [ ] `VERIFY_REPORT_HINDI.md` in the canvas: gate → result → evidence (test name, screen observed, measured number), defects found and fixed, what is still weak, changed-file list with full paths.
- [ ] Any failed gate is fixed and re-run before you stop.
- [ ] No claim without an evidence line. No Windows/desktop work anywhere.
