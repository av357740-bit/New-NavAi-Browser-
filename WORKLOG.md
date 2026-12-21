# WORKLOG — NavAI Browser Round 2 Verification

Live QA verification log (`time — item — status — files touched`).

- 2026-12-19T05:50Z — Gate 1..7A Static Code Audit — done — Read `AiBridgeClient.kt`, `AiConnectorStore.kt`, `AiDeviceKeyStore.kt`, `AiModels.kt`, `DomBridgeController.kt`, `AiFormAssistantSheet.kt`, `HumanStepPause.kt`, `SensitiveDomainGuard.kt`, `AiConnectedGlow.kt`, `SettingsAboutSection.kt`, `SettingsLicensesRows.kt`, `SettingsContentBlockingPreviewTest.kt`, `SettingsAboutSectionTest.kt`, `README.md`.
- 2026-12-19T05:52Z — Gate 2.4 Fix: Wait for `bridge_connected` WS message before emitting `ConnectedIdle` — done — `app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`.
- 2026-12-19T05:52Z — Gate 2.7 Fix: Persist `lastUsedAtMs` via `touchActiveLastUsed()` on `beginWork`, `onToolMessage`, and successful `list-tabs` test — done — `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`.
- 2026-12-19T05:52Z — Gate 4.3 Fix: Inject `automationSpeed` and `speedInstruction` into `getScreenState` JSON payload — done — `app/src/main/java/com/jestk/browser/ai/DomBridgeController.kt`.
- 2026-12-19T05:52Z — Test Sync Fix: Update `SettingsAboutSectionTest.kt` expected URL to `PRIVACY_POLICY_URL` — done — `app/src/test/java/com/jestk/browser/ui/screens/SettingsAboutSectionTest.kt`.
- 2026-12-19T05:53Z — Gate 7A Licence-Removal (private build) — done — Removed `LICENSE`, `NOTICE`, `LICENSES/`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsLicensesRows.kt`; updated `SettingsAboutSection.kt`, `SettingsContentBlockingPreviewTest.kt`, `values/strings.xml`, `values-ru/strings.xml`, `README.md`.
- 2026-12-19T05:53Z — Gate 1 Invariants & Ratchet Check — done (`PASS`) — Ran `python3 tools/check_invariants.py && python3 tools/file_size_ratchet.py`; exit 0, all 23 invariants satisfied, max modified file `AiConnectorStore.kt` = 487 lines.
- 2026-12-19T05:53Z — Gate 6 & 7A Global String & Grep Audit — done (`PASS`) — `values`/`values-ru` = `598/598`, `MISSING_R_STRING_GLOBAL: []`, `NO_AI_LOGS`, `GATE_7A_GREP` zero app/README hits, `README_HEADINGS` verified intact minus `## License`.
- 2026-12-19T05:54Z — Gate 1 Toolchain Check (`which java javac gradle adb`) — not run — `NO_ANDROID_TOOLCHAIN` (JDK/Gradle/Android SDK/adb not installed in container).
- 2026-12-19T05:54Z — Live APK / Device / Bridge runtime checks — not run — Requires Android device/emulator + live Cloudflare bridge + GitHub Actions CI APK build.
- 2026-12-19T05:54Z — AI Studio web host check (`compile_applet` + `lint_applet`) — done (`PASS`) — Build succeeded, `tsc --noEmit` clean.
- 2026-12-19T06:00Z — Round 3 Asset Generation (owner PNG `image_c2d80ca0.png`) — done — Generated `navai_logo.png` (512×512), `ic_launcher_foreground.png` (432×432, 288px safe zone), all 5 `mipmap-*/ic_launcher*.png` (`48..192`), updated `ic_launcher_monochrome.xml` & `colors.xml` (`#0A1C2A`), removed old `drawable/ic_launcher_foreground.xml`.
- 2026-12-19T06:01Z — Visual Icon Check (`view_file` on `navai_logo.png`, `ic_launcher_foreground.png`) — done (`PASS`) — Crisp centered circular emblem, zero outer ring clipping.
- 2026-12-19T06:01Z — Round 3 Home Hero (`NavAI`) & Workspace Branding — done — `NavAiIntroOverlay.kt`, `SettingsAboutSection.kt`, `HomeScreen.kt`, `WorkspacesOverviewChrome.kt`, `WorkspacesOverviewScreen.kt`, `values/strings.xml`, `values-ru/strings.xml`.
- 2026-12-19T06:02Z — Round 3 Verification (`check_invariants.py`, `file_size_ratchet.py`, `values`/`values-ru` `600/600`, XML check, drawable check, unused imports cleanup) — done (`PASS`).
- 2026-12-19T08:07Z — Round 4 (V3 Blocker): Split `WebViewContainer.kt` (352→326 lines, max fn 86) + `WebViewContainerHost.kt` (209 lines); split `JestkApp.kt` (max fn 134); split `WorkspacesOverviewScreen.kt` + `WorkspacesOverviewParts.kt` (all files ≤ 500 lines, all composables ≤ 187 lines) — done.
- 2026-12-19T08:08Z — Round 4 (V3 Guards): `.github/workflows/build.yml` (`bash ./gradlew`), `gradle/gradle-daemon-jvm.properties` (`toolchainVersion=17`), `AiModels.kt` + `AiBridgeClient.kt` + `AiConnectorStore.kt` + `SettingsAiSection.kt` (`/create`, `/list`, full JSON before truncate, HTTP 201, dedicated WS OkHttpClient `readTimeout=0`/`pingInterval=25s`, single-open socket guard + `force=true` on rotate/retry, `ConnectedIdle` strictly on `bridge_connected`), `AiConnectedGlow.kt` (bottom edge, `Working` only, `4480ms`, `0.5.dp`), `values`/`values-ru` (`home_hero_subtitle` restored, `settings_category_about_summary` cleaned) — done.
- 2026-12-19T08:08Z — Round 4 (V3 Tests): Updated 6 stale unit tests across `WebViewPoolRobolectricTest.kt`, `FeedbackBottomSheetTest.kt`, `FeedbackPromptCardTest.kt`, `SettingsScreenPreviewTest.kt`, `AdBlockerEngineTest.kt` — done.
- 2026-12-19T08:11Z — Round 4 Static Verification (`check_invariants.py`, `file_size_ratchet.py`, `593/593` strings parity, `R.string` refs, deleted licence files absent, bridge/glow/CI assertions) — done (`PASS`).
- 2026-12-19T08:11Z — Round 4 Gradle Build & Robolectric Execution — not run — `NO_ANDROID_TOOLCHAIN` (JDK/Gradle/`adb` absent; must run on GitHub Actions CI).
- 2026-12-19T08:13Z — Independent QA (VERIFY PROMPT v3) Gates 1..6 Static Audit — done (`PASS` on code/invariants/strings/licences/protocol/glow/tests; `NOT RUN` on Gradle/APK/device/live-bridge) — Read-only audit across `WebViewContainer.kt`, `WebViewContainerHost.kt`, `JestkApp.kt`, `HomeScreen.kt`, `WorkspacesOverviewScreen.kt`, `WorkspacesOverviewParts.kt`, `AiFormAssistantSheet.kt`, `AiModels.kt`, `AiBridgeClient.kt`, `AiConnectedGlow.kt`, `AndroidManifest.xml`, `app/build.gradle.kts`, `values/strings.xml`, `values-ru/strings.xml`, `README.md`, and all 5 test files.
- 2026-12-19T08:14Z — Independent QA: AI Studio host build & lint (`compile_applet` + `lint_applet`) — done (`PASS`, `tsc --noEmit` clean).
- 2026-12-19T08:15Z — Independent QA: `VERIFY_REPORT_HINDI.md` updated with full v3 gate table and honest `NOT RUN` items — done — `VERIFY_REPORT_HINDI.md`, `WORKLOG.md`.
- 2026-12-19T09:05Z — Round 5 (PLAN V4 Batch 1–2): Created 32-tool router/registry/executor, `AiRunPauseController`, `AiBrowserBridge`, SHA-256 revoked hash keystore, and 4 tool files — done.
- 2026-12-19T09:10Z — Round 5 (PLAN V4 Batch 3–5): Added heartbeat/ping-pong/45s `Stale`/75s reconnect + `device_hello` in `AiBridgeClient.kt` + `AiBridgeHttp.kt`, strict revoke persistence in `AiConnectorPersistence.kt` + `AiConnectorStore.kt`, replaced `AiFormAssistantSheet.kt`, added `AiPauseOverlay.kt`, updated `SettingsAiSection.kt`, `SettingsAiConnectorCard.kt`, `MainActivity.kt`, `JestkApp.kt`, `values/strings.xml`, `values-ru/strings.xml` — done.
- 2026-12-19T09:12Z — Round 5 Verification: `check_invariants.py` (PASS), `file_size_ratchet.py` (PASS), `compile_applet` (PASS), `lint_applet` (PASS); Gradle APK & live 32-tool device tests `NOT RUN — NO_ANDROID_TOOLCHAIN`; wrote `PLAN_REPORT_HINDI.md` — done.
- 2026-12-19T09:15Z — Independent QA (VERIFY PROMPT v4): Audited Gates 1..8 across AI/UI/strings/glow/manifest; caught & fixed 5 real defects (`unsupported_tool`, pause-aware timeout clock, ES5 `extractCards` for Android 8, `openUrl` single-load + `openTab` scheme/sensitive guard, `AiConnectorStore.kt` ≤ 500 total lines) — done.
- 2026-12-19T09:17Z — Independent QA v4 Checks: `check_invariants.py` (PASS), `file_size_ratchet.py` (PASS), `STRINGS_OK 606/606`, single `strings.xml` per folder, `REGISTERED_TOOLS (32)`, `FILES_OVER_500_TOTAL_LINES: []`, `FORBIDDEN_PRESENT: []`, `JS_OPTIONAL_CHAIN_HITS: []`, `compile_applet` (PASS), `lint_applet` (PASS); Gradle/APK/live 32-tool phone tests `NOT RUN — NO_ANDROID_TOOLCHAIN`; updated `VERIFY_REPORT_HINDI.md` — done.
- 2026-12-20T00:38Z — Live Cloudflare Bridge v1.4.0 Wire Probe (Node 22 native WebSocket, temp `navai-probe*` deviceId, cleaned up via DELETE): Discovered exact root causes of `HTTP 000` timeouts and self-induced `drops`/`offline` (`callId` vs `id`, `navai_*` snake_case names, `type:"tool_result"` reply, string `"error"`, unanswered `heartbeat` vs answered `ping`→`pong`, `"status":"ACTIVE"` vs `"state"`) — done.
- 2026-12-20T00:41Z — Applied all 5 live protocol fixes (`AiToolRouter.kt`, `AiToolRegistry.kt`, `AiToolExecutor.kt`, `AiBridgeClient.kt`, `AiBridgeHttp.kt`) and ran live E2E Node simulation against `navai-browser.av357740.workers.dev`: `CREATE 201 ACTIVE`, `PING->PONG 59ms`, `get-clock-and-locale 200 in 217ms`, error reply `200 in 215ms`, `health: online=true totalCalls=2 drops=0 avgLatencyMs=100`, `REVOKE TERMINATED`, reuse `401 authorization_required` (`check_invariants.py`, `file_size_ratchet.py`, `compile_applet`, `lint_applet` all PASS) — done.
- 2026-12-20T00:57Z — Re-verification & Exact GIF Bottom Glow + Strict Connected List — done — Caught & fixed 3 more real issues: (1) `AiToolExecutor.sendError` missing `"ok":false` (live verified `502 {"ok":false,"error":"unsupported_tool: Unknown tool: test"}` instead of swallowed `200 ok:true`), (2) `AiConnectorStore.onToolMessage` now calls `touchActiveLastUsed()` only when `AiToolRouter.handle(frame)` returns `true`, (3) `verifiedConnectorKeys` + `isConnectorConnectedAndWorking` ensures Connected AI menu (`AiFormAssistantSheet.kt`) and green dot (`SettingsAiConnectorCard.kt`) only show genuinely connected & working connectors. Extracted exact electric plasma from user GIF into transparent animated WebP (`app/src/main/res/raw/navai_working_glow.webp`, 216×65, 129 frames, 9667 ms = 40% slower / 0.60× speed, 576 KB, zero bezel, verified visually over black & white) and wired into `AiConnectedGlow.kt` at 80% opacity (20% fade) shown ONLY on `AiSessionState.Working`. Live E2E (`CREATE 201`, `PING->PONG 47ms`, `SUCCESS 200 156ms connectorIdMatched=true`, `ERROR 502`, `DELETE 200 TERMINATED`, `REUSE 401`), `check_invariants.py` (all 23 PASS), `file_size_ratchet.py` (PASS, `AiConnectorStore.kt` = 488 lines).
- 2026-12-20T03:08Z — Round 6 (NAVAI_PLAN_V6 Implementation) — done — Updated `gradle.properties`, `AndroidManifest.xml`, `themes.xml`/`values-night/themes.xml`, `SystemBarsEffects.kt`, `WebViewFactory.kt`, `JestkWebViewClient.kt`, `JestkWebChromeClient.kt`, `LoadFailureWebViewClient.kt`, `AiConnectorStore.kt`, `AiRunPauseController.kt`, `AiToolRegistry.kt`, `AiToolExecutor.kt`, `AiReadAndExtractTools.kt`, `AiSystemAndPlanTools.kt`, `AiActionOverlay.kt`, `JestkApp.kt`, `SettingsAiSection.kt`, `values/strings.xml`, `values-ru/strings.xml`; added `AiAutomationService.kt`, `ic_stat_navai_service.xml`, `DomainIdentityOverrides.kt`, `JsDialogController.kt`, `AiUiTools.kt`, `AiStepLabelTable.kt`, `AiStepLabelTableTest.kt`, `AiResumeChangeChecker.kt`, `AiQuestionController.kt`, `AiQuestionDialog.kt`, `AiTouchBlockOverlay.kt`, `AiStepStatusStrip.kt`, `MEMORY.md`, `MISTAKES.md`, `PLAN_REPORT_HINDI.md`.
- 2026-12-20T03:18Z — Independent QA (VERIFY PROMPT v6) — done (`PASS` on static gates; `NOT RUN — NO_ANDROID_TOOLCHAIN` on Gradle/APK/device) — Caught & fixed 5 real defects: (1) wired `DomainIdentityOverrides.applyForUrl` via `WorkspaceWebPrefs.applyDomainIdentityForUrl` in `JestkWebViewClient`, (2) removed remaining deprecated `statusBarColor`/`navigationBarColor` setters + unused `toArgb` in `SystemBarsEffects.kt` (`BAR_COLOR_SETTER_HITS: []`), (3) added `Log.d` WakeLock acquire/release lines in `AiAutomationService.kt` (`WAKELOCK_LOG_HITS: 3`), (4) wired `AiQuestionController.ask(...)` in `AiResumeChangeChecker.kt` when URL changes during Pause, (5) added smooth `scrollIntoView` + `delay(300L)` before typing in `AiActionTools.typeText`. Re-verified: `check_invariants.py` (all 23 PASS), `file_size_ratchet.py` (PASS), `619/619` EN/RU parity, `37` tools, `38` labels (`<40` chars, zero `"thinking"`), `OVERLAY_POINTER_HITS: []`, `LICENCE_FILES_ROOT: []`, `GLOW_WEBP_BYTES: 589654`, max touched file `493` total lines, `compile_applet` + `lint_applet` PASS.
- 2026-12-20T09:26Z — Round 7 (NAVAI_PLAN_V7 Pull-Down 3-Action Pill + Bihar RTPS Diagnostics + ActiveTabPill Fix) — done (`PASS` on static gates; `NOT RUN — NO_ANDROID_TOOLCHAIN` on Gradle/APK/device; live RTPS sandbox egress blocked `errno=104`) — Added `PullActionPill.kt` and `PageFullscreenEvents.kt`; updated `JestkSwipeRefreshLayout.kt`, `WebViewContainerHost.kt`, `WebViewContainer.kt`, `BrowserUiState.kt`, `OverlayEventHandler.kt`, `DockChrome.kt`, `DockHost.kt`, `PageViewportInsets.kt`, `SystemBarsEffects.kt`, `BackAction.kt`, `PageCoverEffect.kt`, `LoadFailureWebViewClient.kt`, `CertificateErrorEvents.kt`, `CertificateErrors.kt`, `PageEventHandler.kt`, `WebViewClientBinder.kt`, `CertificateErrorLayer.kt`, `CertificateErrorScreen.kt`, `ActiveTabPill.kt`, `CertificateFailureClientTest.kt`, `values/strings.xml`, `values-ru/strings.xml`. Verified via `check_invariants.py` (all 23 PASS), `file_size_ratchet.py` (PASS), `628/628` EN/RU parity, `BAR_COLOR_SETTER_HITS: []`, `SSL_PROCEED_HITS: []`, `DEAD_CHILD_SCROLL_CB_HITS: []`, `MISSING_R_STRING_REFS: []`, `LICENCE_FILES_ROOT: []`.
- 2026-12-20T09:44Z — Independent QA (VERIFY PROMPT v7 + Deep Codebase Audit) — done (`PASS` on static gates; `NOT RUN — NO_ANDROID_TOOLCHAIN` on Gradle/APK/device) — Caught & fixed 10 real defects beyond prompt checklist: (1) `PageCoverTest.kt` missing `PageLayer.PullActionPill` branch & `isPageFullscreen`/`isPullPillVisible` fields (would fail CI compile/test!), (2) `BrowserUiState.isPageFullscreenActive` guard + explicit reset on Home/Search/History/TabGrid/Settings/Downloads/Overlay/CertError/Video/CleanPlayer/TabSwitch/NewTab, (3) `FindInPageHost` staying open over fullscreen & stealing Back, (4) `AppNotificationPills` floating high above hidden dock in fullscreen, (5) `FavoriteRepositoryImpl.addFavorite` `Mutex` + normalized duplicate check & `ignoreCase` in `normalizeFavoriteUrl`, (6) `JestkSwipeRefreshLayout` `onSizeChanged` rotation reset, `ACTION_POINTER_DOWN`/`pointerCount > 1` pinch cancel (with `cancelCurrentGesture` kept latched), `lastObservedRawY` fallback, live `isPullBlocked` check & synthesized `ACTION_CANCEL` on `SELECTING` release (no tap-through), (7) `WebViewContainer` & `WebViewContainerHost` unified `isVideoPlaying`/`cleanPlayerVideoId` + live `isAiTouchLockActive()`, (8) `ResolveBackPressTest.kt` new fullscreen precedence & stale-state tests. Re-verified: `check_invariants.py` (all 23 PASS), `file_size_ratchet.py` (PASS), `628/628` EN/RU parity, `MISSING_R_STRING_REFS: []` (`android.R.string.ok` only), `PULL_PILL_POINTER_INPUT: []`, `PULL_PILL_HEX_COLORS: []`, `DEAD_CHILD_SCROLL_CB_HITS: []`, `BAR_COLOR_SETTER_HITS: []`, `SSL_PROCEED_HITS: []`, `LICENCE_FILES_ROOT: []`, `MISSING_IN_PAGE_COVER_TEST: []`, `EXTRA_IN_PAGE_COVER_TEST: []`, `PAGE_LAYER_ENTRIES == PAGE_COVER_TEST_CASES` (22/22).
- 2026-12-20T10:02Z — Full Cross-Round Independent Re-Verification (V3 + V4 + Bridge v1.4.0 + Glow + V6 + V7 + RTPS) — done (`PASS` on all static gates; `NOT RUN — NO_ANDROID_TOOLCHAIN` on Gradle/APK/device) — Caught & fixed 2 remaining defects: (1) removed dead unreferenced string key `ai_sheet_title` from `values/strings.xml` and `values-ru/strings.xml` (`627/627` exact parity, `MISSING_APP_R_STRING_REFS: []`), (2) split 363-line `SettingsAiSection` `@Composable` into 4 focused sub-composables in `SettingsAiSection.kt` (max `121` lines, total `461` lines). Re-verified `check_invariants.py` (all 23 PASS), `file_size_ratchet.py` (PASS), `37` tools / `38` labels (`OVER_39: []`, `HAS_THINKING: False`), `ES5` JS (`[]`), `AiConnectedGlow` (`Working`-only, `0.80f`, bottom edge, `589654` B WebP), `AiActionOverlay` / `AiStepStatusStrip` (`hideFromAccessibility`, zero `BlurMaskFilter`, zero pointer mods), `Bridge v1.4.0` (`ping`/`pong`, `callId`, `tool_result`, `ok:false`, `status` fallback, `verifiedConnectorKeys`), `BAR_COLOR_SETTER_HITS: []`, `SSL_PROCEED_HITS: []`, `DEAD_CHILD_SCROLL_CB_HITS: []`, `LICENCE_FILES_ROOT: []`, `MISSING_IN_PAGE_COVER_TEST: []`.


