# NavAI Browser

A free, open-source Android browser built on **Prosto**, with a tab dock, workspaces,
built-in ad blocking, per-tab zoom, per-site desktop mode and **AI form automation**.

- Developer: **Rayen** ([@av357740-bit](https://github.com/av357740-bit))
- Package: `com.navai.browser` · Version 1.0.0
- Platform: Android 8.0 (API 26) and newer
- Licence: **GPL-3.0**
- Free: no ads, no telemetry, no account

---

## Features

**Browsing**
- Tab dock at the bottom, tab folders and workspaces
- Incognito tabs in a separate profile, wiped when closed
- Bookmarks, history, downloads, find in page
- Fullscreen video, background audio, picture-in-picture
- Reader mode, dark theme, custom search engines

**Privacy**
- Built-in ad and tracker blocking with updatable filter lists
- No analytics, no crash reporting, no Firebase
- Site icons fetched from the site itself, never from Google
- SSL errors always blocked, mixed content never allowed

**This build adds**
- **Per-tab zoom** — − / % / + in the site menu, plus pinch to zoom
- **Desktop site, remembered per domain** — toggle once and that site stays in desktop mode
- **AI form automation** — an AI can read a page and fill its fields, with hard safety stops
- **AI-connected glow** — a slow cyan light along the top edge while a connector is working

---

## AI form automation

The browser can hand a page snapshot to an AI and fill the fields it returns.

**It always stops and asks you** before:
CAPTCHA · OTP · password fields · file uploads · payments · the final submit.

**Blocked entirely:** banking, UPI and UIDAI domains, and incognito tabs.
Automation is **off by default**; nothing leaves the device until you connect a connector.

Two modes:
1. **Copy-paste** — no server needed: copy the page snapshot, paste the AI's JSON reply, fill.
2. **Connector** — generate a token, point it at your own bridge, rotate or terminate any time.

---

## Install

Download the latest APK from [Releases](https://github.com/av357740-bit/New-NavAi-Browser-/releases)
and install it. Android will ask you to allow installs from unknown apps.

---

## Build

Everything builds on GitHub Actions — no Android Studio needed.

- `.github/workflows/build.yml` — builds the debug and release APK on every push and on
  `workflow_dispatch`, and uploads them as artifacts
- `.github/workflows/ci.yml` — unit tests and lint
- `.github/workflows/release.yml` — signs and attaches the APK to a GitHub release on a `v*.*.*` tag

Release signing uses four repository secrets: a base64 keystore, its alias, the keystore
password and the key password. Without them the workflow falls back to a debug-signed APK.

Local build, with a JDK 17 and the Android SDK:

```bash
./gradlew assembleDebug
./gradlew assembleRelease
Tech stack
Kotlin · Jetpack Compose (Material 3) · AndroidX WebKit · Room · WorkManager · OkHttp · Coil · adblock-rust via a prebuilt JNI bridge

Privacy
No usage telemetry is collected. The app contacts only:

ad-block filter list hosts, to refresh the lists
a site's own origin, for its favicon
your own AI connector, if you configure one
No personal data is stored. Values typed into a form are held in memory only and wiped immediately after use.

Credits and licence
NavAI Browser is a modified version of Prosto Browser by Supscott (https://github.com/Supscott/Prosto), licensed under the GNU General Public License v3.0.

Changes in this version: rebrand, per-tab zoom, per-domain desktop mode, AI form automation, AI-connected glow effect, CI pipeline and cleanup.

Because this is a GPL-3.0 work, the complete source of this modified version is published in this repository. If you distribute the app, you must keep this licence and the credit above, and make the corresponding source available.

See LICENSE [blocked] and LICENSES [blocked] for the full texts and third-party notices.
