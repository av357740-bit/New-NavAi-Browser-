# Phase 11 & 12: Security Audit, 24-Point QA Matrix, Release & Windows `.exe` Plan

Date: 2026-12-25  
Version Track: `v2.0.0-alpha.1` (WebView default) → `v2.0.0-beta.1` (GeckoView default) → `v2.0.0` (Stable)  
Budget: **₹0** (zero paid servers, APIs, SDKs, or store fees)

## 1. Phase 11 — Security & Privacy Audit

| Check | Status | Evidence |
| :--- | :--- | :--- |
| Restricted Play Protect permissions | `PASS` | Verified by `tools/guardrails.sh` `[4/6]` (no SMS/accessibility/notification-listener) |
| Zero telemetry / remote analytics | `PASS` | `GeckoRuntimeConfig.telemetryEnabled = false`, `aboutConfigEnabled = false` |
| SSL/TLS verification never bypassed | `PASS` | `LoadFailureWebViewClient` & `GeckoNavigationPolicy` never call `handler.proceed()`; `serviceonline.bihar.gov.in` fixed cleanly by scoping verified Sectigo DV R36 intermediate CA strictly to `gov.in`/`nic.in` (`res/raw/sectigo_dv_r36.pem`) |
| `cleartextTrafficPermitted="false"` | `PASS` | Enforced in `res/xml/network_security_config.xml` |
| AI bridge security wall (Q11) | `PASS` | `NavAiBridgeSecurity` restricts `navai_ai` port strictly to `navai-bridge@navai.browser` background script; blocks `eval`, secret keys, and challenge pages |
| Password vault & crypto purity | `PASS` | `NavAiCrypto` (AES-256-GCM + PBKDF2 120k), `VaultSecurity` (ciphertext-only, AAD binding, 30s clipboard clear, redacted `toString()`) |
| WireGuard secret redaction | `PASS` | `WireGuardConfig.toString()` redacts `privateKey` and `presharedKey` |
| CAPTCHA / challenge page exemption | `PASS` | `GeckoPrivacyAndCoexistence` + `navai-bridge` exclude Cloudflare Turnstile, hCaptcha, reCAPTCHA, Arkose |
| 16 KB ELF alignment (Feb 2027 deadline) | `PASS` | `16/16` 64-bit `.so` libraries aligned (`phase10-perf-size-audit.md`) |
| Release signing keystore | `ACTION NEEDED` | Configure permanent `.jks` GitHub Secrets (`KEYSTORE_BASE64`, `KEY_ALIAS`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD`, `EXPECTED_CERT_SHA256`) before public release |
| Upstream license review | `ACTION NEEDED` | `FIX_REPORT_HINDI.md` / `UPGRADE_REPORT_HINDI.md` note upstream base originated from Prosto Browser (`GPL-3.0`); verify legal compliance before public distribution |

## 2. Phase 12 — 24-Point Real Device QA Matrix

1. Core browsing (HTTP/HTTPS, redirects `301/302/307/308`, back/forward)
2. `serviceonline.bihar.gov.in` opens securely (`HTTP/2 200`, valid Sectigo chain)
3. Per-site Zoom (YouTube 67% stays 67%; other sites stay 100%)
4. Per-site Desktop View (YouTube & `chromewebstore.google.com` persist until toggled off; other sites stay Mobile)
5. Manual Zoom banner has no `X`, auto-dismisses after 10s, never shows top AI banner
6. Customize Address Bar (`Home/Back/Forward/New Tab/Refresh/Extension/Favorites`) updates left-corner icon live
7. Quick Extensions bar opens from corner puzzle icon & `PageActionsSheet` 5th tile
8. Incognito isolation (cookies, zoom, desktop mode, tabs wiped on exit)
9. Workspace `contextId` isolation
10. Atomic Burn All Data clears cookies, storage, and caches
11. Multi-connection downloads, `blob:`, `data:`, `.apk`
12. Background audio playback, Fullscreen video, PiP, Widevine DRM
13. ETP `STANDARD`/`STRICT`/`OFF` & smart uBlock Origin auto-pause (Q20)
14. CAPTCHA/Turnstile/hCaptcha untouched by scripts/ad-blocking
15. Offline ML Kit Translate & Reader Mode
16. NavAI AI automation (`navai-bridge` 12s timeout + Human Pause on sensitive fields)
17. UserScripts import/export & Violentmonkey compatibility
18. Mozilla Add-ons (`.xpi`) install, enable/disable, private mode, update, uninstall (once GeckoView viewport is active)
19. Open Source Licenses dialog displays GeckoView `153.0.20260810162159`, `MPL-2.0`, source URL
20. E2EE Sync (`NavAiCrypto` round-trip, tombstone merge, QR pairing)
21. Proxy (`HTTP/HTTPS/SOCKS5/Orbot`), DoH HTTPS presets, WireGuard `.conf` parsing
22. Password Vault encryption, password generator, auto-lock, 30s clipboard wipe
23. Split-Screen vertical/horizontal drag, double-tap 50/50 reset, `< 320dp` fallback
24. Accessibility: Light/Dark theme, fontScale `1.3`, TalkBack, EN/RU parity

## 3. Honest Future Windows `.exe` Plan (8 PRs, ₹0)

Because `domain/`, `engine/core/`, `core/crypto/`, `sync/`, `proxy/`, `vault/`, and `assets/extensions/navai-bridge/` already have **zero `android.*` imports**, Windows `.exe` builds cleanly with **Compose Multiplatform Desktop + `jpackage`**:

- **W-PR #1:** Create multi-module Gradle workspace (`:core-shared`, `:android-app`, `:desktop-app`).
- **W-PR #2:** Move pure Kotlin packages (`domain/`, `engine/core/`, `core/crypto/`, `sync/`, `proxy/`, `vault/`, `SplitScreenState`) into `:core-shared`.
- **W-PR #3:** Build `:desktop-app` shell (window, tabs bar, address bar, shortcuts `Ctrl+T/W/L/Tab`, system tray).
- **W-PR #4:** Integrate Desktop browser engine (WebView2 for ~25 MB lightweight **or** Gecko/CEF desktop for `.xpi` extensions).
- **W-PR #5:** Connect shared `navai-bridge` JS extension via desktop native messaging pipe (`platform: "windows"`).
- **W-PR #6:** Connect E2EE Sync (QR pairing Android ↔ Windows), Password Vault (Windows Credential Manager/Keyring), and Proxy/DoH.
- **W-PR #7:** Connect Desktop Split-Screen (2/3 panes), Downloads, History, Bookmarks, and Workspaces (SQLite JDBC).
- **W-PR #8:** Package free signed installer (`.exe` / `.msi` via `jpackage` on GitHub Actions Windows runner — ₹0!).

## 4. Honest Note on Chrome Web Store vs Mozilla Add-ons

- **GeckoView** is Firefox's engine: it runs **Mozilla Add-ons (`.xpi`)**, **NOT** Chrome Web Store (`.crx`) packages directly.
- Equivalent popular extensions (`uBlock Origin`, `Dark Reader`, `Bitwarden`, `SponsorBlock`, `Violentmonkey`, etc.) install from `addons.mozilla.org`.
- The active browsing viewport in `alpha` currently runs on Android `WebView` for stability; wiring `GeckoViewHost` as the live tab viewport is the final step needed before extensions execute directly inside open tabs (`beta` milestone).