## 2026-12-20 — Plan v10 Part 1 (PageActionsSheet, FavoritesScreen, DOCK_TOP Default, CI & Guardrails)
- **License / Docs / ProGuard / Guardrails / CI**: Added proprietary `LICENSE`, rebranded `README.md`, updated `app/proguard-rules.pro` (Room Entity/Dao, ML Kit `-dontwarn`, `SourceFile,LineNumberTable`), added `tools/room_migration_gate.py` & `tools/guardrails.sh`, hardened `.github/workflows/{build,ci,release}.yml` (JDK 17, v1+v2+v3 signing via secrets, no debug fallback, `apksigner` v2/v3 + debug-cert rejection + optional SHA-256 pin + `aapt dump badging`/`permissions`, R8 `mapping.txt` 90-day upload), and added release signing config in `app/build.gradle.kts`.
- **State / Events / Navigation**: Added `ScreenType.FAVORITES`, `BrowserUiState.isPageActionsSheetVisible` & `isFavoritesVisible` (clears `isPageFullscreenActive`), `BrowserUiEvent.{OpenFavorites,OpenPageActionsSheet,ClosePageActionsSheet,RequestExitApp}`, `GoBackInTab` (`PageToolEvents.kt` / `PageEventHandler.kt`), `OverlayEventHandler.kt` handlers + cleanup across overlay transitions, `TabEventHandler.kt` cleanup on `OpenWorkspacesOverview`, `BackAction.kt` precedence + `resolveBackAction`, `PageCoverage.kt`, `DockChrome.kt`, `FindInPageHost.kt`, `SystemBarsEffects.kt` (also fixed `topThemeColor`→`themeColor`), `WebViewContainer.kt`, `DockMenu.kt`.
- **UI & Wiring**: Created `FavoritesScreen.kt` (291 lines), `PageActionsSheet.kt` (368 lines), `PageActionsSheetRows.kt` (470 lines), `PageActionsBottomToolbar.kt` (159 lines). Mounted `FavoritesScreen` in `AppOverlays.kt` and `PageActionsSheetHost` in `JestkApp.kt` (with `isFavoritesVisible` festive-clock gate).
- **Default Toolbar = TOP**: Switched default to `DockLayout.DOCK_TOP` in `BrowserSettings.kt` & `Mappers.kt`; added `SettingKeys.DOCK_LAYOUT_DEFAULT_TOP_V1` and one-time safe `migrateDockLayoutDefaultOnce()` in `SettingsRepositoryImpl.kt`.
- **Strings & Tests**: Added 19 strings + 1 plural in exact EN/RU parity (`646/646` strings, `8/8` plurals, `Missing R refs: []`). Updated `PageCoverTest.kt`, `DockLayoutSettingTest.kt`, `ResolveBackPressTest.kt`; added `PageActionsSheetLogicTest.kt`.
- **Verification**: `bash tools/guardrails.sh` **PASS (6/6)**; Python EN/RU & `R.*` ref check **PASS**; Python import check **0 unresolved imports** across all edited/created files (only pre-existing `JestkApp.kt` `FestiveClock` flagged). Gradle build, `apksigner`, `aapt`, and device runtime tests: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.

