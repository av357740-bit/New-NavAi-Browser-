# NavAI Browser — Project Memory (`MEMORY.md`)

## Identity & Runtime Rules
- App Name: **NavAI Browser**
- `applicationId`: `com.navai.browser` · `namespace`: `com.jestk.browser` · `versionName`: `1.0.0`
- SDKs: `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, Compose BOM `2025.12.00`
- Live Bridge: `https://navai-browser.av357740.workers.dev` (v1.4.0, WSS `/ws/device`, 32 OpenAPI tools)
- Constraints: Android only · ₹0 only · no telemetry · no paid SDK · **never re-add licence files**
- Local Toolchain Status: `NO_ANDROID_TOOLCHAIN` (`java`, `javac`, `gradle`, `adb` are unavailable here; Gradle APK build and on-device checks must always be reported honestly as `NOT RUN — NO_ANDROID_TOOLCHAIN`).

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

## Invariants That Must Always Pass
- `python3 tools/check_invariants.py` (all 23 checks, exit 0)
- `python3 tools/file_size_ratchet.py` (all source files ≤ 500 non-blank lines)
- Single `strings.xml` per `values*` folder with exact EN↔RU key parity
- Zero `BlurMaskFilter`, zero raw URLs in `Log.*`, zero unused imports, zero ES2020 `?.` in injected WebView JS
- Always list full repository paths of all changed/added files in the final chat response for GitHub upload.
