<div align="center">

# NavAI

**A Next Generation AI Automation Browser**

![Release](https://img.shields.io/badge/Release-1.0.0-0B57D0?style=flat-square)
![Android Min SDK](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-34D399?style=flat-square)
![Material 3](https://img.shields.io/badge/Material-3-0B57D0?style=flat-square)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202025.12-4285F4?style=flat-square)
![Telemetry](https://img.shields.io/badge/Telemetry-None-3B82F6?style=flat-square)

Developed by **Pravej Ahmad**

[Features](#features) · [AI automation](#ai-automation) · [Install](#install) · [Privacy](#privacy) · [Build](#build-from-source)

</div>

---

**NavAI is a browser that works with you.** Your tabs live on a dock at the bottom of the screen, so you switch with one tap or a swipe, one-handed. Ads and trackers are blocked by a real engine with standard filter lists. And when you want, an AI can drive the page for you — reading it, filling forms, clicking, scrolling — with hard stops before anything irreversible.

No telemetry. No account. No ads.

---

## Quick facts

| | |
| :--- | :--- |
| **Platform** | Android 8.0+ (API 26), phones |
| **Engine** | Android System WebView |
| **Interface** | Jetpack Compose, Material 3, light and dark themes, colour per workspace or from the wallpaper |
| **Ad & tracker blocking** | adblock-rust with EasyList, EasyPrivacy, uBlock Origin, AdGuard and RU AdList |
| **AI automation** | 32 browser tools, several models at once, pause and resume, human approval at every irreversible step |
| **Telemetry** | None |
| **Languages** | English, Russian |
| **Price** | Free |

---

## Features

### Your tabs are always on the dock
Tap a tab to switch, swipe the dock up for the menu. Drag to reorder with spring physics, or drag a tab up off the dock to close it, with Undo. The dock hides while you scroll down and returns on a slight upward flick.

### Workspaces keep your contexts apart
Each workspace has its own tabs, favourites and history, with isolated cookies and logins. Pick a colour per workspace, or take the colours of your wallpaper (Material You, Android 12+), and the whole interface is tinted to match.

### Folders open in place
Group tabs into folders in the dock and in the tab grid. In the grid a folder opens right there, not in a modal dialog. When three or more tabs are open on the same site, NavAI offers to group them.

### And also

- **Tab menu:** long-press a tab to copy or share its link, find text in the page, add it to favourites or your home screen, reload or stop it, freeze it in the background, change its site settings, put it in a folder, move it to another workspace or close it.
- **Per-tab zoom:** − / % / + in the site menu, plus pinch to zoom. Zoom is per tab and survives a reload.
- **Desktop site, remembered per domain:** toggle once and that site keeps opening in desktop mode, with a "Desktop" badge in the address bar — useful for government and banking portals that hide their forms on mobile.
- **Camera and microphone:** NavAI asks before a site can use them. Allow once, always or block, and revoke access in Settings.
- **History:** open it from the dock menu, by day or by site. Each workspace keeps its own.
- **Certificate errors:** a page with an invalid certificate is not opened. NavAI says why and offers a way back.
- **Incognito tabs:** long-press "+" and pick an incognito tab. It runs in a separate profile, keeps its cookies and storage apart, saves no history, blocks screenshots and is wiped when you close it.
- **Fresh start:** come back after 30 minutes away and a new tab is waiting, with a pill that takes you back to the last one.
- **Instant loading:** a warm engine and preconnect start pages right away, a back/forward cache makes Back instant, and the previous frame stays on screen until the new page paints.
- **Search:** fling across search engines in the omnibox, or switch as you type with a prefix (`g `, `d `, `k `). Autocomplete comes from your history. You can add providers with your own URL templates.
- **Ad and tracker blocking:** requests are filtered by adblock-rust, the engine behind Brave, compiled into the app. It uses EasyList, EasyPrivacy, uBlock Origin filters, AdGuard mobile and tracking lists and RU AdList, updated in the background.
- **Cosmetic filtering and scriptlets:** ad containers are hidden without layout shifts, and uBlock Origin scriptlets run on the sites that need them.
- **Popups, cookie banners, allowlist:** popups and popunders are blocked, with a one-tap "Allow for this site". Cookie banners are dismissed by rejecting tracking cookies. Each workspace has a per-site allowlist.
- **Sites still work:** sign-ins and Cloudflare security checks are never touched by blocking or injected scripts.
- **Video:** open a YouTube video in the Clean YouTube Player. Background playback keeps audio going with the screen off; fullscreen video continues in picture-in-picture.
- **Open in app:** links that have an app (Telegram, Instagram and others) offer to open it. You can turn the offer off per site.
- **Downloads:** a download started by a page waits for your confirmation. Pause, resume and cancel. Interrupted transfers resume via HTTP `Range`.
- **Dock layouts:** choose where the dock sits, at the bottom or the top of the screen, with the address bar in it or a strip of circles only.
- **Per-tab and per-workspace switches:** turn JavaScript and the desktop User-Agent on or off for one tab or for a whole workspace.
- **Material 3 design:** light, dark or system theme, tinted by the current workspace or by your wallpaper (Material You).
- **User scripts:** add your own scripts in Settings → Advanced.
- **Export and import:** save workspaces, folders, tabs, favourites, history, settings and user scripts to one file, and add them back after a reinstall. No account, no server.
- **Settings and tour:** settings are grouped into categories with their own screens, plus a quick-toggle row and a short stories-style tour of the gestures.

---

## AI automation

NavAI exposes **32 browser tools** over a WebSocket bridge, so an AI can actually operate the page instead of only reading it.

**Tools cover:** navigation and tabs (`open-url`, `list-tabs`, `open-tab`, `switch-tab`, `close-tab`, `close-duplicate-tabs`, `reload-page`, `browser-back-forward`), reading (`inspect-screen`, `read-viewport`, `read-full-page`, `extract-table`, `extract-cards`, `extract-links-and-media`, `read-pdf-or-canvas`, `get-page-diff`), acting (`click-target`, `type-text`, `fill-form-steps`, `select-option`, `set-date-or-slider`, `press-key`, `scroll-page`, `scroll-to-element`, `wait-for-condition`), media and search (`control-media`, `find-in-page`), and diagnostics and safety (`get-clock-and-locale`, `get-bridge-health`, `request-human-step`, `execute-step-plan`, `clear-highlights`).

**It always stops and asks you** before:

- CAPTCHA
- OTP
- password fields
- file uploads
- payments
- the final submit

**Blocked entirely:** banking, UPI and UIDAI domains, and every incognito tab. Automation is **off by default**; nothing leaves the device until you connect a model yourself.

### What it does for you

- **Reads the page:** URL, title and every visible field, with sensitive ones marked manual-only.
- **Fills forms:** plain HTML and React/Angular inputs, cascading dropdowns, dates and sliders.
- **Shows its work:** a glowing cursor at the exact element, a highlight ring on the field being filled, and automatic scrolling so the action is always on screen.
- **Speed control:** Fast by default, with Normal and Slow when you ask it to slow down.
- **Several models at once:** connect as many as you like; the ✨ button in the address bar lists the connected ones, exactly one is active, and switching is one tap.
- **Pause any time:** a small floating button holds the run — the request stays open, nothing is cancelled — and resume continues from the same step. Sending the app to the background pauses it automatically.
- **Revoke means revoke:** disconnecting a model kills its token for good. Reconnecting requires a fresh token from the connected list.
- **The glow:** while a model is connected and working, a slow cyan light runs along the bottom edge of the browser. It disappears the moment the run ends.

---

## Install

Download the latest APK from the releases of this repository and install it. Android will ask you to allow installs from unknown apps the first time.

---

## Privacy

NavAI has no analytics and no telemetry. Your tabs, history, favourites and settings stay on your phone. These are the network requests the app makes besides loading the pages you open:

| What | Goes to | When |
| :--- | :--- | :--- |
| Filter lists | The list publishers (`easylist.to`, `ublockorigin.github.io`, `filters.adtidy.org`, `secure.fanboy.co.nz`, `easylist-downloads.adblockplus.org`) | About once a day on an unmetered connection, or when you tap "Update filter lists now". The lists also ship inside the APK. |
| Site icons | The site itself (`/apple-touch-icon.png`, then `/favicon.ico`) | When a page gives no icon of its own. The request carries no cookies. Google is not contacted. |
| Your AI bridge | Only the bridge you configure | Only while a connector is active. Off by default. |

Also good to know:

- NavAI asks for the list of installed apps, only to find an app that can open a link ("Open in app").
- Plain HTTP pages are allowed. NavAI warns you when a connection is not encrypted.
- Incognito tabs save no history and are wiped when you close them.
- Values typed into a form are held in memory only and wiped immediately after use.

---

## Known limitations

- **The engine is Android WebView.** Page compatibility and speed follow the WebView version on your phone. Keep Android System WebView updated.
- **No extensions.** Ad blocking is built in, with the standard lists, and you can add your own user scripts.
- **No sync.** Tabs, favourites and settings live on one phone.
- **Android 8.0 (API 26) and newer only.**
- **Distribution is by APK.** The app does not check for updates itself.
- **The blocking library is prebuilt for three ABIs:** `arm64-v8a`, `armeabi-v7a` and `x86_64`.
- **Blocking is not perfect.** A filter can break a site or miss an ad. Use "Allow for this site" when a page does not work.
- **AI automation is only as good as the model you connect.** Check every field before you submit.

---

## Build from source

You need:

- **JDK:** OpenJDK 17 or newer
- **Android SDK:** Compile SDK 36, Build Tools 36
- **Gradle:** the wrapper is included
- **Rust:** not needed. The native blocking library ships prebuilt for `arm64-v8a`, `armeabi-v7a` and `x86_64`.

```bash
# Build debug APK
./gradlew assembleDebug

# Build optimized release APK (with R8 minification)
./gradlew assembleRelease

# Run unit and Robolectric tests
./gradlew :app:testDebugUnitTest

# Check architectural invariants
python3 tools/check_invariants.py
```

### Build on GitHub Actions

- `.github/workflows/build.yml` — builds the debug and release APK on every push and on `workflow_dispatch`, and uploads them as artifacts
- `.github/workflows/ci.yml` — unit tests and lint
- `.github/workflows/release.yml` — signs and attaches the APK to a release on a `v*.*.*` tag

### Tech stack

| Layer | Choice |
| :--- | :--- |
| UI | Jetpack Compose with Material 3 (BOM `2025.12.00`) |
| Engine | Android WebView (AndroidX WebKit) with a warm WebView pool and separate profiles per workspace and for incognito |
| Content blocking | adblock-rust `0.13.5` through a JNI bridge |
| AI transport | WebSocket bridge with a JSON-RPC style tool router, per-tool timeouts and a heartbeat |
| Database | AndroidX Room |
| Networking | OkHttp and Coil |
| Concurrency | Kotlin Coroutines and `StateFlow` |
| Domain | The `domain/` layer is pure Kotlin with zero Android framework dependencies |

---

## Planned

- [ ] Cross-device sync for open tabs, favourites and settings.
- [ ] Plugins and mods on top of user scripts.
- [ ] Saved AI recipes: replay a filling sequence for a portal you use often.

---

<div align="center">

**NavAI** · Developed by **Pravej Ahmad**

</div>
