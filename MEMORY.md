# NavAI Browser — Project Memory (`MEMORY.md`)

## Identity & Runtime Rules
- App Name: **NavAI Browser**
- `applicationId`: `com.navai.browser` · `namespace`: `com.jestk.browser` · `versionName`: `1.0.0`
- SDKs: `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, Compose BOM `2025.12.00`
- Live Bridge: `https://navai-browser.av357740.workers.dev` (v1.4.0, WSS `/ws/device`, 32 OpenAPI tools)
- Constraints: Android only · ₹0 only · no telemetry · no paid SDK · **Proprietary `LICENSE` ("All rights reserved" — Plan v10 Part 1 overrides old V3 no-license rule; never add MIT/Apache/GPL)**
- Local Toolchain Status: `NO_ANDROID_TOOLCHAIN` (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` are unavailable here; Gradle APK build, signing verification, and on-device checks must always be reported honestly as `NOT RUN — NO_ANDROID_TOOLCHAIN`).

## Permanent Architecture Facts (Verified)
- **Connected AI Verification Gate**: A connector appears as connected/working in the Connected AI menu (and shows a green dot) ONLY when live WS state is `ConnectedIdle`/`Working`, `profile.state == ACTIVE`, `profile.enabled == true`, AND its ID is in RAM-only `AiConnectorStore.verifiedConnectorKeys`.
- **Bridge v1.4.0 Protocol**:
  - Outgoing keepalive MUST be `{"type":"ping"}` (bridge answers `{"type":"pong"}`).
  - Tool frames use `callId` and `navai_*` snake_case; `AiToolRegistry.lookup` normalizes `navai_` + `_`→`-`.
  - Tool errors MUST include `"ok": false` and string `"error"` (otherwise Bridge v1.4.0 swallows errors into HTTP 200).
  - HTTP create returns `"status": "ACTIVE"` alongside HTTP `201`.
- **Bottom Working Glow Asset**: `app/src/main/res/raw/navai_working_glow.webp` (576 KB, 216×65, 129 frames, straight alpha, 9667 ms loop = 40% slower than source GIF, `alpha = 0.80f` = 20% fade), rendered ONLY during `AiSessionState.Working`.
- **V6 Android 15/16 Architecture**:
  - `AiAutomationService` uses `foregroundServiceType="specialUse"` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` + `stopWithTask="false"` + bounded partial `WakeLock` ONLY around active tool execution.
  - `DomainIdentityOverrides` provides a per-domain UA + Client Hint override list (default OFF, DuckDuckGo model).
  - `JestkWebViewClient` upgrades main-frame `http://` navigations to `https://` for `.gov.in` / `.nic.in` / `.gov` hosts, logs redacted scheme upgrades via `UrlForLog.redact`, and triggers a `0/120/400 ms` theme color extraction burst + `WebView.setBackgroundColor`.
  - `AiToolRegistry` registers **37 tools** (32 Cloudflare bridge + 5 `ui-*` tools), with `requiresMainThread = true` dispatched on `Dispatchers.Main.immediate`.
  - `AiActionOverlay` uses `Animatable` + `spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)`, `graphicsLayer {}`, `drawWithCache` radial gradient, and `hideFromAccessibility()`.
  - `AiStepStatusStrip` uses a `~20dp` top band at `alpha = 0.20f` + `1dp` cyan hairline + 150ms debounced EN/HI/Hinglish labels (<40 chars, zero banned word).
  - `AiTouchBlockOverlay` blocks WebView touch/scroll strictly while `Working && !isPaused`, mounted below `AiPauseOverlay`.
  - `AiResumeChangeChecker` snapshots URL + form fields on Pause and diffs them on Resume (keeping owner edits).
  - `JsDialogController` parks `JsResult`/`JsPromptResult` with single-resolve UI guard and 60 s watchdog.
  - `AiQuestionController` + `AiQuestionDialog` present 2–3 suggestions + manual input while pausing AI until answered.
  - `gradle.properties`: `org.gradle.jvmargs=-Xmx3072m -XX:MaxMetaspaceSize=1024m -Dfile.encoding=UTF-8`, `kotlin.daemon.jvmargs=-Xmx4g`, `org.gradle.parallel=false`.
- **V7 Pull-Down 3-Action Pill & Page Fullscreen**:
  - `JestkSwipeRefreshLayout` hosts `PullPillState` (`IDLE`/`ARMED`/`SELECTING`) and `PullPillAction` (`BOOKMARK`/`REFRESH`/`FULLSCREEN`). Latches `SELECTING` at threshold, tracks `dx = rawX - latchedRawX` (±56 dp zones) and `lastObservedRawY` via read-only `dispatchTouchEvent` observer, cancels cleanly on `onSizeChanged` / `ACTION_POINTER_DOWN` / live `isPullBlocked`, synthesizes `ACTION_CANCEL` on `SELECTING` release (zero tap-through), suppresses native spinner via `hideNativeSpinner()`, and checks `isPullBlocked` directly in `canChildScrollUp()` (dead `setOnChildScrollUpCallback` removed).
  - `PullActionPill` mirrors `NoticePill` styling (`CircleShape`, `surfaceContainerHigh`, `FloatingMenuElevation`, 48 dp min height), non-interactive to touch, reduced-motion static fallback, registered in `PageCoverEffect` (`PullActionPill`) AND synced in `PageCoverTest` (`stateShowing` + `checked` fields).
  - Browser-level `isPageFullscreen` is separate from HTML5 video `isFullscreenCustomView`, gated everywhere through `BrowserUiState.isPageFullscreenActive` (`DockChrome`, `DockHost`, `PageViewportInsets`, `SystemBarsEffects`, `BackAction`, `FindInPageHost`, `AppNotificationPills`, `PullActionPill`), and cleared on overlays/Home/Search/TabGrid/Settings/Downloads/CertError/Video/TabSwitch/NewTab.
  - `FavoriteRepositoryImpl.addFavorite` is serialized with a `Mutex` and compares case-insensitive `normalizeFavoriteUrl(...)` to prevent duplicate rows on rapid double pulls.
  - `CleanVideoPlayerOverlay.kt` bare WebView is intentionally excluded.
- **Bihar RTPS (`serviceonline.bihar.gov.in`) Finding**:
  - Android WebView does NOT perform AIA intermediate certificate fetching; `SSL_UNTRUSTED` triggers `CertificateErrorScreen` (never bypassed with `handler.proceed()`). `LoadFailureWebViewClient` now forwards `SslError.primaryError` so the error screen distinguishes untrusted chain / domain mismatch / expired cert.
  - Narrow `ActiveTabPill` domain row uses `BoxWithConstraints` to swap the `Desktop` text pill to a compact `Icons.Default.Computer` badge below 120 dp.

- **V10 Part 1 — PageActionsSheet, FavoritesScreen, DOCK_TOP Default, CI & Guardrails**:
  - `DockMenu.kt` Settings button opens `PageActionsSheet` (`BrowserUiEvent.OpenPageActionsSheet`, blocked while AI is `Working && !isPaused`). Real Material 3 `ModalBottomSheet` (`skipPartiallyExpanded = true`, `contentWindowInsets = { WindowInsets.safeDrawing }`, drag handle hidden from a11y, localized `paneTitle`, responsive `widthIn(max = 560.dp)`). Modularized across `PageActionsSheet.kt`, `PageActionsSheetRows.kt`, and `PageActionsBottomToolbar.kt`.
  - `FavoritesScreen.kt` (`ScreenType.FAVORITES`, `BrowserUiEvent.OpenFavorites`) mirrors `DownloadsScreen.kt` layout with workspace-filtered favorites, add/open/delete actions, and safe insets. `isFavoritesVisible` clears `isPageFullscreenActive` and hides dock/find bar/festive clock.
  - Default toolbar layout switched to `DockLayout.DOCK_TOP` in `BrowserSettings.kt` and `Mappers.kt` with one-time safe migration `migrateDockLayoutDefaultOnce()` (`SettingKeys.DOCK_LAYOUT_DEFAULT_TOP_V1`), preserving existing users' saved choice.
  - Proprietary `LICENSE`, rebranded `README.md`, R8 keep rules (`@Entity`, `@Dao`, ML Kit `-dontwarn`, `SourceFile,LineNumberTable`), hardened `.github/workflows/{build,ci,release}.yml` (v1+v2+v3 signing via secrets, NO debug fallback, `apksigner`/`aapt` gates, R8 `mapping.txt` retention), `tools/room_migration_gate.py` (`VERSION=22`, 15 migrations, schema verified), and `tools/guardrails.sh`.
  - Strings parity: EN `705` / RU `705`, plurals `8/8`.
  - Plan v11 Part 2 implemented: ML Kit `translate:17.0.3` + ABI splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`, universal), Mozilla Readability v0.6.0 Show Reader (isolated WebView, JS disabled, Light/Sepia/Dark, 100–250%), Real CSS Page Zoom (`site_zoom` Room v22, `MIGRATION_21_22`, `22.json` — refresh `identityHash` on first `./gradlew kspDebugKotlin`), incognito in-memory zoom, combined 200% cap, `SettingsCategory.TRANSLATE` & `SettingsCategory.READER`, optional `siteZoom` in Backup v1 (`PORTABLE_SETTINGS=26`, `SERVICE_SETTINGS=9`), explicit `SetDomainDesktopMode`. Split `PageActionsEngineHost.kt` and `PageActionsZoomRow.kt` to keep every file ≤ 500 lines.

## Invariants That Must Always Pass
- `bash tools/guardrails.sh` (runs `check_invariants.py`, `file_size_ratchet.py`, `room_migration_gate.py`, manifest restricted-permissions check, proprietary `LICENSE` check, banned imagined-types check)
- `python3 tools/check_invariants.py` (all 23 checks, exit 0)
- `python3 tools/file_size_ratchet.py` (all source files ≤ 500 non-blank lines)
- Single `strings.xml` per `values*` folder with exact EN↔RU key parity
- Zero `BlurMaskFilter`, zero raw URLs in `Log.*`, zero unused imports, zero ES2020 `?.` in injected WebView JS
- Always list full repository paths of all changed/added files in the final chat response for GitHub upload.

- **Preserved User Fixes (`NAVAI_MY_CHANGES_AND_FIXES.md` — NEVER regress)**:
  - `settings.gradle.kts`: NO `foojay-resolver-convention` plugin (CI installs JDK 17; `gradle/gradle-daemon-jvm.properties` pins `toolchainVersion=17`).
  - `gradle.properties`: `org.gradle.jvmargs=-Xmx3072m -XX:MaxMetaspaceSize=1024m -Dfile.encoding=UTF-8`, `kotlin.daemon.jvmargs=-Xmx4g`, `org.gradle.parallel=false`.
  - `JestkApp.kt`: `festiveClock: FestiveClockState`, `festiveFade: State<Float>` (with `import androidx.compose.runtime.State`).
  - `WebViewContainer.kt` / `WebViewContainerHost.kt`: `Tab` (never `BrowserTab`), `themeColor` (never `currentTab?.topThemeColor`).
  - `WebViewClientBinder.kt`: explicit `import com.jestk.browser.engine.applyWebPrefs`.
  - `JestkWebViewClient.kt`: `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1` guard on `SafeBrowsingResponse.backToSafety` (`minSdk 26`).
  - Root docs synced (0 Prosto hits, proprietary license): `README.md`, `LICENSE` (10-section proprietary, Pravej Ahmad / NavAI), `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`.
  - `.github/workflows/build.yml` & `release.yml`: prefer `'*universal*.apk'` when ABI splits are enabled.

- **Phase 1 (`NAVAI_P1_PLAN`) — Implemented (2026-12-21)**:
  - `HomeCollapsingHeader.kt` + `HomeScreen.kt`: Live mode uses a single `LazyVerticalGrid` (full-span items, fixed `contentPadding.top`, sibling collapsing header driven strictly by `graphicsLayer` scale/alpha/translation, collapsed height `52.dp`, 0.5 snap threshold, zero `Scaffold`/`TopAppBar`, zero shadow/border). Preview mode (`isPreview = true`) preserves unbounded non-scrolling `Column` path for `HomePreview`.
  - `HomePreview.kt`: Added `uiState.isFavoritesExpanded` to `remember(...)` key list.
  - `BrowserUiState.isDefaultBrowser`: Changed from `Boolean = true` to `Boolean? = null` (`null` = unknown, hides prompt rows; `false` = shows prompt rows; `true` = hides prompt rows). Updated `SettingsCategoryList.kt` (`== false`), `AppDialogs.kt` (`== true`).
  - `PageActionsSheetRows.kt` + `PageActionsSheet.kt` + `JestkApp.kt`: Added `DefaultBrowserSheetRow` strictly between divider and Settings row (`testTag("page_actions_default_browser")`), gated by `shouldShowDefaultBrowserRow(uiState.isDefaultBrowser)`. `ActivityResultLauncher<Intent>` hosted at screen level in `JestkApp.kt` so OS return callback updates `UpdateDefaultBrowserStatus` even after sheet closes.
  - DB `VERSION` kept at **22** (zero migrations). EN/RU strings parity: **706 / 706**.
  - Unit tests: added `HomeCollapsingHeaderLogicTest.kt` + `shouldShowDefaultBrowserRow_onlyShowsWhenExplicitlyFalse` in `PageActionsSheetLogicTest.kt`; updated `DefaultBrowserHelperTest.kt` defaults to `isNull()`.

- **Phase 2 (`NAVAI_P2_PLAN`) — Implemented (2026-12-21)**:
  - Single `sealed class ActiveSheet` (`None`, `PageActions`, `Translate`, `Shield`, `Feedback`, `Folder`) replacing 3 separate sheet booleans on `BrowserUiState` (kept read-only computed compatibility getters so unrelated files/tests stay clean).
  - Added `isReaderSheetVisible`, `isZoomBannerVisible`, `ReaderFontFamily` (`SANS_SERIF`, `SERIF`), `SetSiteBlocking(reload = false)`, `SiteZoomStore.resolveForUrl(..., globalDefaultOverride)`, and `WebViewPool.createReaderWebView` / `releaseReaderWebView` (also released in `clearAll()`).
  - Screen-level `AppSheetHosts.kt` mounts `PageActionsSheetHost`, `TranslateSheetHost`, and `ShieldSheetHost` sharing one screen-level `rememberCoroutineScope()` with `dismissSheetThen` (`hide -> wait -> !isVisible -> onClosed -> after`, rethrows `CancellationException`). Keeps `JestkApp.kt` at 492 non-blank lines (<= 500).
  - Extracted `TranslateLanguagePicker.kt` so `PageTranslateDialog.kt` stays well under 500 non-blank lines.
  - `PageZoomBannerHost` mounted inside `JestkMainViewport` + `PageLayer.ZoomBanner` (no pill auto-dismiss timeout, single-source zoom resolution).
  - Updated `PageCoverage.kt`, `WebViewContainerHost.kt`, `BackAction.kt` (`ReaderSheet > Reader > Feedback/Folder/Translate/Shield > ... > PageActionsSheet > ZoomBanner`), `FindInPageHost.kt` (`!isReaderVisible`), and EN/RU `strings.xml` (**723/723** exact parity, 0 Prosto hits in new strings).
  - DB `VERSION` kept at **22** (0 migrations); `BackupData` untouched.
  - Honesty choices: NO fake bilingual/auto-translate toggles (ML Kit offline engine has none); Shield stats clearly labeled as total blocked across all sites matching `HomePrivacyCard`.
- **Phase 2 Independent QA (`NAVAI_P2_VERIFY`) — Fixed & Verified Statically (2026-12-21)**:
  - Caught & fixed 4 real defects (M46–M49): `stepSiteZoom(250, 5) == 200` test bug, `rememberSheetDismisser` double-click guard on all 4 sheets, Translate button auto-dismiss, and `PageZoomBannerHost` bottom Dock clearance (`LocalDockBottomChrome`).
  - Also added pooled-tab URL fallback in `SiteZoomEngine.broadcastSiteZoom` for `readerWebViews` and expanded `activeSheet_flagsAreMutuallyExclusiveAcrossTransitions` across all 6 `ActiveSheet` variants.
  - Confirmed `BackupData.kt` untouched (`PORTABLE=26, SERVICE=9, TOTAL=35`), `AppDatabase.VERSION=22`, `EN=723 / RU=723`, `guardrails.sh` 6/6 PASS.

- **Phase 3 (`NAVAI_P3_PLAN`) — Desktop/Mobile, Precedence, Site Settings Cleanup (2026-12-21)**:
  - Added pure `engine/DesktopModePolicy.kt` (`resolveDesktopMode`, PSL `normalizeRegistrableDomain` reusing OkHttp `topPrivateDomain()`, in-memory `PageDesktopOverrides` with reactive `version` `StateFlow`, `DesktopModeExemptions`, `isMobileRedirectPair`, and `NestedWebView` pre-redirect extensions).
  - Exposed pure `SensitiveDomainGuard.isSensitiveHost(host)` so banking/UPI/UIDAI guardrails are reused cleanly without `android.net.Uri`.
  - Updated `SiteDesktopMode.kt` to use PSL lookup (no `indexOf('.')` dot-walking) and added `SiteDesktopModeSync.removeDomain`.
  - Kept `webPrefsFor` signature unchanged (8 production callers + 2 tests) and routed `TabPill.kt` through `webPrefsFor`.
  - Fixed `WorkspaceWebPrefs.kt` (viewport `useWideViewPort`/`loadWithOverviewMode`, real Client Hints restore, exemption guard, removed blind `state.prefs == prefs` early return, reload pre-redirect URL via `loadUrl` instead of blind `reload()`).
  - Removed UA mutation & `webView.reload()` from `WebViewClientBinder.onHostResolved` (`onPageStarted`); added `onBeforeMainFrameNavigation` hook in `WebViewClientHooks`/`JestkWebViewClient`.
  - Stopped writing global site rules (`SetDomainDesktopMode`) from `PageActionsSheet.kt` and `Workspaces.setTabWebPrefs`. Page desktop choice stays in-memory only (cleared on navigation/reset/close/workspace delete); DB `VERSION` stays **22** and `BackupData` stays **26+9=35**.
  - Honesty note: kept UA `(X11; Linux x86_64)` + Client Hints `platform="Linux"` consistent (real Chrome Android Desktop Site behavior, avoiding Windows/Linux fingerprint mismatch).
  - `TabMenuSiteSettings.kt`: removed ONLY Desktop site + Zoom rows, orphaned `SiteZoomRow`, unused imports, and summary lines; kept Ad blocking, JavaScript, Back, `onWebPrefsChange`, and `TabContextMenuSections.TabMenuWebPrefsRows` intact.
  - EN/RU `strings.xml` exact parity (**725/725**), `guardrails.sh` **6/6 PASS** (`VERSION=22`), `STRING_AWARE_BALANCE_ERRORS: []`.
  - Legacy `site_desktop_mode` rows kept untouched (user should be asked before any wipe).

- **Master QA Verify (`NAVAI_MASTER_VERIFY`, 2026-12-21 — 61 Items)**:
  - **Build status**: `NOT RUN — NO_ANDROID_TOOLCHAIN` (`java`, `javac`, `gradle`, `adb`, `aapt`, `apksigner` missing).
  - **Counts**: Total **61** → **PASS: 43** · **FAIL: 2** (#10 pre-existing untouched >500/>200 files; #30 `autoReader` toggle absent) · **NOT RUN: 16**.
  - **Fix applied (M52)**: Extracted `rememberTranslateRowText` and `launchReaderExtraction` in `PageActionsSheet.kt` (`227 → 184` composable lines; file `416` non-blank lines; balance `OK`).
  - **Hard constants verified**: `AppDatabase.VERSION = 22` (`migrations=15`, no `23.json`), `BackupFileCodec.VERSION = 1`, `BackupData` **26 + 9 = 35** (`UNCOVERED=[]`), `PageCoverTest` **100/100** fields covered, `strings.xml` **EN=733 / RU=733** (`725 <string> + 8 <plurals>`), banned grep `EMPTY`, `check_invariants.py` / `file_size_ratchet.py` / `guardrails.sh` all exit `0`.
  - **What to remember for device verification**: Run `./gradlew :app:lintDebug assembleDebug assembleRelease testDebugUnitTest`, test live WebView `navigator.userAgentData.mobile`, `Sec-CH-UA*` headers, `getCurrentWebViewPackage`, `m.*` redirects, 8-vs-9+ bookmark scroll, HWUI scroll bars, TalkBack, dark/light/font-scale 1.3–2.0, and backup export/import on a real Android device.
  - **Do not touch without explicit user request**: legacy `site_desktop_mode` DB rows, pre-existing untouched oversized files (`TabStripDragState.kt`, `SearchEngineReorderList.kt`), or `TabContextMenuSections.TabMenuWebPrefsRows`.

- **Zoom Reflow, Desktop Site (1024px) & Anti-CAPTCHA Search Fix (2026-12-21)**:
  - **Zero CSS `html { zoom }`**: `SiteZoomEngine.kt` uses native WebView `settings.textZoom` via `SiteZoomPolicy.reflowTextZoom(...)` (`>= 67%` scales text cleanly; `< 67%` keeps legible baseline while auto-enabling the `1024px` desktop viewport).
  - **1024px Desktop Viewport (`PageEnhancementPolicy.kt`)**: Pure ES5 (`var`/`function`, `window.top !== window`, `Symbol.for("vp.orig.v1")`, no `window.__*`, no `matchMedia` patch). Computes `initial-scale` from `window.screen` + `window.orientation` (never `window.innerWidth`), restores exact original `<meta name="viewport">` (or removes injected meta), and re-syncs in `WebViewClientBinder.onPageFinished` when desktop mode or zoom `< 67%` is active.
  - **Zero-Overhead Document-Start Gate**: `needsDocumentStartViewportScript` skips registering any document-start script when `desktopUa == false` and all zoom rules are `>= 67%`.
  - **Stable Chrome Identity (No UA Flip-Flop)**: `JestkWebViewClient.onPageStarted` NO LONGER calls `applyDomainIdentityForUrl`; `DomainIdentityOverrides.applyForUrl` NO LONGER sets `userAgentString = null` or restores raw `Android WebView` metadata — it preserves sanitized Chrome UA + `Google Chrome` Client Hints.
  - **Script-Free Search & Challenge Pages**: `PageEnhancementPolicy.shouldSkipPageEnhancements` skips zoom overrides, viewport overrides, `autoconsent`, and `installFormSubmitGuard` on all 6 search engines (`google`, `duckduckgo`, `brave`, `kagi`, `ecosia`, `startpage`, plus `bing`/`yahoo`/`baidu`/`qwant`/`ya.ru`/`yandex`) and challenge hosts/paths (`challenges.cloudflare.com`, `hcaptcha.com`, `arkoselabs.com`, `recaptcha.net`, `/cdn-cgi/challenge-platform`, `/recaptcha/`, `"Just a moment..."`).
  - **DB & Backup untouched**: `AppDatabase.VERSION = 22`, `BackupFileCodec.VERSION = 1`, `BackupData = 35` keys, `strings.xml` EN/RU `733/733`.


- **Round 2 Deep Audit & Speed Hardening (2026-12-21)**:
  - **Web-verified facts**: Google cancelled `X-Requested-With` removal (never call deprecated `setRequestedWithHeaderOriginAllowList`); modern Chromium has no pinch-zoom text reflow (use native `settings.textZoom` + keep pinch-zoom enabled); `WebSettingsCompat.setOffscreenPreRaster` is the AndroidX standard for faster tile pre-rastering.
  - **Viewport exemptions**: `PageEnhancementPolicy.shouldSkipViewportOverride` combines search/challenge + `DesktopModeExemptions` (`EXEMPT_VIEWPORT_HOSTS` in JS) and gates `SiteZoomEngine.kt` + `WebViewClientBinder.kt`.
  - **Viewport ES5 hardening**: Multi-meta `querySelectorAll('meta[name="viewport" i]')` save/restore (`state.contents`), `screen.orientation.angle` (fallback `window.orientation`), guarded `orientationchange` listener (`Symbol.for("vp.rot.v1")`), `minimum-scale=0.1` for narrow split-screens.
  - **Zero-lag zoom & Reset**: `SiteZoomStore.setPersistedZoomImmediate`/`removePersistedZoomImmediate` called before `broadcastSiteZoom`; Reset writes explicit `100` (never falls back to `globalDefault`).
  - **Redirect-safe Desktop override**: `PageDesktopOverrides.pageKey` normalizes `http://`/`https://` and leading `www.`.
  - **Search speed & CAPTCHA protection**: `ContentBlockingBridge` forces `generichide=true` & returns `""` from `generic()` on search engines (keeps site-specific rules, kills generic `MutationObserver` storm); `NetworkBlockPolicy.kt`, `content_bootstrap.js`, and `autoconsent.js` skip `arkose.com` and `/recaptcha/`.
  - **Pre-rastering**: `WebViewFactory.kt` enables `WebSettingsCompat.setOffscreenPreRaster(settings, true)` behind feature check.
  - **Compatibility locks untouched**: `AppDatabase.VERSION = 22`, `BackupFileCodec.VERSION = 1`, `BackupData = 35` (`26+9`), `strings.xml` EN/RU `725/725` (`733/733` with plurals).
  - **Toolchain**: `NO_ANDROID_TOOLCHAIN` (all static + 14/14 Node.js harness pass; Gradle/APK/device tests NOT RUN).

- **Adaptive Multi-Connection Download Engine (2026-12-21)**:
  - **OkHttp (`DownloadHttpClient.kt`)**: `Dispatcher(maxRequests=64, maxRequestsPerHost=16)`, `ConnectionPool(24, 5m)`, `retryOnConnectionFailure=true`.
  - **Parallel Range Policy (`SegmentedDownloadPlan.kt`)**: `<2 MB -> 1`, `2–10 MB -> 4`, `10–100 MB -> 8`, `100 MB+ -> 12` connections; strict `206` + `Content-Range` check; strong `ETag` (reject `W/`) / `Last-Modified` for `If-Range`; atomic `.crdownload.meta` sidecar (zero DB schema change, `AppDatabase.VERSION = 22`).
  - **Worker Engine (`SegmentedDownloadRunner.kt`)**: pre-allocated `RandomAccessFile` + `FileChannel.write(buf, pos)`, `128 KB` reusable per-worker buffer, Segment-0 reuses initial `200 OK` response (no wasted `HEAD`), all segments reuse final resolved redirect URL + `DownloadCookies` tag + `Accept-Encoding: identity`, `429`/`503` backoff + jitter, clean fallback to single-stream on `200`/`403`/`405`/`501`/resource change.
  - **Power & I/O (`HoriDownloadService.kt`, `DownloadTransfer.kt`, `DownloadLocations.kt`)**: `128 KB` direct buffer on single-stream (no `BufferedOutputStream` delay for small chunks), `256 KB` buffer on staged delivery, `PARTIAL_WAKE_LOCK` + `WifiLock` (`LOW_LATENCY`/`HIGH_PERF`), `650ms` notification throttle.
  - **Toolchain**: `NO_ANDROID_TOOLCHAIN` (guardrails 6/6 + balance + logic simulation PASS; Gradle/APK/device throughput NOT RUN).

- **AI Automation Fix + Continuous Cursor + Slow Faded Glow (2026-12-21)**:
  - **Bridge & Routing (`AiBridgeClient.kt`, `AiToolRouter.kt`, `AiToolRegistry.kt`, `AiToolExecutor.kt`, `AiConnectorStore.kt`)**: Handshake completes on `bridge_connected`/`device_hello_ack`/`hello_ack`/`connected`/`ready` or first tool frame; parses stringified JSON `arguments`/`args`/`params`/`input`/`payload` & extra name keys (`toolName`/`action`/`tool_name`); normalizes `navai_`/`browser_`/`_`/`camelCase` across all 37 tools; sends explicit `"ok": true` on bridge `tool_result`; `scheduleClearVisualTarget(2400ms)` + `1200ms` status grace keep UI continuous; `AiConnectorStore.kt` = 496 total lines (≤ 500).
  - **DOM & Tool Hardening**: ES5 fix in `DomBridgeController.kt:388`, `withTimeoutOrNull(12s)` + `publishElementTarget()` in `AiToolHelpers.kt`, Home-tab WebView wait in `AiNavAndTabTools.kt`, continuous target publishing + coord submit/payment guard + `keyCode`/`Escape` blur in `AiActionTools.kt`, ES5 `CSS.escape` fallback & classic loops in `AiReadAndExtractTools.kt`, `findListener` cleanup + `executeStepPlan` requiredArgs/stringified-args check in `AiSystemAndPlanTools.kt`, `http/https` + `SensitiveDomainGuard` in `AiUiTools.kt`.
  - **Visuals (`AiActionOverlay.kt`, `AiConnectedGlow.kt`, `navai_working_glow.webp`)**: Arrow stays continuously visible while `Working`, calm `FastOutSlowInEasing` glide (`520/900/1400ms`), pulse `2400ms`. Bottom glow user-directed update: `WORKING_GLOW_ALPHA = 0.40f` (50% more fade from `0.80f`), fade `650/950ms`, lossless 2.5× ANMF patch (`9667ms → 24206ms`, 129 frames, `589654` bytes).
  - **Test**: `app/src/test/java/com/jestk/browser/ai/AiBridgeAndToolsTest.kt`.
  - **Master Zip**: `navai_all_changes_master_20261221.zip`.
  - **Toolchain**: `NO_ANDROID_TOOLCHAIN` (guardrails 6/6, 24/24 ES5 + `node --check`, WebP integrity PASS; Gradle/APK/live WS/device NOT RUN).

- **AI False-Popup Fix, Live Preview, Continuous Overlays, Sliding Banner & Sparkle Controls (2026-12-21)**:
  - **Strict Critical-Only Popups (`DomBridgeController.kt`, `AiActionTools.kt`)**: Removed false `FINAL_SUBMIT` pause on offscreen elements; strict `inForm` + explicit `type="submit"` + word-boundary `finalSubmitRe` / `payRe` / `safeRe` (zero substring `'pay'` traps).
  - **Sticky Run Presence & Glowing Action Banner (`AiActionBannerController.kt`, `AiStepStatusStrip.kt`, `AiConnectorStore.kt`)**: `isRunActive` holds for `15_000L` grace between steps and clears immediately on `setAiEnabled(false)`, `setConnectorMode(false)`, `disconnectWebSocket()`, and `terminateAll()`. Thin glowing capsule banner slides in from right/left at `22%` viewport height (`coerceIn(58.dp, 180.dp)`), holds `5_000L`, and slides cleanly out (with delayed `lastBanner` clear so exit animation plays).
  - **Arrow Typing Preview & Smooth Scroll (`AiModels.kt`, `AiToolHelpers.kt`, `AiActionOverlay.kt`, `AiActionTools.kt`)**: `AiVisualTarget.previewText` renders a neon-bordered clamped pill right beside the arrow/field before typing; faster `AiAutomationSpeed` (`FAST 0/0`, `NORMAL 200/15`, `SLOW 550/35`) & calm glide (`420/780/1200ms`); pure ES5 `requestAnimationFrame` cubic ease-in-out scrolling.
  - **Permanent Play/Pause & Breathing Bottom Glow (`AiPauseOverlay.kt`, `AiConnectedGlow.kt`)**: Play/Pause stays visible throughout `isRunActive` with `alpha = 0.60f` (40% fade), neon cyan/emerald halo; bottom glow breathes softly every `4_500ms` (`0.45f..1.0f` × `0.40f` max opacity) over `24206ms` slow-motion WebP.
  - **38 Tools + Sparkle Controls (`AiToolRegistry.kt`, `AiUiTools.kt`, `AiStepLabelTable.kt`, `AiFormAssistantSheet.kt`, `PageZoomBanner.kt`)**: Added `page-zoom` tool (`in`/`out`/`reset`/`percent`); Sparkle bottom sheet now has per-connector ON/OFF `Switch` + prominent **Stop & turn off AI** button (leaving `isAiEnabled` ON so user can re-enable from Sparkle). `strings.xml` EN/RU parity: **727/727** + 8 plurals.
  - **Connection Resilience (`AiBridgeClient.kt`, `AiModels.kt`)**: `HEARTBEAT=18s`, `STALE=65s`, `DISCONNECT=120s`, max reconnect backoff `15s`, pause ceiling `900s`, upfront `guidance` in `device_hello`. (External AI models still enforce their own safety policies on mock tests/content.)
  - **Toolchain**: `NO_ANDROID_TOOLCHAIN` (guardrails 6/6, balance 18/18, 14/14 JS ES5 + `node --check`, 16/16 regex harness PASS; Gradle/APK/device NOT RUN).
