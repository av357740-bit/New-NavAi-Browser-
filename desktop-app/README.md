# NavAI Browser Desktop (`:desktop-app`)

Pure-Kotlin desktop module sharing `:core-shared` with Android — packaged for **₹0** on GitHub Actions via JDK 17 `jpackage`.

## Direct Downloads (No ZIP)
Once `main` builds complete:
- **Windows Installer (`.exe`):** `https://github.com/av357740-bit/New-NavAi-Browser-/releases/download/latest/NavAiBrowser-1.0.0.exe`
- **Android Release APK (`.apk`):** `https://github.com/av357740-bit/New-NavAi-Browser-/releases/download/latest/navai-browser-latest.apk`
- **Android Debug APK (`.apk`):** `https://github.com/av357740-bit/New-NavAi-Browser-/releases/download/latest/navai-browser-debug-latest.apk`

## Completed Windows Roadmap (`W-PR #1` → `W-PR #8`)
- **W-PR #1 (PR #27):** Multi-module Gradle workspace (`:app`, `:core-shared`, `:desktop-app`).
- **W-PR #2 (PR #29):** 11 pure-Kotlin core files + 5 JVM tests moved verbatim into `:core-shared`.
- **W-PR #3 (PR #30):** `DesktopShellState` (tabs, shortcuts, tray actions).
- **W-PR #4 (PR #31):** `DesktopEngine` (WebView2/Gecko `.xpi` profiles, LRU pool, atomic burn).
- **W-PR #5 (PR #32):** `DesktopNativeMessagingPipe` (4-byte LE framing, Q11 security wall, `platform: "windows"`).
- **W-PR #6 (PR #33):** `DesktopSyncVaultProxy` (QR E2EE sync, ciphertext vault/auto-lock, proxy/DoH/kill switch).
- **W-PR #7 (PR #34):** `DesktopLibraryAndSplit` (2/3-pane split, downloads, history, bookmarks, workspaces, SQLite DDL).
- **W-PR #8 (PR #35):** `.github/workflows/build-windows.yml` (`windows-latest`, JDK 17 `jpackage` + WiX `.exe` installer, direct Release upload).

## Local Commands
```bash
./gradlew :core-shared:test :desktop-app:test
./gradlew :desktop-app:installDist
./gradlew :desktop-app:run
```
