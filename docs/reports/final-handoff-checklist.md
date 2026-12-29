# NavAI Browser — Final Handoff Checklist (`PR #1` → `PR #37`)

**Budget:** **₹0 (100% Free, Zero Paid Servers/SDKs/Certificates)**  
**Repository:** `https://github.com/av357740-bit/New-NavAi-Browser-`

## Direct Downloads (No ZIP)
- **Android Release `.apk`:** `https://github.com/av357740-bit/New-NavAi-Browser-/releases/download/latest/navai-browser-latest.apk`
- **Android Debug `.apk`:** `https://github.com/av357740-bit/New-NavAi-Browser-/releases/download/latest/navai-browser-debug-latest.apk`
- **Windows `.exe` Installer:** `https://github.com/av357740-bit/New-NavAi-Browser-/releases/download/latest/NavAiBrowser-1.0.0.exe`

---

## Completed Engineering Checklist
- [x] **CI & Guardrails Green (`PR #1`):** Architectural invariants, Room migration gate, EN/RU localization parity, Play Protect permission checks.
- [x] **Android GeckoView 153 Engine (`PR #3`–`#18`, `#26`):** Real `.xpi` WebExtension runtime, `GeckoRuntimeHolder`, session pool, permissions, downloads, media/PiP, shared `navai-bridge`, explicit install consent dialog.
- [x] **Android UX & Real-Device Fixes (`PR #19`, `#25`, `#28`, `#30`, `#34`, `#36`):**
  - [x] Per-site zoom & desktop mode + 10s auto-dismiss zoom banner.
  - [x] ServicePlus Bihar TLS compatibility scoped strictly to `gov.in`/`nic.in`.
  - [x] Right-edge customizable address-bar shortcut + explicit `Save` button.
  - [x] Single-row 5-tile menu (`Favorites`, `History`, `Downloads`, `Workspaces`, `Extensions`).
  - [x] Search infinite-reload fix (`hasPainted`/`isLoading` `StateFlow`s + blank-only initial load guard).
  - [x] Slim **52 dp** root-bottom Extensions strip with real cached icons (`ExtensionIconView`).
  - [x] Reference-matched `Manage Extensions` screen (`Beta` badge, grouped list, `ExtensionActionBottomSheet`).
  - [x] Live interactive `GeckoView` extension popup sheet (`ExtensionPopupSheetView`).
- [x] **Security, Sync, Vault & Split-Screen (`PR #20`–`#24`, `#29`):** Shared pure-Kotlin `:core-shared` modules (`NavAiCrypto`, E2EE Sync, Proxy/DoH/WireGuard, Password Vault, `SplitScreenState`) + 16 KB ELF alignment check.
- [x] **Windows `.exe` Desktop Suite (`PR #27`, `#29`–`#37`):**
  - [x] Multi-module Gradle setup (`:core-shared`, `:desktop-app`).
  - [x] Desktop shell, engine pool, native messaging pipe, sync/vault/proxy bridge, 2/3-pane split, library & SQLite DDL.
  - [x] Free GitHub Actions `jpackage` + WiX Windows `.exe` installer workflow (`build-windows.yml`).
  - [x] Direct Release uploads (no `.zip`) + auto-incrementing CI `versionCode` + cached fallback keystore.
  - [x] Real JDK 17 GUI window (`NavAiDesktopWindow`) with tabs, navigation, split-screen, Library, Dark/Light theme, `Ctrl+T/W/L/R/D/H/Tab`.
  - [x] Zero-dependency local persistence (`~/.navai-browser/library.tsv`).
  - [x] Zero-bloat **native Edge/Chrome App Mode launcher** (`DesktopChromiumLauncher`) for heavy JS sites on Windows (`0 MB` extra).

---

## Remaining Owner / Future Items (Honest Status)
- [ ] **Permanent Android Signing Keystore (Owner Action):** Add `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD`, and `EXPECTED_CERT_SHA256` to GitHub Secrets so updates stay permanently in-place across years.
- [ ] **Real-Device Final Smoke Test (Owner Action):** Install the latest `.apk` on your Android phone and verify bottom Extensions strip, real icons, live popup, search, and ServicePlus Bihar; install `NavAiBrowser-1.0.0.exe` on Dell Latitude 3380 (`More info → Run anyway` due to unsigned ₹0 build).
- [ ] **Upstream License Review (Owner Action):** Verify GPL-3.0 obligations from the original base codebase (`Prosto Browser` by Supscott) before public distribution.
- [ ] **Optional Future Enhancement — Embedded Native Windows Engine:** If you later want full JavaScript + `.xpi` extensions *inside* the `.exe` window itself (instead of using the **App** button to launch installed Edge/Chrome), integrate a native WebView2 or Gecko Desktop runtime (~150–250 MB download for Gecko).