## 2026-12-20 (Verify v10 Part 1 — Independent QA Pass)
- `2026-12-20 06:45` — §1/§2.5/§2.7 Audits — **PASS (Static)** — `guardrails.sh` (6/6), `room_migration_gate.py` (`VERSION=21, migrations=14`), manifest perms clean, `LICENSE` proprietary clean, R8 flags verified, `applyWebPrefs` import verified (`WebViewClientBinder.kt:14`).
- `2026-12-20 06:47` — §1.3 `FestiveClock` compile blocker — **FIXED** — `app/src/main/java/com/jestk/browser/ui/JestkApp.kt` (`FestiveClock` → `FestiveClockState`).
- `2026-12-20 06:47` — §5.3 Exit "Stay" returns to sheet — **FIXED** — `app/src/main/java/com/jestk/browser/ui/JestkApp.kt` (`exitRequestedFromSheet`).
- `2026-12-20 06:47` — §5.6 Bottom toolbar 8dp spacing — **FIXED** — `app/src/main/java/com/jestk/browser/ui/overlays/PageActionsBottomToolbar.kt`.
- `2026-12-20 06:47` — §4.4 / §7.2 Gear navigation + `testTag`s — **FIXED** — `PageActionsSheet.kt`, `PageActionsSheetRows.kt` (`page_actions_translate_gear`, `page_actions_reader_gear` → `OpenSettings`).
- `2026-12-20 06:47` — §2.7.3 `README.md` strict OSS grep — **FIXED** — `README.md` (`CLEAN`).
- `2026-12-20 06:48` — Final Static Re-Check — **PASS** — `guardrails.sh` 6/6, `Unresolved project imports: []`, EN/RU `646/646` strings & `8/8` plurals (`diff=set()`).
- `2026-12-20 06:48` — §1.1/§1.5/§2/§2.5/§3–§6 Runtime/Build checks — **NOT RUN — NO_ANDROID_TOOLCHAIN** (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` absent).


## 2026-12-20 (Plan v11 Part 2 — Translate, Reader, CSS Page Zoom, Per-Site Persistence)
- `§0.5` Legacy translator check — **DONE** — Confirmed NO legacy translator or `translate.googleapis.com` call exists in app code (only an allowlist entry inside `app/src/main/assets/filters/standard/ads/ru-adlist.txt:27001`).
- `§1` ML Kit Translate (`17.0.3`, ABI splits + universal APK) — **IMPLEMENTED** — `TranslateModels.kt`, `TranslateJsAgent.kt`, `TranslateEngine.kt`, `PageTranslateDialog.kt`, `SettingsTranslateSection.kt`, `SettingsCategory.TRANSLATE`. Unsupported Indian langs (`pa/ml/or/as`) show explicit message + Google Translate fallback.
- `§2` Show Reader (official Mozilla Readability v0.6.0, Apache-2.0) — **IMPLEMENTED** — `app/src/main/assets/reader/{Readability,Readability-readerable}.js`, `ReaderModels.kt`, `ReaderHtmlBuilder.kt`, `ReaderEngine.kt`, `ReaderOverlay.kt`, `SettingsReaderSection.kt`, `SettingsCategory.READER`. Isolated WebView (`javaScriptEnabled = false`), Light/Sepia/Dark, font 100–250%, distinct failure messages.
- `§3` Real CSS Page Zoom & Per-Site Persistence — **IMPLEMENTED** — Room `site_zoom` (`VERSION=22`, `MIGRATION_21_22`, `22.json`), `SiteZoom.kt`, `SiteZoomEntity.kt`, `SiteZoomDao.kt`, `SiteZoomRepository*.kt`, `SiteZoomEngine.kt`, `PageActionsZoomRow.kt`, `WorkspaceWebPrefs.kt`, `WebViewClientBinder.kt`, `WebViewPool.kt`, `Manifest` `|fontScale`. Incognito in-memory store, fixed steps `50..200`, combined cap `200%`, live broadcast without reload, explicit `SetDomainDesktopMode`.
- `Backup` — **IMPLEMENTED** — `BackupFileCodec.VERSION` kept `1`; optional `siteZoom` array added; `PORTABLE_SETTINGS=26`, `SERVICE_SETTINGS=9` (35/35 keys, 0 missing, 0 overlap).
- `Strings & Tests` — **DONE (Static)** — EN/RU `705/705` strings, `8/8` plurals, `MISSING_R_STRING: []`. Added `SiteZoomLogicTest.kt`, `TranslateLogicTest.kt`, `ReaderLogicTest.kt`, `SiteZoomRoomTest.kt`.
- `Static Verification` — **PASS** — `bash tools/guardrails.sh` (6/6), `python3 tools/room_migration_gate.py` (`VERSION=22, migrations=15, schema verified`), `SettingKeys` 35/35, ES5 `?.` JS check 0 hits, line counts all ≤ 500.
- `Build / APK / Unit Test Execution / Device QA` — **`NOT RUN — NO_ANDROID_TOOLCHAIN`** (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` absent). Note: refresh Room `22.json` `identityHash` on first `./gradlew kspDebugKotlin`.


