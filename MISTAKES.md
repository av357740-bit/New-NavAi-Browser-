# NavAI Browser — Recurring Mistakes Tracker (`MISTAKES.md`)

Read before every run. Every recurring mistake carries a **count** that increments whenever it happens again. Full historical correction details remain in `MISTAKES_LOG.md`.

| ID | Mistake Category | Count | Latest Root Cause & Prevention Rule |
|---|---|---:|---|
| M01 | Unused imports left after edits | 7 | Run `bash tools/guardrails.sh` after every batch and delete unused imports immediately (removed unused `MaterialTheme` in `ReaderOverlay.kt`, plus cleaned imports after splitting `PageActionsZoomRow.kt` & `PageActionsEngineHost.kt`). |
| M02 | WebView method called off main thread (`DefaultDispatcher-worker-N`) | 1 | Added `requiresMainThread` flag in `AiToolRegistry` and `withContext(Dispatchers.Main.immediate)` in `AiToolExecutor`. |
| M03 | File exceeded 500-line limit | 3 | Keep source files ≤ 500 lines; split `PageActionsEngineHost.kt` out of `PageActionsSheet.kt` (522→478) and `PageActionsZoomRow.kt` out of `PageActionsSheetRows.kt` (572→420). |
| M04 | Giant `@Composable` causing JVM 64KB crash | 2 | Keep composables modular (~200 lines max); split `SettingsAiSection` (363→121 max lines). |
| M05 | Duplicate or mismatched `strings.xml` / dead keys | 3 | Exactly one `strings.xml` per `values*` folder; removed dead `ai_sheet_title` from EN & RU (`627/627`). |
| M06 | Missing resource reference (`R.string.*`) | 2 | Cross-check every `R.string.*` reference against `values/strings.xml` & `values-ru/strings.xml` (caught missing `home_page_title`/`new_tab_title` in `PageActionsSheet.kt`, fixed to `tab_home_title`/`app_name`). |
| M07 | Hardcoded UI text literal | 1 | Put user-facing Compose text in `values/strings.xml` and `values-ru/strings.xml` (except dynamic `AiStepLabelTable`). |
| M08 | Stale URL / outdated unit test assertion | 1 | Update corresponding tests whenever constants or URLs change. |
| M09 | Duplicate mid-file import | 1 | Keep all imports grouped at top of file. |
| M10 | Non-exhaustive `when` branch | 1 | Handle every sealed/enum branch explicitly. |
| M11 | Contradictory `usesCleartextTraffic="true"` in manifest | 1 | Keep cleartext restricted to `network_security_config.xml`. |
| M12 | Bridge protocol drift (`callId`, `navai_*`, `ping`/`pong`, `ok:false`, `status:ACTIVE`, HTTP 201) | 5 | Always validate against the live Cloudflare Bridge v1.4.0 contract and verify both success & error bodies. |
| M13 | Showing unverified connectors as connected | 1 | Gate Connected AI menu and green dot behind `isConnectorConnectedAndWorking` (live WS + `ACTIVE` + `enabled` + `verifiedConnectorKeys`). |
| M14 | `AiToolRouter.handle` return value ignored before `touchActiveLastUsed` | 1 | Only persist `lastUsedAtMs` when a real tool frame is handled. |
| M15 | Pause-unaware tool timeouts | 1 | Use `runWithPauseAwareTimeout` so active timers freeze while paused. |
| M16 | ES2020 optional chaining (`?.`) inside injected WebView JS | 1 | Always write ES5-safe null checks in injected JS for Android 8 WebView compatibility. |
| M17 | `openUrl` double-load / missing scheme & sensitive guard | 1 | Single load path + `http/https` + `SensitiveDomainGuard` on every navigation tool. |
| M18 | `control-media` missing `seek`/`status` or returning stale state | 1 | Added `seek`, `status`, 80ms wait, and post-change readback (`status`, `paused`, `muted`, `volume`, `currentTime`, `duration`). |
| M19 | `find-in-page` rejected `text` alias | 1 | Accept both `query` and `text` inside `findInPage`. |
| M20 | `extract-cards` returned 0 on non-card layouts | 1 | Scan `article/[class*=card]/div[class*=item]/li` plus repeated siblings (same tag+class, count ≥ 3). |
| M21 | `read-pdf-or-canvas` returned generic `not_supported` for PDFs | 1 | Return explicit `pdf_not_supported` error code with clear explanation. |
| M22 | Kotlin/Gradle daemon OOM (`-Xmx2g` Kotlin heap) | 1 | Updated `gradle.properties` to `kotlin.daemon.jvmargs=-Xmx4g`, `org.gradle.jvmargs=-Xmx3072m`, `org.gradle.parallel=false`. |
| M23 | Global UA spoofing risk / unwired per-domain override | 2 | Added `DomainIdentityOverrides` (default OFF) AND caught/fixed missing call site by wiring `applyDomainIdentityForUrl` in `WorkspaceWebPrefs.kt` + `JestkWebViewClient.kt`. |
| M24 | Missing `specialUse` FGS / WakeLock logs | 2 | Added `AiAutomationService` (`specialUse`, `stopWithTask="false"`) AND caught/added missing `Log.d` acquire/release lines during V6 Verify. |
| M25 | Overlay missing `hideFromAccessibility()` or using `BlurMaskFilter` | 1 | Used `drawWithCache` radial gradient + `Modifier.semantics { hideFromAccessibility() }`. |
| M26 | Wrong `AiConnectedGlow` placement/timing or subtitle drift | 1 | Locked `navai_working_glow.webp` at bottom edge, `Working`-only, 9667ms (40% slower), `alpha = 0.80f`. |
| M27 | Raw URLs leaked in logs | 0 (Prevented) | Always wrap logged URLs in `UrlForLog.redact(...)`. |
| M28 | System bar icon blink / deprecated bar color setters left in code | 2 | Removed `window.statusBarColor` / `window.navigationBarColor` assignments + unused `toArgb` in `SystemBarsEffects.kt` (`BAR_COLOR_SETTER_HITS: []`). |
| M29 | Missing `alert`/`confirm`/`prompt` JS dialog support | 1 | Added `JsDialogController` + `JsDialogHost` with single-resolve UI guard and 60 s watchdog. |
| M30 | Missing `F10` touch lock, resume change check, or unwired question popup | 2 | Added `AiTouchBlockOverlay` + `AiResumeChangeChecker`, AND caught/wired `AiQuestionController.ask(...)` when URL changes during Pause. |
| M31 | `type-text` acted without smooth scroll into view (F3) | 1 | Added `scrollIntoView({behavior:'smooth',block:'center'})` + `delay(300L)` before typing in `AiActionTools.typeText`. |
| M32 | Callback signature / `progressViewEndOffset` broke unit tests | 1 | Grep `app/src/test/` before finishing: fixed 4-arg `onCertificateError` in `CertificateFailureClientTest.kt` and hid native spinner view directly instead of `-10_000` offset in `JestkSwipeRefreshLayout.kt`. |
| M33 | `PageCoverTest` exhaustive `PageLayer` & `BrowserUiState` field sync missed | 1 | Whenever adding a `PageLayer` or `BrowserUiState` field, immediately update `stateShowing()` AND `checked` list in `PageCoverTest.kt` (`MISSING_IN_PAGE_COVER_TEST: []`). |
| M34 | `isPageFullscreen` leaked across screens/tabs, `FindInPageHost`, and `AppNotificationPills` | 1 | Added computed `BrowserUiState.isPageFullscreenActive`, routed all fullscreen UI consumers through it, and reset `isPageFullscreen = false` on overlays/Home/Search/TabGrid/Settings/Downloads/CertError/Video/TabSwitch/NewTab. |
| M35 | Bookmark duplicate race & pull-pill resize/multi-touch/tap-through gaps | 1 | Guarded `FavoriteRepositoryImpl.addFavorite` with `Mutex` + case-insensitive `normalizeFavoriteUrl`; hardened `JestkSwipeRefreshLayout` (`onSizeChanged`, `ACTION_POINTER_DOWN`, live `isPullBlocked`, synthesized `ACTION_CANCEL` on `SELECTING` release, `lastObservedRawY`). |
| M36 | टाइप/फील्ड का नाम बिना grep किए लिखना (missing imports / imagined types) | 7 | Fixed pre-existing compile bug `SiteDesktopMode.kt:59` (`repo.set` → `repo.setDesktopMode`) and added missing `SiteZoomPolicy` import in `BrowserSettings.kt`. |
| M37 | Injected JS `window.__*` global / Readability block-scope leak | 1 | Caught by `tools/invariants_engine.py` & manual tail check of `Readability.js`: removed `window.__*` globals (`TranslateJsAgent.kt` now uses `Symbol.for('navai.tx.agent')` non-enumerable property; `ReaderEngine.kt` invokes `Readability`/`isProbablyReaderable` locally with `var module = undefined;`). |
| M38 | `JestkApp.kt` `festiveFade: Float` instead of `State<Float>` (repeat regression) | 4 | Added `import androidx.compose.runtime.State` and changed line 333 to `festiveFade: State<Float>` (matches `FestiveFade.alpha`). |
| M39 | Missing API-27 `Build.VERSION.SDK_INT` guard on `SafeBrowsingResponse#backToSafety` (minSdk 26) | 1 | Synced user-fixed `JestkWebViewClient.kt` with `import android.os.Build` and `if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)`. |
| M40 | `foojay-resolver-convention` plugin left in `settings.gradle.kts` & Prosto text in `CONTRIBUTING.md`/`SECURITY.md` | 1 | Synced user-fixed `settings.gradle.kts` (no foojay), `CODE_OF_CONDUCT.md`, `CONTRIBUTING.md`, `LICENSE`, `README.md`, `SECURITY.md` (all 0 Prosto hits). |
| M41 | Workflow `find app/build/outputs/apk/release -name '*.apk' | head -1` picks arbitrary ABI split | 1 | Updated `.github/workflows/build.yml` and `release.yml` to prefer `'*universal*.apk'` first with `'*.apk'` fallback. |
| M42 | `HomeCollapsingHeader` full-height opaque `Box` background would mask scrolled bookmarks after collapse | 1 | Moved surface background onto a top-anchored `graphicsLayer { scaleY }` backdrop layer shrinking 188dp → 52dp + solid `topPadding` cover above it (zero relayout, zero hidden bookmarks). |
| M43 | Used nonexistent `LocalProstoTypography.current.titleMd` in 3 files (real token is `headlineSm`) | 1 | Caught by `NAVAI_P1_VERIFY` §1 grep; fixed in `PageTranslateDialog.kt:77`, `ReaderOverlay.kt:157`, and `PageActionsSheetRows.kt:235`. |

