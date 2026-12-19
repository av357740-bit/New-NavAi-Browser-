# NavAI Browser

**A free, open-source Android browser with a tab dock, built-in ad blocking and AI form automation.**

[![Release](https://img.shields.io/badge/Release-1.0.0-0B57D0.svg?style=flat-square)](https://github.com/av357740-bit/New-NavAi-Browser-/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPL_v3-3B82F6.svg?style=flat-square)](https://www.gnu.org/licenses/gpl-3.0)
[![Android Min SDK](https://img.shields.io/badge/Android-8.0%20%2F%20API%2026-3DDC84.svg?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)
[![Material 3](https://img.shields.io/badge/Material-3-0B57D0.svg?style=flat-square&logo=materialdesign&logoColor=white)](https://m3.material.io)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202025.12-4285F4.svg?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![PRs Welcome](https://img.shields.io/badge/PRs-welcome-brightgreen.svg?style=flat-square)](CONTRIBUTING.md)

[Features](#features) · [AI automation](#ai-form-automation) · [Install](#install) · [Privacy](#privacy) · [Known limitations](#known-limitations) · [Build](#build-from-source) · [Contributing](#contributing)

If NavAI Browser is useful to you, a ⭐ helps others find it.

---

**NavAI Browser keeps every tab in sight.** The dock at the bottom of the screen shows them all, so you switch with one tap or a swipe, one-handed. Ads and trackers are blocked by a real engine with standard filter lists, and the app sends no telemetry.

What makes it different: an **AI can read the page and fill a form for you** — with hard stops before anything irreversible.

---

## Quick facts

|  |  |
| :--- | :--- |
| **Platform** | Android 8.0+ (API 26), phones |
| **Engine** | Android System WebView |
| **Interface** | Jetpack Compose, Material 3, light and dark themes, colour per workspace or from the wallpaper |
| **Ad & tracker blocking** | [adblock-rust](https://github.com/brave/adblock-rust) with EasyList, EasyPrivacy, uBlock Origin, AdGuard and RU AdList |
| **AI automation** | Optional, off by default, manual approval at every irreversible step |
| **Telemetry** | None |
| **Languages** | English, Russian |
| **Price and licence** | Free, GPL-3.0 |

---

## Features

### Your tabs are always on the dock
Tap a tab to switch, swipe the dock up for the menu. Drag to reorder with spring physics, or drag a tab up off the dock to close it, with Undo. The dock hides while you scroll down and returns on a slight upward flick.

### Workspaces keep your contexts apart
Each workspace has its own tabs, favourites and history, with isolated cookies and logins. Pick a colour per workspace, or take the colours of your wallpaper (Material You, Android 12+), and the whole interface is tinted to match. Pull the dock up and let go to choose one from a carousel, like Android Recents.

### Folders open in place
Group tabs into folders in the dock and in the tab grid. In the grid a folder opens right there, not in a modal dialog. When three or more tabs are open on the same site, NavAI offers to group them.

### And also

- **Tab menu:** long-press a tab to copy or share its link, find text in the page, add it to favourites or to your home screen, reload or stop it, freeze it in the background, change its site settings, put it in a folder, move it to another workspace or close it.
- **Per-tab zoom:** − / % / + in the site menu, plus pinch to zoom. Zoom is per tab and survives a reload.
- **Desktop site, remembered per domain:** toggle once and that site keeps opening in desktop mode, with a "Desktop" badge in the address bar. Useful for government and banking portals that hide their forms on mobile.
- **Camera and microphone:** NavAI asks before a site can use them. Allow once, always or block, and revoke access in Settings.
- **History:** open it from the dock menu, by day or by site. Each workspace keeps its own.
- **Certificate errors:** a page with an invalid certificate is not opened. NavAI says why and offers a way back.
- **Incognito tabs:** long-press "+" and pick an incognito tab. It runs in a separate profile, keeps its cookies and storage apart, saves no history, blocks screenshots and is wiped when you close it. A violet dock and a mask badge show you are in one.
- **Fresh start:** come back after 30 minutes away and a new tab is waiting, with a pill that takes you back to the last one.
- **Instant loading:** a warm engine and preconnect start pages right away. Tab history is restored, a back/forward cache makes Back instant, and the previous frame stays on screen until the new page paints, so there is no blank flash.
- **Search:** fling across search engines in the omnibox, or switch as you type with a prefix (`g `, `d `, `k `). Autocomplete comes from your history, with a shortcut to a tab that already has the page open. You can add providers with your own URL templates.
- **Ad and tracker blocking:** requests are filtered by [adblock-rust](https://github.com/brave/adblock-rust), the engine behind Brave, compiled into the app. It uses EasyList, EasyPrivacy, uBlock Origin filters, AdGuard mobile and tracking lists and RU AdList, updated in the background.
- **Cosmetic filtering and scriptlets:** ad containers are hidden without layout shifts, and uBlock Origin scriptlets run on the sites that need them.
- **Popups, cookie banners, allowlist:** popups and popunders are blocked, with a one-tap "Allow for this site". Cookie banners are dismissed by rejecting tracking cookies (you can turn this off). Each workspace has a per-site allowlist, and the Home screen shows live statistics of blocked ads and trackers.
- **Sites still work:** sign-ins and Cloudflare security checks are never touched by blocking or injected scripts.
- **Video:** open a YouTube video in the Clean YouTube Player, without distractions or ads. Turn on background playback in Settings and audio and video keep playing with the screen off. Fullscreen video continues in picture-in-picture when you leave the app, and turns to landscape on its own.
- **Open in app:** links that have an app (Telegram, Instagram and others) offer to open it. You can turn the offer off per site.
- **Downloads:** a download started by a page waits for your confirmation. Pause, resume and cancel. Interrupted transfers resume via HTTP `Range`. Search and sort the list, and choose the folder new files go to. NavAI asks before downloading a file you already have, and a failed download says so in an in-app pill.
- **Dock layouts:** choose where the dock sits, at the bottom or the top of the screen, with the address bar in it or a strip of circles only. Switches in Settings turn the search button, the close button and the address on or off.
- **Per-tab and per-workspace switches:** turn JavaScript and the desktop User-Agent on or off for one tab or for a whole workspace.
- **Material 3 design:** light, dark or system theme, and the interface takes the colour of the current workspace. On Android 12 and newer that colour can be your wallpaper's (Material You); a new install starts with it.
- **User scripts:** add your own scripts in Settings → Advanced. They need a recent Android System WebView.
- **Export and import:** save workspaces, folders, tabs, favourites, history, settings and user scripts to one file in Settings → Advanced, and add them back after a reinstall or on another phone. No account, no server. The file is not encrypted and leaves out incognito tabs and sign-ins.
- **Settings and tour:** settings are grouped into six categories with their own screens, plus quick-toggle tiles for the switches you use most. A short stories-style tour shows the gestures; start it from the Home screen card or from Settings → About.

---

## AI form automation

NavAI can hand a snapshot of the current page to an AI and fill the fields it returns.

**It always stops and asks you** before:

- CAPTCHA
- OTP
- password fields
- file uploads
- payments
- the final submit

**Blocked entirely:** banking, UPI and UIDAI domains, and every incognito tab. Automation is **off by default**; nothing leaves the device until you connect a connector yourself.

### Two modes

1. **Copy-paste (no server):** copy the page snapshot, paste the AI's JSON reply, fill. Works offline from any AI chat.
2. **Connector:** generate a token in Settings → AI, point it at your own bridge, and rotate or terminate it whenever you like.

### The glow

While a connector is connected and working, a slow cyan light runs along the top edge of the browser, with a faint border — nothing loud, nothing cartoonish, and it disappears the moment you disconnect.

---

## Install

| Source | Link | Notes |
| :--- | :--- | :--- |
| GitHub release | [Releases](https://github.com/av357740-bit/New-NavAi-Browser-/releases) | Android 8.0+ (API 26+). All versions and checksums are on the Releases page. |
| Obtainium | Add this repository in Obtainium | Installs NavAI Browser and its updates from GitHub Releases. |
| Source | [Build from source](#build-from-source) | No Rust needed. |

Android will ask you to allow installs from unknown apps the first time.

---

## Privacy

NavAI Browser has no analytics and no telemetry. Your tabs, history, favourites and settings stay on your phone. These are the network requests the app makes besides loading the pages you open:

| What | Goes to | When |
| :--- | :--- | :--- |
| Filter lists | The list publishers (`easylist.to`, `ublockorigin.github.io`, `filters.adtidy.org`, `secure.fanboy.co.nz`, `easylist-downloads.adblockplus.org`) | About once a day on an unmetered connection, or when you tap "Update filter lists now". The lists also ship inside the APK. |
| Site icons | The site itself (`/apple-touch-icon.png`, then `/favicon.ico`) | When a page gives no icon of its own, for example on a favourite you have not opened lately. The request carries no cookies. Google is not contacted: the default search engines use icons bundled in the app, and a site with no icon gets a letter tile. Local addresses are skipped. |
| Your AI connector | Only the bridge URL you configure | Only while a connector is active. Off by default. |

Also good to know:

- NavAI asks for the list of installed apps, only to find an app that can open a link ("Open in app").
- Plain HTTP pages are allowed. NavAI warns you when a connection is not encrypted.
- Incognito tabs save no history and are wiped when you close them. The sites you visit still see your connection, as in any browser.
- Values typed into a form are held in memory only and wiped immediately after use.

---

## Known limitations

- **The engine is Android WebView, not a bundled Chromium.** Page compatibility and speed follow the WebView version on your phone. Keep Android System WebView updated.
- **No extensions.** Ad blocking is built in, with the standard lists, and you can add your own user scripts. Add-ons are planned.
- **No sync.** Tabs, favourites and settings live on one phone. Cross-device sync is planned.
- **Android 8.0 (API 26) and newer only.** There is no iOS or desktop version.
- **Distribution is by APK.** The app does not check for updates itself: use Obtainium, or download the new APK from GitHub Releases.
- **The blocking library is prebuilt for three ABIs:** `arm64-v8a`, `armeabi-v7a` and `x86_64`.
- **Blocking is not perfect.** A filter can break a site or miss an ad. Use "Allow for this site" when a page does not work.
- **AI automation is only as good as the model you connect.** It is a helper, not a guarantee — check every field before you submit.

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

# Check architectural invariants (domain purity, script stealth, file size)
python3 tools/check_invariants.py
```

### Build on GitHub Actions

Everything can be built in the cloud, with no Android Studio:

- `.github/workflows/build.yml` — builds the debug and release APK on every push and on `workflow_dispatch`, and uploads them as artifacts
- `.github/workflows/ci.yml` — unit tests and lint
- `.github/workflows/release.yml` — signs and attaches the APK to a GitHub release on a `v*.*.*` tag

Release signing uses four repository secrets: a base64 keystore, its alias, the keystore password and the key password. Without them the workflow falls back to a debug-signed APK.

### Tech stack

| Layer | Choice |
| :--- | :--- |
| UI | Jetpack Compose with Material 3 (BOM `2025.12.00`) |
| Engine | Android WebView (AndroidX WebKit) with a warm WebView pool, separate profiles per workspace and for incognito, and nested scroll integration |
| Content blocking | [adblock-rust](https://crates.io/crates/adblock) `0.13.5` through a JNI bridge |
| Database | AndroidX Room 2.6 |
| Networking | OkHttp 4.12 and Coil 2.7 |
| Concurrency | Kotlin Coroutines and `StateFlow` |
| Domain | The `domain/` layer is pure Kotlin with zero Android framework dependencies |

---

## Planned

- [ ] **Cross-device sync:** secure cloud synchronization for open tabs, favourites and settings.
- [ ] **Plugins and mods:** community add-ons on top of user scripts.
- [ ] **Smarter AI recipes:** save a filling sequence for a portal you use often, and replay it with one tap.

---

## Contributing

Bug reports, ideas and pull requests are welcome. Check the existing [issues](https://github.com/av357740-bit/New-NavAi-Browser-/issues) or open a new one. See [CONTRIBUTING.md](CONTRIBUTING.md) for the dev setup, tests and commit style, and [SECURITY.md](SECURITY.md) to report a security problem privately.

---

## License

NavAI Browser is licensed under the [GNU General Public License v3.0 (GPL-3.0)](LICENSE).

It is a modified version of an upstream GPL-3.0 Android browser; the original copyright notices
are retained in the source files and in [NOTICE](NOTICE), and the full source of this modified
version is published in this repository.

The native content-blocking library statically links [adblock-rust](https://crates.io/crates/adblock/0.13.5)
(Brave Software), licensed under the [Mozilla Public License 2.0](LICENSES/MPL-2.0.txt).
The bundled filter lists and their licences are listed in [`LICENSES/filter-lists.md`](LICENSES/filter-lists.md).
