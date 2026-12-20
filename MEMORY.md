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