## 2026-12-20 (VERIFY v11 Part 2 — Strict Independent QA Pass)
- `§1` Toolchain check — **`NOT RUN — NO_ANDROID_TOOLCHAIN`** — `java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` all `ABSENT`.
- `§1` Room schema/migration gate — **PASS (Static)** — `python3 tools/room_migration_gate.py` (`VERSION=22, migrations=15, schema verified`), `22.json` present (`tables_count=12`, `has_site_zoom=True`, `identityHash=ae5cc0d821540dc1cd36ab0bd5034cd6`; refresh on first `./gradlew kspDebugKotlin`).
- `§1` Backup v1 compatibility — **PASS (Static)** — `BackupFileCodec.VERSION = 1`, optional `siteZoom` encode/decode/merge present, `SETTING_KEYS: total=35, portable=26, service=9, missing=[], overlap=[]`.
- `§1` Banned types grep (`BrowserTab|topThemeColor|FestiveClock\b`) — **HONEST PARTIAL** — `BrowserTab`: 0 hits. Pre-existing compatibility aliases/helpers remain intentionally (`Tab.kt:24 val topThemeColor`, `DynamicBarColors.kt` param `topThemeColor`, `FestiveClock.kt` `rememberFestiveClock` / `LocalFestiveClock`, zero `FestiveClock` type imports).
- `§1.5` Legacy translator & external endpoint grep — **PASS (Static)** — Zero legacy translator class/function; `translate.googleapis.com` only in comment (`TranslateEngine.kt:35`) and ad-filter allowlist (`ru-adlist.txt:27001`).
- **6 Real QA Bugs Caught & Fixed during Verify v11 Part 2:**
  1. `WorkspaceWebPrefs.kt` + `SiteZoomEngine.kt` — `broadcastSiteZoom` and `onZoomPageCommitVisible` now call `refreshEffectiveTextZoom(...)` so raising CSS `pageZoom` immediately enforces the `200%` combined `pageZoom × textZoom` cap (previously could stay temporarily uncapped until next `applyWebPrefs`).
  2. `MainActivity.kt` — Added `override fun onConfigurationChanged(newConfig: Configuration)` calling `webViewPool.broadcastSiteZoom(activeTabId)` so live WebViews react immediately when system Accessibility `fontScale` changes (since `|fontScale` is in `configChanges`).
  3. `TranslateJsAgent.kt` + `TranslateEngine.kt` — Added `buildPendingCountScript()` (returns `-1` if agent absent) and a `WeakReference<WebView>` drain loop polling every `700 ms` so long articles (>1200 nodes) and infinite-scroll `MutationObserver` additions are actually translated, self-terminating on navigation/reload/restore/`close()`.
  4. `PageEventHandler.kt` — Clear `tabTranslationStates[event.tabId]` on `OnDocumentStarted` so stale `"Translated"` badge never persists after navigating to a new page.
  5. `BrowserUiState.kt` + `AppOverlays.kt` + `BackAction.kt` — Scoped `isReaderVisible` and `ReaderOverlay` mount strictly to `readerOverlayState.tabId == activeTabId` so switching tabs never displays another tab's Reader overlay.
  6. `values/strings.xml` + `values-ru/strings.xml` — Added `formatted="false"` on `page_actions_zoom_cap_note` (`FORMAT_DIFF (excl formatted=false): []`).
- `§5` Existing invariants — **PASS (Static)** — `AiToolRegistry.kt` = **37 tools** (`38` lines incl. `data class AiToolSpec`); `ReaderOverlay.kt` uses `javaScriptEnabled = false` + `loadDataWithBaseURL`; `PageActionsSheet` + `PageActionsSheetRows` + `PageActionsZoomRow` expose all 14 main `testTag`s + 2 gear `testTag`s + 4 zoom `testTag`s.
- `§6` Final static verification — **PASS** — `bash tools/guardrails.sh` (**6/6**), `room_migration_gate.py` (**PASS**), EN/RU **705/705**, plurals **8/8**, `MISSING_R_STRING: []`, `FORMAT_DIFF: []`, `LINE_COUNTS_OVER_500: []`, `JS_CHECK` `opt_chain=0` / `window.__=0`, Gradle ML Kit `17.0.3` (`translate-play-services=False`), ABI splits `True`.
- `§1–§6` Gradle build, APK sizes, unit test execution, device screenshots/runtime checks — **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.

## 2026-12-20 (Combined 15-Point Re-Audit: NAVAI_1 + NAVAI_2 + NAVAI_3 + NAVAI_4)
- **Bug Caught & Fixed**: `.github/workflows/build.yml:59` & `.github/workflows/release.yml:65` used `find app/build/outputs/apk/release -name '*.apk' | head -1`, which picks an arbitrary ABI split APK (`arm64-v8a`/`armeabi-v7a`/`x86_64`) now that `splits.abi.isUniversalApk = true` is enabled. Updated both workflows to prefer `'*universal*.apk'` first with fallback to `'*.apk'`.
- **Final Static Gates**: `bash tools/guardrails.sh` (**PASS 6/6**), `room_migration_gate.py` (**VERSION=22, migrations=15, schema verified**), EN/RU **705/705** strings, **8/8** plurals, `MISSING_R_STRING: ['ok']` (confirmed `android.R.string.ok`), `FORMAT_DIFF: []`, `SETTING_KEYS: 35` (`PORTABLE=26`, `SERVICE=9`, `missing=[]`, `overlap=[]`), `JS_CHECK` `opt_chain=0`/`window.__=0`, `LINE_COUNTS_OVER_500: []`, `AI_TOOLS_SPEC_COUNT: 37`, `READABILITY_BYTES: 89980 / 4271`, 90/90 changed files verified existing on disk.
- **Honest Caveats**: `NO_ANDROID_TOOLCHAIN` (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` absent). Pre-existing compatibility symbols remain (`Tab.kt:24 topThemeColor`, `DynamicBarColors.kt`, `rememberFestiveClock`/`LocalFestiveClock`). `translateNeverSites`/`translateNeverLangs` are persisted rules surfaced in dialog & Settings (manual-only translation, no auto-prompt). Model downloads intentionally continue when dialog is dismissed.

## 2026-12-20 (Final Prompt Sync + Strict Audit of All 4 Docs + User Fixes)
- **Synced 7 user-provided files**: `CODE_OF_CONDUCT.md`, `CONTRIBUTING.md`, `LICENSE`, `README.md`, `SECURITY.md`, `settings.gradle.kts`, `app/src/main/java/com/jestk/browser/engine/JestkWebViewClient.kt` (`gradle.properties` already identical).
- **Caught & fixed real regression**: `app/src/main/java/com/jestk/browser/ui/JestkApp.kt:333` (`festiveFade: Float` -> `festiveFade: State<Float>`, added `import androidx.compose.runtime.State`).
- **Verified ALL 10 §1 greps**: `BrowserTab` empty, `\bFestiveClock\b` empty, `applyWebPrefs` imported in `WebViewClientBinder.kt:14`, `SafeBrowsingResponse.backToSafety` guarded by `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1`, `foojay` empty in `settings.gradle.kts`, `gradle.properties` (`-Xmx4g`, `parallel=false`), `strings.xml` EN=705/RU=705, Prosto=0 in all 5 docs, OSS license=none in `LICENSE`, `file_size_ratchet.py` EXIT 0, `guardrails.sh` PASS 6/6.
- **Build/Lint/Device status**: **`NOT RUN — NO_ANDROID_TOOLCHAIN`** (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` absent).
- **Archive generated**: `navai_changed_files_20261220.zip` (unique changed/new files preserving exact folder structure).