| M44 | Missed `TabEventHandler.kt:94` mutation of removed `isPageActionsSheetVisible` setter during `ActiveSheet` migration | 1 | Caught by grep gate `(isPageActionsSheetVisible|isFeedbackSheetVisible|isFolderSheetVisible)\s*=`; migrated to `activeSheet = ActiveSheet.None, isZoomBannerVisible = false`. |
| M45 | Left unused `rememberScrollState`/`verticalScroll` imports after extracting `TranslateLanguagePicker.kt`, and dropped closing `}` on `renderFindInPageBarPreview` | 1 | Caught by `tools/guardrails.sh` + diff review before finishing; cleaned imports and restored brace (`BALANCE_ERRORS: []`, `GUARDRAILS_EXIT=0`). |
| M46 | `PageActionsSheetLogicTest.kt` asserted `stepSiteZoom(250, 5) == 250` while `SiteZoomPolicy.MAX_PERCENT == 200` | 1 | Caught by independent `NAVAI_P2_VERIFY` §7 audit; fixed assertion to `200` and added `175→200` and `200→200` checks. |
| M47 | Missing double-click guard inside `dismissSheetThen` across all 4 modal sheets | 1 | Caught by `NAVAI_P2_VERIFY` §2; added `rememberSheetDismisser` single-shot guard and wired it into `PageActionsSheet`, `PageTranslateSheet`, `SiteShieldSheet`, and `ReaderAppearanceSheet`. |
| M48 | Translate primary button left `PageTranslateSheet` open instead of auto-dismissing when starting translation | 1 | Caught by `NAVAI_P2_VERIFY` §5; wrapped `onTranslate` in `dismissWith { onTranslate(targetLang, true) }`. |
| M49 | `PageZoomBannerHost` had only `navigationBarsPadding()` and could overlap the bottom Dock when `isDockShown()` | 1 | Caught by `NAVAI_P2_VERIFY` §7; added `LocalDockBottomChrome.current + 8.dp` bottom clearance when `uiState.isDockShown()`. |

| M50 | `NestedWebView.kt` additions crossed 500-line guardrail (503) & moved extension helpers needed cross-package imports | 1 | Caught by `tools/guardrails.sh`; kept only `preRedirectUrl` on `NestedWebView`, moved `desktopReloadTargetUrl`/`recordPageStartedUrl` to `DesktopModePolicy.kt`, and added imports in `PageActionsSheet.kt` + `Workspaces.kt` (`GUARDRAILS_EXIT=0`). |
| M51 | `Workspaces.setTabWebPrefs` initially pinned empty `if` comment & naive paren check flagged `1)` comments | 1 | Removed dead `if` block and verified all modified files with string/comment-aware balance checker (`STRING_AWARE_BALANCE_ERRORS: []`). |
| M52 | `PageActionsSheet` composable reached **227 lines** (>200-line limit from `NAVAI_MASTER_VERIFY` §1 #10) | 1 | Caught during independent master QA; extracted `rememberTranslateRowText` and `launchReaderExtraction` helpers inside `PageActionsSheet.kt` (`227 → 184 lines`, file `416 non-blank lines`, `BALANCE: OK`, `guardrails.sh 6/6 PASS`). |