## 2026-12-21 — Phase 1 (`NAVAI_P1_PLAN`): Home Collapsing Header & Default Browser Row
- Implemented `HomeCollapsingHeader.kt` + refactored `HomeScreen.kt` (`LazyVerticalGrid` + fixed `contentPadding.top` + sibling `graphicsLayer`-scaled header `<= 52dp`, 0.5 snap, unbounded `isPreview` path preserved).
- Updated `HomePreview.kt` (`isFavoritesExpanded` key), `BrowserUiState.kt` (`isDefaultBrowser: Boolean? = null`), `SettingsCategoryList.kt`, `AppDialogs.kt`.
- Added `DefaultBrowserSheetRow` (`PageActionsSheetRows.kt`, `PageActionsSheet.kt`) with screen-level `rememberLauncherForActivityResult` in `JestkApp.kt`.
- Added EN/RU string `page_actions_set_default_browser` (`706/706` parity). Added `HomeCollapsingHeaderLogicTest.kt`, updated `PageActionsSheetLogicTest.kt` & `DefaultBrowserHelperTest.kt`.
- Verified: `bash tools/guardrails.sh` (**PASS 6/6**), `room_migration_gate.py` (**VERSION=22**), EN/RU **706/706**, all Phase 1 files ≤ 500 non-blank lines. Gradle/APK/unit test execution/golden PNGs: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.

## 2026-12-21 — `NAVAI_P1_VERIFY` Independent QA Pass
- **CRITICAL compile bug caught & fixed (M43)**: `LocalProstoTypography.current.titleMd` does NOT exist in `Type.kt` (real token: `headlineSm`). Fixed `PageTranslateDialog.kt:77`, `ReaderOverlay.kt:157`, `PageActionsSheetRows.kt:235`. Verified `BrowserTab|titleMd|\bFestiveClock\b` → **EMPTY**.
- **Font-scale hardening**: `HomeCollapsingHeader.kt` switched `workspace_title` `Row` to `heightIn(min = 52.dp)` + `fontSize = 28.sp, lineHeight = 34.sp` + `horizontal = 24.dp` (and added `import androidx.compose.foundation.layout.heightIn`) so `fontScale 1.3/2.0` never clips vertically.
- **New test**: Added `HomeHeaderStateRestorationTest.kt` (`StateRestorationTester`).
- **Build / Unit Tests / Visual / Device Checks**: **`NOT RUN — NO_ANDROID_TOOLCHAIN`** (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` absent).

## 2026-12-21 — Phase 2 (`NAVAI_P2_PLAN`): Sheet Auto-Dismiss, Translate Sheet, Reader Appearance, Zoom Banner & Shield Panel
- Migrated `BrowserUiState` to `sealed class ActiveSheet` (computed compatibility getters kept) + `isReaderSheetVisible` + `isZoomBannerVisible`.
- Added `ReaderFontFamily`, `WebViewPool.createReaderWebView`/`releaseReaderWebView` (+ `clearAll()`), `SiteZoomStore.resolveForUrl(globalDefaultOverride)`, `SetSiteBlocking(reload = false)`.
- Built `PageZoomBanner.kt`, `SiteShieldSheet.kt`, `TranslateLanguagePicker.kt`, `AppSheetHosts.kt`; rewrote `PageActionsSheet.kt`, `PageTranslateDialog.kt`, `ReaderOverlay.kt`; cleaned `dismissSheetThen` in `PageActionsBottomToolbar.kt`.
- Wired `JestkApp.kt` (492 non-blank lines), `AppOverlays.kt`, `PageCoverage.kt`, `WebViewContainerHost.kt`, `PageCoverEffect.kt` (`PageLayer.ZoomBanner`), `BackAction.kt`, `FindInPageHost.kt` (`!isReaderVisible`).
- Added 17 EN/RU string keys (`723/723` parity, 0 missing keys, 0 Prosto in new strings).
- Updated tests: `PageCoverTest.kt`, `PageActionsSheetLogicTest.kt`, `ResolveBackPressTest.kt`, `FindInPageBarPreviewTest.kt`, `SiteAllowlistEventsTest.kt`.
- Caught & fixed M44 (`TabEventHandler.kt:94` leftover `isPageActionsSheetVisible = false`) and M45 (unused imports in `PageTranslateDialog.kt`, brace typo in `FindInPageBarPreviewTest.kt`).
- Static gates: `bash tools/guardrails.sh` (**PASS 6/6**), `BALANCE_ERRORS: []`, `MISSING_EN/RU: []`, `OVERSIZE: []`, `EN=723/RU=723`, `DB VERSION=22`.
- Build / Lint / Unit Tests / Golden PNGs / Device checks: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.

## 2026-12-21 — `NAVAI_P2_VERIFY` Independent QA Pass
- **4 real defects caught & fixed (M46–M49)**:
  1. `PageActionsSheetLogicTest.kt`: fixed failing `stepSiteZoom(250, 5) == 250` → `200` (matches `SiteZoomPolicy.MAX_PERCENT = 200`); added transition sequence test across all 6 `ActiveSheet` variants.
  2. `PageActionsBottomToolbar.kt` + `PageActionsSheet.kt` + `SiteShieldSheet.kt` + `PageTranslateDialog.kt` + `ReaderOverlay.kt`: added `rememberSheetDismisser` single-shot double-click guard.
  3. `PageTranslateDialog.kt`: wrapped `onTranslate` in `dismissWith` so starting translation closes the sheet (§5).
  4. `PageZoomBanner.kt`: added `LocalDockBottomChrome.current + 8.dp` bottom clearance when `uiState.isDockShown()` so the live banner never overlaps the Dock.
- **Hardening**: `SiteZoomEngine.kt` `broadcastSiteZoom` falls back to pooled tab URL if `readerView.url` is momentarily blank.
- **Verified statically**: `bash tools/guardrails.sh` (**6/6 PASS**), `EN=723 / RU=723 (DIFF=[])`, `BALANCE_ERRORS: []`, `OVERSIZE: []`, `BANNED=EMPTY`, `FLAG_MUTATIONS=EMPTY`, `AppDatabase.VERSION=22`, `BackupData` 26+9=35.
- **Not run**: Gradle `lintDebug`, `assembleDebug`, `assembleRelease`, `testDebugUnitTest`, golden PNGs, TalkBack/device recording — **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.

---

## 2026-12-21 — `NAVAI_P3_PLAN` Implementation
- Implemented 3-layer precedence (`exempt -> false` > in-memory `PageDesktopOverrides` > PSL `SiteDesktopMode` > workspace > app default) with DB `VERSION = 22` and `BackupData = 26+9=35` untouched.
- Fixed UA + Client Hints + viewport (`useWideViewPort` / `loadWithOverviewMode`) + redirect-safe `loadUrl(preRedirectUrl)` + removed `onPageStarted`/`onHostResolved` UA mutation & reload loop.
- Added `DesktopModeExemptions` (`accounts.google.com`, `myaccount.google.com`, YouTube/Google sign-in paths, banking/UPI/UIDAI via `SensitiveDomainGuard.isSensitiveHost`, remote-config hook) and `USER_AGENT_METADATA` UI feature-gate with honest EN/RU messages.
- Stopped `PageActionsSheet` and `Workspaces.setTabWebPrefs` from writing global `site_desktop_mode` rules.
- Removed ONLY Desktop site + Zoom rows (+ summary entries + orphaned `SiteZoomRow` + unused imports) from `TabMenuSiteSettings.kt`.
- Updated `TabContextMenuSiteActionsTest.kt`, `WorkspaceWebPrefsTest.kt`, `TabCoordinatorWorkspaceTest.kt`, and added `DesktopModePolicyTest.kt`.
- Static verification: `bash tools/guardrails.sh` **6/6 PASS** (`VERSION=22`), `EN=725 / RU=725`, `MISSING_R_STRING: []`, `STRING_AWARE_BALANCE_ERRORS: []`, `BANNED_HITS: []`, `BackupData` 26+9=35.
- Not run: Gradle `lintDebug`, `assembleDebug`, `assembleRelease`, `testDebugUnitTest`, golden PNGs, device checks — **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.

---

## 2026-12-21 — `NAVAI_MASTER_VERIFY` (Independent QA Across P1 + P2 + P3, 61 Items)
- **Toolchain**: `java`, `javac`, `gradle`, `adb`, `aapt`, `apksigner` ALL **`MISSING`** → `BUILD: NOT RUN — NO_ANDROID_TOOLCHAIN`.
- **Totals**: **61 items** → **PASS: 43** · **FAIL: 2** (Item #10 pre-existing untouched >500/>200 files; Item #30 `autoReader` toggle not implemented) · **NOT RUN: 16** (`NO_ANDROID_TOOLCHAIN` / device / live WebView / network / recording).
- **1 defect caught & fixed in this round (M52)**:
  - `app/src/main/java/com/jestk/browser/ui/overlays/PageActionsSheet.kt`: `PageActionsSheet` composable measured **227 lines** (>200-line ceiling). Extracted `rememberTranslateRowText` and `launchReaderExtraction` helpers → **184 lines** (file **416 non-blank lines**, string/comment-aware balance `OK`).
- **Static gates re-verified after fix**:
  - `python3 tools/check_invariants.py` → `INV_EXIT=0` (23/23 invariants)
  - `python3 tools/file_size_ratchet.py` → `RATCHET_EXIT=0`
  - `bash tools/guardrails.sh` → `GUARD_EXIT=0` (6/6 PASS; `VERSION=22, migrations=15`)
  - `PageCoverTest` field sync: `BrowserUiState_FIELDS=100, MISSING=[]`
  - `SettingKeys` vs `BackupData`: `PORTABLE=26, SERVICE=9, TOTAL=35, UNCOVERED=[]`
  - `AppDatabase.VERSION = 22`, `BackupFileCodec.VERSION = 1`
  - `grep -rnE '\b(BrowserTab|titleMd|FestiveClock)\b' app/src` → `EMPTY`
  - `strings.xml`: **EN=733 (725 `<string>` + 8 `<plurals>`) / RU=733 (725 `<string>` + 8 `<plurals>`)**, `ONLY_EN=[]`, `ONLY_RU=[]`
- **Honest gaps documented**: pre-existing untouched >500-line files (`TabStripDragState.kt` 774, `SearchEngineReorderList.kt` 693) and >200-line composables (`SearchOverlay` 429, `CleanVideoPlayerOverlay` 350, `ReorderableSearchEngineRow` 258, `TabStripDragOverlays` 253, `WorkspacesOverviewScreen` 211); Item #26 inline sheet zoom slider vs live `PageZoomBanner`; Item #30 no `autoReader` toggle; Item #48 tab isolation nuance.
- **Reports & zip**: wrote `VERIFY_MASTER_REPORT_HINDI.md` and packaged `navai_master_verified_files_20261221.zip`.

---

## 2026-12-21 — Zoom Reflow, Desktop Site (1024px) & Fast Anti-CAPTCHA Search Fix
- **Root causes fixed (M53)**:
  1. **Photo-like zoom → Native Text Reflow + Auto 1024px below 67%**: Removed CSS `html { zoom }` completely from `SiteZoomEngine.kt`; switched to `SiteZoomPolicy.reflowTextZoom` (`settings.textZoom`) with readable baseline below `67%` + auto `width=1024` desktop viewport (`SiteZoom.kt`, `SiteZoomEngine.kt`, `WorkspaceWebPrefs.kt`, `PageEnhancementPolicy.kt`).
  2. **Request Desktop Site staying mobile → 1024px Forced Viewport**: Added pure ES5 `PageEnhancementPolicy.buildViewportControlScript` / `buildDocumentStartViewportScript` computing `initial-scale` from `window.screen` + `window.orientation` (never `window.innerWidth`), restoring exact original `<meta name="viewport">` (or removing injected meta), and re-syncing on `onPageFinished` for responsive SPAs (`WebViewClientBinder.kt`).
  3. **Slow search, reload flicker & CAPTCHAs → Stable Chrome Identity + Script-Free Search/Challenge Pages**: Removed unconditional `applyDomainIdentityForUrl` from `JestkWebViewClient.onPageStarted`; replaced `userAgentString = null` / raw `Android WebView` fallback in `DomainIdentityOverrides.kt` with stable sanitized Chrome UA + `Google Chrome` metadata; gated document-start viewport script OFF when normal mobile & zoom ≥ `67%` (`needsDocumentStartViewportScript`); skipped zoom, viewport override, `autoconsent`, and `installFormSubmitGuard` on all 6 search engines + challenge hosts/paths (`JestkWebViewClient.kt`, `PageEnhancementPolicy.kt`).
- **Tests added/updated**: `PageEnhancementPolicyTest.kt` (new, Robolectric), `SiteZoomLogicTest.kt` (`shouldForceDesktopViewport`, `reflowTextZoom`), `WorkspaceWebPrefsTest.kt` (stable identity fallback, search zoom skip, `needsDocumentStartViewportScript` gate).
- **Verification**:
  - `python3 tools/check_invariants.py` → `INV_EXIT=0` (23/23; fixed M54 KDoc literal in `PageEnhancementPolicy.kt`)
  - `python3 tools/file_size_ratchet.py` → `RATCHET_EXIT=0`
  - `bash tools/guardrails.sh` → `GUARD_EXIT=0` (6/6; `VERSION=22, migrations=15`)
  - All 10 modified/new `.kt` files: string/comment-aware `balance=OK`, max `436` non-blank lines (`JestkWebViewClient.kt`)
  - ES5 check: `ES5_BAD=[]` on all 3 JS blocks; **Node.js v22 runtime harness: `PASS (8/8 scenarios)`**
  - Grep: zero remaining `buildDocumentStartZoomScript`, `applyLiveCssZoom`, `setProperty("zoom"`, or `userAgentString = null` assignments
  - Compatibility locks: `AppDatabase.VERSION = 22`, `BackupFileCodec.VERSION = 1`, `BackupData = 35` keys, `strings.xml` EN `733` / RU `733` (`725 + 8`)
  - Gradle build / APK / Robolectric execution / live WebView / device tests: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**
- **Zip archive**: `navai_zoom_desktop_search_fix_20261221.zip`


### 2026-12-21 — Round 2 Deep Audit ("40% Remaining Work"), Web Verification & Speed Hardening
- **Internet research confirmed**:
  - `1024px` desktop layout viewport with screen-based `initial-scale` + `minimum-scale=0.1` for narrow split-screens.
  - `X-Requested-With` header removal was **cancelled by Google**; deprecated `setRequestedWithHeaderOriginAllowList()` must NOT be called.
  - Modern Chromium removed pinch-zoom text reflow (`NARROW_COLUMNS`); native `settings.textZoom` is required for reflow alongside pinch-zoom (`setSupportZoom(true)`, `builtInZoomControls = true`, `displayZoomControls = false`, verified intact in `WebViewFactory.kt` + `NestedWebView.kt` + `JestkSwipeRefreshLayout.kt`).
  - `WebSettingsCompat.setOffscreenPreRaster` (guarded by `WebViewFeature.OFF_SCREEN_PRERASTER`) is the recommended AndroidX wrapper for faster scrolling/tile pre-rastering.
- **7 real gaps found & fixed**:
  1. **Viewport exemptions (`PageEnhancementPolicy.kt`, `SiteZoomEngine.kt`, `WebViewClientBinder.kt`)**: Added `shouldSkipViewportOverride(url, title)` (combining search/challenge + `DesktopModeExemptions`) and static `EXEMPT_VIEWPORT_HOSTS` (`accounts.google.com`, `myaccount.google.com`, `oauth2.googleapis.com`, `accounts.youtube.com`, `signin.youtube.com`) inside JS so login/banking/UPI keep native viewport even below `67%` zoom.
  2. **Viewport ES5 edge cases (`PageEnhancementPolicy.kt`)**: Fixed duplicate & case-insensitive `<meta name="viewport">` via `querySelectorAll('meta[name="viewport" i]')` (storing/restoring `state.contents[]`), replaced deprecated `window.orientation` with `screen.orientation.angle` (fallback `window.orientation`), added guarded `orientationchange` listener (`Symbol.for("vp.rot.v1")`), and lowered `minimum-scale` from `0.25` to `0.1`.
  3. **Live zoom sync race & Reset bug (`SiteZoomEngine.kt`, `PageZoomBanner.kt`)**: Added `setPersistedZoomImmediate` / `removePersistedZoomImmediate` so normal-tab zoom updates before synchronous `broadcastSiteZoom`; Reset now sets explicit `100%` instead of removing the rule and falling back to `globalDefault`.
  4. **Desktop override redirect survival (`DesktopModePolicy.kt`)**: Normalized `http://`/`https://` and leading `www.` in `PageDesktopOverrides.pageKey(url)`.
  5. **WebView scroll/render speed (`WebViewFactory.kt`)**: Enabled `WebSettingsCompat.setOffscreenPreRaster(settings, true)` behind feature check.
  6. **Search-engine DOM scan storm (`ContentBlockingBridge.kt`)**: Forced `generichide = true` on search engines (keeping site-specific rules intact) and returned `""` immediately from `generic()` to stop full-DOM generic `MutationObserver` + JNI scans.
  7. **Challenge/CAPTCHA protection (`NetworkBlockPolicy.kt`, `content_bootstrap.js`, `autoconsent.js`)**: Added `arkose.com` and `/recaptcha/` skip guards.
- **Tests expanded**: `PageEnhancementPolicyTest.kt`, `WorkspaceWebPrefsTest.kt`, `DesktopModePolicyTest.kt`, `ContentBlockingBridgeTest.kt`.
- **Verification**:
  - `python3 tools/check_invariants.py` → `INV_EXIT=0`
  - `python3 tools/file_size_ratchet.py` → `RATCHET_EXIT=0`
  - `bash tools/guardrails.sh` → `GUARD_EXIT=0` (6/6; `VERSION=22, migrations=15`)
  - All 17 `.kt` files: string/comment-aware `balance=OK`, all prod files `<= 500` non-blank lines (max `436`)
  - Forbidden scan: `CSS_ZOOM_HITS=[]`, `UA_NULL_HITS=[]` (only KDoc prose), `ES5_BAD=[]`
  - `autoconsent.js` + `content_bootstrap.js` syntax OK (template placeholders substituted)
  - **Node.js v22 runtime harness: `14/14 PASS`** (incl. duplicate/uppercase meta, `orientationchange`, `arkose.com`, `/recaptcha/`, `accounts.google.com`, `240px` split-screen, zero `window.__*`)
  - Compatibility locks: `AppDatabase.VERSION = 22`, `BackupFileCodec.VERSION = 1`, `BackupData = 35` (`26+9`), `strings.xml` EN `725` / RU `725` (`DIFF=0`, `+8` plurals = `733/733`)
  - Gradle build / APK / Robolectric execution / live WebView / device tests: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**
- **Zip archive**: `navai_zoom_desktop_search_fix_20261221.zip` (all 22 files: 14 prod + 5 tests + 3 docs)

### 2026-12-21 — Adaptive Multi-Connection Fast Download Engine
- **Web research completed (4 parallel queries)**:
  - Optimal thread count for mobile (`8–12` sweet spot; avoiding CDN 429/IP bans and excessive TCP overhead).
  - OkHttp tuning: default `maxRequestsPerHost = 5` silently caps parallel downloads; raise `Dispatcher` (`64 / 16`) + `ConnectionPool(24, 5m)` + `retryOnConnectionFailure(true)`.
  - Safety pitfalls: silent HTTP `200` overwrite corruption, weak `W/` ETags unsafe for `If-Range`, `429`/`403`/signed URL expiry, `RandomAccessFile.seek()` race vs thread-safe `FileChannel.write(buffer, position)`, `Accept-Encoding: identity` for exact byte offsets.
  - Honest speed reality: speed tests report **Mbps** (megabits), browsers report **MB/s** (megabytes = Mbps ÷ 8); 50–60 Mbps = 6.25–7.5 MB/s max. Server-side bandwidth caps and ISP plans cannot be bypassed, only single-connection throttling/latency/Doze/I/O overhead.
- **Changes implemented (zero DB/backup/string schema changes)**:
  1. `DownloadHttpClient.kt`: `Dispatcher(64, 16)`, `ConnectionPool(24, 5m)`, `connectTimeout=20s`, `readTimeout=45s`, `writeTimeout=30s`, `retryOnConnectionFailure(true)`.
  2. `SegmentedDownloadPlan.kt` *(new)*: `chooseSegmentCount` (`<2 MB -> 1`, `2–10 MB -> 4`, `10–100 MB -> 8`, `100 MB+ -> 12`), contiguous `planSegments`, strong `ETag`/`Last-Modified` `If-Range` picker, strict `206` + `Content-Range` validator, `Retry-After` + exponential backoff with jitter, atomic `.crdownload.meta` sidecar (`SegmentStateStore`).
  3. `SegmentedDownloadRunner.kt` *(new)*: pre-allocated `RandomAccessFile` + thread-safe `FileChannel.write(buf, pos)` (`128 KB` per-worker reusable buffer), **zero-wasted-HEAD** Segment-0 stream reuse of initial `200 OK` response, final resolved CDN URL reused across all segments (preserving signed tokens & cookies), `429`/`503` backoff, clean fallback to single-stream on Range refusal.
  4. `DownloadTransfer.kt`: `128 KB` direct buffer (16× fewer syscalls, immediate small-chunk persistence), `Accept-Encoding: identity`, seamless multi-segment start/resume & single-stream fallback, `SegmentStateStore` rename/delete hooks, `200ms` UI emit with smoothed rolling speed.
  5. `HoriDownloadManager.kt`: tracks & cancels `activeExtraCalls` on Pause/Cancel so all 4–12 sockets abort immediately; deletes `.crdownload.meta` on Cancel/Retry.
  6. `HoriDownloadService.kt`: acquires `PARTIAL_WAKE_LOCK` (30m safety timeout) + `WifiLock` (`WIFI_MODE_FULL_LOW_LATENCY` API 29+ / `WIFI_MODE_FULL_HIGH_PERF` legacy) while downloads are active (including `resumeInterruptedDownloads`); throttles `notificationManager.notify()` to `650ms`.
  7. `DownloadLocations.kt`: `256 KB` copy buffer for staged/SAF delivery + `.crdownload.meta` cleanup on delete.
  8. `SegmentedDownloadTest.kt` *(new)*: tests scaling, byte-range exactness, weak ETag & offset rejection, backoff math, atomic sidecar round-trip/rename/delete, OkHttp concurrency, live `MockWebServer` parallel `206` assembly with `If-Range`, and `403` fallback.
- **Verification**:
  - `python3 tools/check_invariants.py` → `INV_EXIT=0`
  - `python3 tools/file_size_ratchet.py` → `RATCHET_EXIT=0`
  - `bash tools/guardrails.sh` → `GUARD_EXIT=0` (6/6; `VERSION=22, migrations=15`)
  - All 8 download `.kt` files: `balance=OK`, all prod files `<= 500` non-blank lines (max `449`), zero raw URL logs, Python contract + formula simulation harness `ALL_DOWNLOAD_CHECKS_AND_SIMULATIONS=PASS`.
  - Gradle build / APK / Robolectric execution / live throughput benchmarks / device tests: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.
- **Zip archive**: `navai_fast_download_engine_20261221.zip` (11 files: 7 prod + 1 test + 3 docs).


## AI Automation Reliability + Continuous Smooth Cursor + Faded Slow-Motion Glow (2026-12-21)
- **Root causes fixed**:
  1. `AiBridgeClient.kt`: completed handshake only on `bridge_connected`, missing `device_hello_ack`/`hello_ack`/`connected`/`ready` and leaving incoming tool calls stuck in `Connecting`. Now handles all ack variants and promotes cleanly on incoming tool frames.
  2. `AiToolRouter.kt`: dropped JSON-encoded string `"arguments"`, missed `"toolName"`/`"action"`/`"input"`/`"payload"`/`"call_id"`, and skipped verifying active connector when `connectorId` was omitted. Fixed via shared `extractObject` helper and `markActiveConnectorVerifiedWorking()`.
  3. `AiToolRegistry.kt`: only stripped `navai_` prefix. Now normalizes `navai_`, `browser_`, underscores, spaces, and `camelCase` (`openUrl` → `open-url`, while preserving `browser-back-forward`).
  4. `AiToolExecutor.kt`: added explicit `"ok": true` on bridge `tool_result` frames, `scheduleClearVisualTarget()` on idle, and `1200ms` cancelable grace delay before clearing `AiStepStatusController`.
  5. `AiConnectorStore.kt`: added `scheduleClearVisualTarget(2400ms)` (canceled on new target or `beginWork()`) and `markActiveConnectorVerifiedWorking()`; compacted formatting to stay at **496 lines** (≤ 500).
  6. `DomBridgeController.kt`: replaced ES2020 `document.querySelector(... )?.click()` (M16 regression) with pure ES5; swapped all mid-run instant `clearVisualTarget()` calls with `scheduleClearVisualTarget()`.
  7. `AiToolHelpers.kt`: added `withTimeoutOrNull(12_000L)` guard around `evalJs` and reusable `publishElementTarget()` helper.
  8. `AiNavAndTabTools.kt`: `openUrl` now dispatches `LoadUrl` even when called from Home/new tab before WebView inflation and waits briefly for attachment (no `!!` assertions).
  9. `AiActionTools.kt`: publishes continuous cursor target on `scrollToElement`, coordinate `clickTarget(x,y)` (now also guards submit/payment buttons), `typeText`, and `setDateOrSlider`; improves `pressKey` with `keyCode`/`which` and `Escape` blur.
  10. `AiReadAndExtractTools.kt`: added ES5-safe `CSS.escape` fallback in `inspectScreen`; converted `NodeList.forEach` to classic `for` loops in `extractLinksAndMedia`.
  11. `AiSystemAndPlanTools.kt`: clears `wv.setFindListener(null)` on completion & cancellation in `findInPage`; validates `spec.requiredArgs` and supports stringified JSON args inside `executeStepPlan`.
  12. `AiUiTools.kt`: enforces `http/https` + `SensitiveDomainGuard.isSensitive` inside `uiNewTab` when `url` is provided (M17).
- **Smooth Continuous Arrow Cursor (`AiActionOverlay.kt`)**:
  - Stays continuously visible throughout `AiSessionState.Working` (never blinks out between steps), fades gently in/out (`320/550 ms`), glides via calm `FastOutSlowInEasing` tween (`FAST=520ms`, `NORMAL=900ms`, `SLOW=1400ms`), and slows pulse breathing (`1400 → 2400 ms`). Respects `ANIMATOR_DURATION_SCALE == 0`.
- **Bottom Glow 50% More Fade + 2.5× Slow Motion (`AiConnectedGlow.kt` + `navai_working_glow.webp`)**:
  - User-directed update overriding M26 opacity/timing: `WORKING_GLOW_ALPHA = 0.40f` (exact 50% more fade from `0.80f`), slow fade-in/out (`650/950 ms`).
  - Losslessly patched all 129 `ANMF` frame delays in `app/src/main/res/raw/navai_working_glow.webp` by `2.5×` (`9667 ms → 24206 ms`, `66–150 ms → 165–375 ms`, exact same `589,654` bytes, zero re-encoding).
- **Tests Added**: `app/src/test/java/com/jestk/browser/ai/AiBridgeAndToolsTest.kt`.
- **Verification**:
  - `check_invariants.py` → `INV_EXIT=0`
  - `file_size_ratchet.py` → `RATCHET_EXIT=0`
  - `guardrails.sh` → `GUARD_EXIT=0` (6/6 PASS; Room `VERSION=22, migrations=15`)
  - All 15 modified/new AI `.kt` files: string/comment-aware balance `OK`, all ≤ 500 lines (`AiConnectorStore.kt` = 496).
  - 24/24 extracted injected JS snippets passed pure ES5 + `node --check`.
  - WebP binary verification: `RIFF/WEBP`, `216×65`, `129` frames, `24206 ms`, `589654` bytes, `DOM_ES5_FIX=OK`, `GLOW_ALPHA_0.40f=OK`.
  - Gradle build / APK / Robolectric / live WebSocket / device tests: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.
- **Master Zip Archive**: `navai_all_changes_master_20261221.zip` (all Round 1 + Round 2 + Fast Download Engine + AI Automation + WebP + 3 tracking docs).

### 2026-12-21 (17:17–17:31 UTC / 09:17–09:31 PST) — AI False-Popup Fix, Typing Preview, Continuous Overlays, Sliding Banner & Sparkle Controls
- **Changes implemented**:
  1. `AiActionBannerController.kt` *(new)*: `BannerEvent(id, text, fromRight)`, `5_000L` hold, plus sticky `isRunActive` (`15_000L` grace, immediate `forceIdle()`).
  2. `AiModels.kt`: `AiVisualTarget.previewText`, faster `AiAutomationSpeed` (`FAST 0/0`, `NORMAL 200/15`, `SLOW 550/35`), longer uptime (`HEARTBEAT=18s`, `STALE=65s`, `DISCONNECT=120s`, `MAX_PAUSE_HOLD=900s`, `RUN_IDLE_GRACE=15s`).
  3. `AiBridgeClient.kt`: `device_hello` upfront `guidance` + `15s` max reconnect backoff.
  4. `AiConnectorStore.kt` (`495` lines ≤ `500`): wired `markWorkStarted()`, `scheduleRunIdle()`, and `forceIdle()` on stop/disable/disconnect/terminate.
  5. `DomBridgeController.kt` & `AiActionTools.kt`: eliminated false `FINAL_SUBMIT`/`PAYMENT` popups (strict `inForm` + explicit `type="submit"` + word-boundary `finalSubmitRe`/`payRe`/`safeRe`, removed offscreen-element `FINAL_SUBMIT`); added `previewText` + `"Filling field"` banner + crisp preview wait; upgraded scroll to pure ES5 `requestAnimationFrame` cubic ease-in-out (`AiToolHelpers.smoothScrollToScript`).
  6. `AiToolRegistry.kt` (`38` tools), `AiStepLabelTable.kt`, `AiUiTools.kt`, `AiNavAndTabTools.kt`: added **`page-zoom`** tool (`in`/`out`/`reset`/`percent`) + action banner emitters for navigation, tabs, zoom, scroll, and typing.
  7. `AiActionOverlay.kt`: continuous via `isRunActive`, calm glide (`420/780/1200ms`), clamped neon-bordered **`previewText`** pill right beside arrow/field.
  8. `AiPauseOverlay.kt`: permanently visible via `isRunActive`, **40% fade (`alpha = 0.60f`)**, neon cyan/emerald pulsing halo.
  9. `AiConnectedGlow.kt`: continuous via `isRunActive`, **4.5 s (`4500ms`) breathing glow** up to `0.40f` max opacity over `24206ms` slow-motion WebP.
  10. `AiStepStatusStrip.kt`: continuous top strip + **thin glowing sliding capsule action banner** (`22%` height, right/left slide, `5s` hold, delayed `lastBanner` clear so exit animation completes).
  11. `PageZoomBanner.kt`: emits zoom banner on manual zoom changes.
  12. `AiFormAssistantSheet.kt`: per-connector **ON/OFF `Switch`** + prominent **Stop & turn off AI** button (keeps `isAiEnabled` ON so user can re-enable from Sparkle).
  13. `values/strings.xml` + `values-ru/strings.xml`: added `ai_menu_stop_turn_off`, `ai_menu_connector_toggle` (`727/727` + `8` plurals).
  14. `AiBridgeAndToolsTest.kt`: updated `37 → 38` tools, added `page-zoom`, `previewText`, `DISPLAY_DURATION_MS`, `RUN_IDLE_GRACE_MS`, and `AiToolHelpers.smoothScrollToScript` ES5 tests.
- **Verification**:
  - `check_invariants.py` → `INV_EXIT=0`
  - `file_size_ratchet.py` → `RATCHET_EXIT=0`
  - `guardrails.sh` → `GUARD_EXIT=0` (6/6 PASS; Room `VERSION=22, migrations=15`)
  - 18/18 modified/new `.kt` files: string/comment-aware balance `OK`, all `app/src/main/` files `≤ 500` lines (`AiConnectorStore.kt` = `495`).
  - EN/RU `strings.xml`: `727/727`, `8/8` plurals, `DUP=[]`, `DIFF=[]`, `MISSING_R_STRING_REFS=[]`.
  - 14/14 extracted injected JS blocks: `BAD_ES5=[]`, `BAD_SYNTAX=[]` (`node --check`).
  - Node.js submit/payment regex harness: `PASS=16 FAIL=0`.
  - Gradle build / APK / Robolectric / live WebSocket / device tests: **`NOT RUN — NO_ANDROID_TOOLCHAIN`**.
- **Follow-up hardening pass (`09:51–09:54 PST` / `17:51–17:54 UTC`)**:
  - `DomBridgeController.kt` (`500` lines OK): added direct DOM `el.type` check before showing `previewText` so an unflagged `password`/`file` input pauses immediately without leaking plaintext; clears `previewText = null` right after `applyFieldValue`.
  - `AiActionTools.kt` (`317` lines OK): upgraded `typeText` scroll-into-view to pure ES5 `requestAnimationFrame` cubic ease-in-out and clears `previewText = null` right after writing.
  - `AiBridgeClient.kt` (`406` lines OK): synced KDoc timing comments (`18s`/`65s`/`120s`, max backoff `15s`).
  - Re-verified: `check_invariants.py` (`0`), `file_size_ratchet.py` (`0`), `guardrails.sh` (`6/6 PASS`), balance `OK`, ES5 + `node --check` `OK`.
- **Master Zip Archive**: `navai_all_changes_master_20261221.zip` (23 changed/new files + `ZIP_MANIFEST.txt`, deduplicated, `testzip()` verified `BAD=None`).
