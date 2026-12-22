# NavAI Browser — MEGA ULTRA MASTER PLAN (v2.1 — FINAL)
## GeckoView + Real Extensions + Sync + Proxy/VPN + Password Vault + Split-Screen + Future Windows `.exe` Ready

---

# 🚫💰 **सख्त नियम #1: ₹0 BUDGET — ZERO INVESTMENT (एक पैसा भी खर्च नहीं करना है!)**

> ## **इस पूरे प्रोजेक्ट में ₹1 भी खर्च नहीं होगा — सब कुछ 100% मुफ़्त (FREE) में ही बनेगा!**
> - **कोई पेड सर्वर नहीं** · **कोई पेड SDK नहीं** · **कोई पेड API नहीं** · **कोई पेड VPN सर्वर नहीं** · **कोई पेड स्टोर शुल्क (\$25 Play Store भी ज़रूरी नहीं — GitHub Releases से सीधा फ्री APK!)**
> - **अगर भविष्य में कभी कोई काम बिना पैसे के संभव न हो, तो उसे ज़बरदस्ती पेड बनाने के बजाय साफ़ रोककर यूज़र को 100% फ्री विकल्प ही देना है!**

| ज़रूरत | हमारा 100% मुफ़्त (₹0) समाधान | खर्च |
| :--- | :--- | :-: |
| **ब्राउज़र इंजन (Android)** | Mozilla GeckoView (MPL-2.0, `maven.mozilla.org`) | **₹0** |
| **असली एक्सटेंशन स्टोर** | Firefox Add-ons (`addons.mozilla.org` / `.xpi`) | **₹0** |
| **कोड होस्टिंग + Auto Build/Test CI** | GitHub + GitHub Actions Free Tier | **₹0** |
| **ऐप रिलीज़ / डाउनलोड** | GitHub Releases (सीधा signed APK — \$25 Play शुल्क नहीं!) | **₹0** |
| **ऐप साइनिंग चाबी (Keystore)** | खुद की `keytool` से बनी स्थायी `.jks` फ़ाइल | **₹0** |
| **AI Automation Bridge** | अपना Cloudflare Worker Free Tier (`workers.dev`) | **₹0** |
| **Cloud E2EE Sync** | Cloudflare Free Tier / Google Drive AppData / WebDAV | **₹0** |
| **Proxy / DNS-over-HTTPS (DoH)** | HTTP/HTTPS/SOCKS5/Orbot + Cloudflare/Quad9/AdGuard DoH | **₹0** |
| **VPN सपोर्ट** | User-owned WireGuard config import (`VpnService`, Zero paid servers!) | **₹0** |
| **Password Vault** | Local AES-256-GCM + Android Keystore + Argon2id + Biometric | **₹0** |
| **Offline Translation** | Google ML Kit On-Device Translate (No API bill!) | **₹0** |
| **Reader Mode** | Mozilla Readability v0.6.0 (On-device JS!) | **₹0** |
| **भविष्य का Windows `.exe`** | Kotlin + Compose Multiplatform Desktop + `jpackage` | **₹0** |
| **Telemetry / Analytics** | **NONE** (Zero tracking!) | **₹0** |

---

> **स्थिति (Status):** फाइनल अनुमोदित मास्टर रोडमैप — Saved in GitHub at `docs/plans/geckoview-extensions-master-plan.md`.
>
> **चार बड़े लक्ष्य (4 Core Goals):**
> 1. **असली एक्सटेंशन सपोर्ट** (uBlock Origin, Dark Reader, Bitwarden, SponsorBlock, Violentmonkey आदि) — **Mozilla GeckoView** इंजन लगाकर।
> 2. **बड़े प्रीमियम फीचर्स — ₹0 + Zero Telemetry:**
>    - **Cloud Sync** (Android ↔ भविष्य का Windows `.exe` End-to-End Encrypted Sync)
>    - **Built-in Proxy / DoH / VPN** (SOCKS5/HTTP/HTTPS Proxy + DNS-over-HTTPS + User-owned WireGuard config import)
>    - **Encrypted Password Vault + Passkeys** (`play-services-fido` चालू — Quetta/Chrome/Firefox जैसा आधुनिक अनुभव!)
>    - **Split-Screen / Dual Pane** (2 वेबसाइट एक साथ बगल-बगल!)
> 3. **हल्का, तेज़ और मज़बूत** — कम MB (`arm64-v8a` ~75–110 MB लक्ष्य), कम RAM/बैटरी खपत, 16 KB page size compliance (Feb 2027 deadline!), और कोई पुराना फीचर/टेस्ट न टूटे।
> 4. **भविष्य में Windows (`.exe`) के लिए तैयार** — आज सिर्फ़ Android बनेगा, पर कोड इस तरह साफ़ बँटा रहेगा कि कल Windows `.exe` बनाने में **जीरो दोबारा लिखना (Zero Rewrite)** पड़े।

---

## 🔍 1. पूरी रिपॉज़िटरी और `ZIP_MANIFEST` का सच (Positives + Negatives Audit)

> **ईमानदार जाँच नोट:** अभी रिपॉज़िटरी में कोई `.zip` फ़ाइल मौजूद नहीं है — केवल **`ZIP_MANIFEST.txt`** है, जो पिछली अपलोड की गई `navai_all_changes_master_20261221.zip` (23 फ़ाइलें) की सूची है। वे सभी बदलाव पहले ही `main` ब्रांच में मर्ज हो चुके हैं (साथ ही हमारा **PR #1** भी `main` पर जुड़ चुका है, जिससे 3 अटकने वाले CI टेस्ट अब हरे/PASS हैं)।

### 1.1 आज के असली नंबर (Verified Codebase Snapshot)

| हिस्सा | आज की असली गिनती | GeckoView / नए फीचर्स में असर |
| :--- | :--- | :--- |
| **`android.webkit.*` फ़ाइलें** | **64 Kotlin फ़ाइलें** | धीरे-धीरे `engine/core/` इंटरफ़ेस के पीछे जाएँगी |
| **`evaluateJavascript` कॉल** | **21 फ़ाइलें** (`DomBridgeController.kt`: 19, `BackgroundPlaybackController.kt`: 6, `AiSystemAndPlanTools.kt`: 4, `AiResumeChangeChecker.kt`: 4, `PipVideoFill.kt`: 3, आदि) | GeckoView में `evaluateJavascript` नहीं होता → **`navai-bridge` WebExtension** से बदलेंगी |
| **`CookieManager` कॉल** | **3 फ़ाइलें** (`WebViewPoolProfiles.kt`, `DownloadHttpClient.kt`, `CleanVideoPlayerOverlay.kt`) | GeckoView Cookie Jar अलग है → नया **Cookie Bridge** |
| **Pure Kotlin `domain/`** | **48 फ़ाइलें (`ZERO android.* imports`)** | **Windows `.exe` के लिए पहले से 100% तैयार!** |
| **`engine/` Subsystems** | `download/` (12), `media/` (6), `translate/` (3), `reader/` (3), `userscript/` (3), `adblock/` (45+) | हर subsystem साफ़ बँटा है — reuse करना आसान है |
| **`di/AppContainer.kt`** | Manual DI + idempotent `shutdown()` (`webViewPool` अभी hardcoded) | यहीं `enginePool`, `extensionManager`, `vaultRepo`, `proxyManager`, `syncManager` जुड़ेंगे |
| **Assets / Raw साइज़** | `app/src/main/assets/` = **9.4 MB**, `res/raw/` = **580 KB** | बेसलाइन पता है; नया GeckoView साइज़ इससे तुलना करेंगे |
| **Room Database** | **Version 22** (15 migrations, `room_migration_gate.py`) | `v23` Extensions, `v24` Vault & Sync metadata |
| **Backup Schema** | `BackupData.kt` (`PORTABLE_SETTINGS=26`, `SERVICE_SETTINGS=9`, Total 35) | हर नई `SettingKeys.*` को दोनों में से एक में डालना अनिवार्य (टेस्ट चेक करता है!) |
| **AI Automation** | **38 Tools** + Compose Overlays (`AiActionOverlay`, `AiStepStatusStrip`, `AiPauseOverlay`, `AiConnectedGlow`) | Compose Overlays **100% बिना बदले** चलेंगे |
| **Test Suite & CI** | **2664+ यूनिट टेस्ट**, `guardrails.sh` (6/6), 23 invariants, `≤500 lines/file` | हर PR में हरे (PASS) रहने चाहिए |

### 1.2 इस प्रोजेक्ट की ताक़त (**POSITIVES — इन्हें बचाकर रखना है!**)
1. **मज़बूत `domain/` लेयर:** Zero Android imports — भविष्य में KMP/Windows `.exe` के लिए सोने की खान!
2. **बेहतरीन Guardrails & Tests:** `check_invariants.py`, `file_size_ratchet.py`, `room_migration_gate.py`, `guardrails.sh`, और 2664+ यूनिट टेस्ट बड़ी गलतियाँ तुरंत पकड़ लेते हैं।
3. **अच्छा Modular Engine:** Downloads (4/8/12 connections), Background Audio, Offline ML Kit Translate, Readability v0.6.0, और UserScripts पहले से अलग-अलग फ़ोल्डरों में साफ़ हैं।
4. **`MISTAKES.md` (M1–M58) की असली सीख:** पिछली गलतियाँ पहले से लिखी हैं — हम उन्हें दोबारा नहीं दोहराएँगे!
5. **Working `BackupData` Test:** कोई भी नई सेटिंग गलती से बैकअप से छूट नहीं सकती।
6. **PR #1 Fixes Already in `main`:** `AiBridgeAndToolsTest` (Robolectric), `WorkspaceWebPrefs` (tabProfiles incognito), `SiteZoomPolicy` (`www.` stripping + matching JS) सब ठीक हो चुके हैं।

### 1.3 इस प्रोजेक्ट की कमजोरियाँ / सावधानियाँ (**NEGATIVES — इनसे बचकर चलना है!**)
1. **500-लाइन सीमा के बिल्कुल करीब फ़ाइलें (`M50`/`M52`/`M57`/`M58`):** `AiConnectorStore.kt` (495 lines), `JestkApp.kt` (492 non-blank lines), `NestedWebView.kt` (~500 lines)। **नियम:** कोई भी नया Gecko/Extension/Sync/Proxy/Vault कोड इन फ़ाइलों में न ठूँसें — हमेशा नई छोटी फ़ाइल बनाएँ!
2. **`AppContainer.kt:59` में सीधा `WebViewPool` बंधा है:** इसे `BrowserEnginePool` interface पर धीरे-धीरे लाना होगा।
3. **CI APK Finder (`M41`):** `build.yml` और `release.yml` अभी `'*universal*.apk'` ढूँढ़ते हैं — Per-ABI GeckoView के बाद `arm64-v8a`, `armeabi-v7a`, `x86_64` को अलग से साफ़ अपलोड करना होगा।
4. **Release Signing Secrets Missing:** अभी `build.yml` debug key से साइन करता है और `release.yml` रुक जाएगा जब तक `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD`, `EXPECTED_CERT_SHA256` GitHub Secrets में न जोड़े जाएँ।
5. **Hardened Lint/Invariant Traps (`M43`/`M44`/`M45`/`M54`):**
   - Typography token `headlineSm` (कभी `titleMd` नहीं)।
   - कभी KDoc comment में भी literal `window` dot double-underscore pattern न लिखें (`check_invariants.py` पकड़ता है!)।
   - `M56`: `DownloadFixesTest` तुरंत डिस्क राइट expect करता है — single-stream को `BufferedOutputStream` में न लपेटें।
   - `M57`/`M58`: AI Bridge में `"ok": true`/`"ok": false`, ES5-safe scripts जहाँ ज़रूरी हो, word-boundary payment/submit guardrails, और `15s` sticky run presence बनाए रखें।
6. **JSONObject JVM Stub Trap (PR #1):** हर नया यूनिट टेस्ट जो `org.json.JSONObject` इस्तेमाल करे, उसमें `@RunWith(RobolectricTestRunner::class)` होना चाहिए।
7. **230+ MB से बचने के लिए Per-ABI अनिवार्य:** सीधे universal `geckoview` जोड़ने से APK 400–550 MB का हो सकता है।
8. **Google Play Services (`play-services-fido`) बनाम Pure F-Droid:** नीचे साफ़ फ़ैसला दिया गया है।

---

## 🎯 2. अहम फ़ैसले (आपके सवालों के सीधे जवाब)

### 2.1 Passkeys (`play-services-fido`) बनाम Pure F-Droid — कौन सा बेस्ट है?
- **साफ़ जवाब और बेस्ट विकल्प: `play-services-fido` (Passkeys / WebAuthn) को चालू (ON) रखें!**
- **क्यों? (Quetta / Kiwi / Chrome / Brave / आधिकारिक Firefox Android की तुलना):**
  - Quetta, Kiwi, Chrome, Brave और आधिकारिक Firefox Android **सभी** Google Play Services के ज़रिए Passkeys सपोर्ट रखते हैं।
  - आज Google, GitHub, Microsoft, PayPal, Amazon और कई आधुनिक बैंक बिना Passkey/WebAuthn के लॉगिन मुश्किल या धीमा कर देते हैं।
  - इसलिए **मुख्य NavAI Browser (`arm64-v8a` / `armeabi-v7a`)** में Passkeys **ON** रहेंगे।
  - **अच्छी ख़बर:** हम `dependenciesInfo { includeInApk = false }` पहले की तरह साफ़ रखेंगे, ताकि अगर भविष्य में कभी आपको अलग **Pure F-Droid Edition** चाहिए हो, तो एक अलग Gradle flavor बनाकर उसे बिना Google libraries के निकाला जा सके!

### 2.2 Quetta vs GeckoView vs भविष्य का Windows `.exe`

| विषय | Quetta Browser | NavAI Browser (GeckoView) |
| :--- | :--- | :--- |
| **इंजन** | Custom Chromium (खुद C++ बिल्ड) | Mozilla GeckoView (Firefox तैयार पैकेज) |
| **एक्सटेंशन** | `.crx` (Chrome Web Store) | `.xpi` (`addons.mozilla.org` / WebExtensions) |
| **uBlock Origin** | सीमित (Chrome MV3 की वजह से) | **सबसे तेज़ और पूरा वर्ज़न!** |
| **Dark Reader / Bitwarden / SponsorBlock / Violentmonkey** | हाँ | **हाँ, पूरी तरह** |
| **APK साइज़ (1 फ़ोन `arm64-v8a`)** | ~150–250 MB | **~75–110 MB** |
| **Passkeys / WebAuthn** | हाँ | **हाँ (`play-services-fido` ON)** |
| **Anti-Bot / Cloudflare** | अच्छा | **WebView से बहुत बेहतर (असली Firefox)** |

| भविष्य का Windows `.exe` इंजन | साइज़ | असली एक्सटेंशन? | बेस्ट कब? |
| :--- | :--- | :--- | :--- |
| **Gecko Desktop Wrapper** | ~100–140 MB | **हाँ (वही `.xpi` 1:1!)** | Android + Windows दोनों पर एक जैसे एक्सटेंशन |
| **Windows WebView2 (Edge)** | **~20–35 MB** | सीमित | सबसे हल्का AI ब्राउज़र |
| **CEF / Electron** | ~120–220 MB | आंशिक | भारी मेंटेनेंस |

### 2.3 Sync, VPN और Password Vault पर 100% ईमानदार सच्चाई (₹0 नियम!)
- **Cloud Sync vs Firefox Sync:**
  - *ईमानदार सच:* Mozilla का आधिकारिक **Firefox Account (FxA) Sync** आम थर्ड-पार्टी/proprietary ऐप्स को आसानी से OAuth उत्पादन एक्सेस नहीं देता।
  - *हमारा बेस्ट ₹0 + ज़्यादा ताक़तवर विकल्प:* **NavAI E2EE Zero-Knowledge Sync** (आपके अपने Cloudflare Worker/D1/R2 free tier, या यूज़र के WebDAV / Google Drive AppData के ज़रिए)! डेटा फ़ोन से निकलने से पहले **AES-256-GCM** से लॉक होगा — सर्वर भी कभी आपके पासवर्ड/हिस्ट्री नहीं पढ़ सकता! (और बाद में आप चाहें तो Self-Hosted Firefox Sync Server भी वैकल्पिक प्लगइन के रूप में जुड़ सकता है।)
- **Built-in Proxy vs Built-in VPN:**
  - **Built-in Proxy + DoH (100% ₹0, पूरा असली!):** Global व Per-Workspace **HTTP/HTTPS/SOCKS5 proxy**, **DNS-over-HTTPS (Cloudflare / Quad9 / AdGuard / Custom)**, **WebRTC IP leak guard**, और **Orbot/Tor local proxy (`127.0.0.1:9050`)**।
  - **Built-in VPN (ईमानदार सच!):** असली तेज़ VPN सर्वर चलाने के लिए पैसे/बैंडविड्थ लगती है; हम कभी घटिया डेटा-बेचने वाला "फ्री VPN" नहीं डालेंगे। इसके बजाय हम **Android `VpnService` + WireGuard / OpenVPN config import** देंगे (यूज़र अपना मुफ़्त/पेड WireGuard या Cloudflare WARP/Proton config लगा सके — सुरक्षित, निजी, और ₹0!)।
- **Password Vault:**
  - **100% ऑफ़लाइन-प्रथम, ₹0, मिलिट्री-ग्रेड सुरक्षा:** AES-256-GCM + **Android Keystore** + **Argon2id** master password + **Fingerprint/Face Biometric unlock** + Password Generator + Autofill + 30s Clipboard Auto-Clear + E2EE Sync (Android ↔ Windows `.exe`) + Bitwarden/Proton Pass एक्सटेंशन के साथ बिना टकराव!

---

## 🗺️ 3. पूरा आर्किटेक्चर नक्शा (Mermaid Diagram)

```mermaid
flowchart TB
    subgraph SHARED["Shared Future Core (Android + भविष्य का Windows .exe)"]
        DOM["core-domain (48 Pure Kotlin Files + Extension/Vault/Proxy/Sync Models)"]
        AI_CORE["core-ai (WebSocket, 38 Tools, Router, Security Guard)"]
        ENG_API["core-engine-api (BrowserEngine, Tab, Extension, Cookie, Script, Proxy)"]
        CRYPTO["core-crypto (E2EE AES-256-GCM + Argon2id Vault & Sync)"]
        EXT_JS["shared-extensions/navai-bridge/ (वही JS दोनों जगह!)"]
    end

    subgraph ANDROID["आज: Android NavAI Browser"]
        A_UI["Jetpack Compose UI (Home, Tabs, Dock, Split-Screen, Sheets, AI Overlays)"]
        A_WV["Engine 1: Android WebView (Fallback)"]
        A_GV["Engine 2: Mozilla GeckoView + .xpi Extensions"]
        A_EXT["WebExtension Manager (AMO, .xpi, Popup, 11 Errors, Auto-Update)"]
        A_VAULT["Password Vault + Biometric + Passkeys (FIDO)"]
        A_NET["Proxy / DoH + Optional WireGuard VpnService"]
        A_SYNC["NavAI E2EE Sync (Cloudflare / WebDAV / Drive)"]
        A_UI --> ENG_API
        ENG_API --> A_WV
        ENG_API --> A_GV
        A_GV --> A_EXT
        A_GV --> A_NET
        A_UI --> A_VAULT
        A_VAULT --> CRYPTO
        A_SYNC --> CRYPTO
        A_SYNC --> A_VAULT
        A_SYNC --> A_EXT
    end

    subgraph WIN["भविष्य में: Windows .exe (आज नहीं बनाना!)"]
        W_UI["Compose Multiplatform Desktop UI (.exe / .msi)"]
        W_ENG["Windows Engine Adapter (Gecko Desktop / WebView2)"]
        W_UI --> W_ENG
    end

    SHARED --> ANDROID
    SHARED -.-> WIN
```

---

## ❓ 4. Self Cross-Questioning & Hidden Traps Encyclopedia (30 कड़वे सवाल और पहले से तय सुरक्षा!)

| # | खुद से क्रॉस सवाल (Trap / ख़तरा) | अगर न सँभाले तो क्या टूटेगा? | हमारा पहले से तय इलाज |
| :- | :--- | :--- | :--- |
| **Q1** | **Android 16 KB Page Size (Deadline: 1 Feb 2027!)** | नए Android 15/16 फ़ोनों/Play Store पर ऐप नहीं चलेगा | हर `.so` (`libxul.so` आदि) को CI में `check_elf_alignment.sh`/`readelf` से जांचना |
| **Q2** | **APK 400–550 MB न हो जाए?** | यूज़र डाउनलोड नहीं करेंगे, स्टोरेज भरेगी | Per-ABI GeckoView artifacts (`arm64-v8a` ~75–110 MB) + PR पर `-PfastBuild` |
| **Q3** | **3–4 GB RAM फ़ोन पर 10+ टैब + एक्सटेंशन क्रैश?** | Android ऐप को मार (kill) देगा | LRU Session Pool (3–5 active sessions) + `saveState()`/`close()` + `onTrimMemory` |
| **Q4** | **Cold Start धीमा हुआ तो?** | पहला लॉन्च 1–2 सेकंड भारी | Home Screen 0ms में Compose से दिखाना + `GeckoRuntime` async background warmup |
| **Q5** | **`SurfaceView` vs `TextureView`?** | `TextureView` धीमा और बैटरी खाता है | Default `BACKEND_SURFACE_VIEW`; thumbnails के लिए `capturePixels()` |
| **Q6** | **कीबोर्ड (IME) खुलने पर bottom gap/overlap?** | रियल GeckoView ब्राउज़र्स का मशहूर बग | `WindowInsets.ime` + `setDynamicToolbarMaxHeight`/`setVerticalClipping` + no scroll relayout |
| **Q7** | **`MainActivity` recreate पर popup/prompt क्रैश?** | Activity leak व गायब dialogs | `GeckoOwnedDelegate` + `rebind(activityProvider)` पैटर्न |
| **Q8** | **GeckoView में Desktop-only WebExtension APIs?** | कुछ डेस्कटॉप APIs reject हो जाती हैं | जैसे `tabs.update({ muted/pinned })` unsupported — Capability Matrix + साफ़ UI नोट |
| **Q9** | **Install fail होने पर अस्पष्ट "Error"?** | यूज़र को कारण नहीं पता चलेगा | सभी **11 असली GeckoView error reasons** अलग दिखाना |
| **Q10** | **Unsigned/Malicious `.xpi` सुरक्षा?** | पासवर्ड/बैंक चोरी का ख़तरा | Release में signature verification ON + आसान Permission Prompt + Blocklist check |
| **Q11** | **बुरा एक्सटेंशन AI Keys / `navai_ai` चुरा ले तो?** | बड़ा सुरक्षा उल्लंघन | AI keys केवल Kotlin में; `navai_ai` port सिर्फ़ `navai-bridge@navai.browser` के लिए; एक्सटेंशन बदलने से पहले Human Approval |
| **Q12** | **WebView और GeckoView के अलग Cookie Jars?** | लॉगिन और डाउनलोड टूट जाएँगे | सभी 3 `CookieManager` callers माइग्रेट + पहले स्विच पर एक-बार-लॉगिन संदेश |
| **Q13** | **HTTP `301/302/303/307/308` redirect loop?** | पेज `"Page has moved"` पर अटकता है | `onLoadRequest` में server redirects सीधे `ALLOW`; गैर-पेज फ़ाइलें `onExternalResponse` में |
| **Q14** | **`session.loadUri("javascript:...")` trap?** | Infinite reload loops! | **बैन!** केवल Built-in `navai-bridge` WebExtension (`connectNative`) |
| **Q15** | **Clear All Data के बाद cache वापसी?** | प्राइवेसी बग | **Atomic Burn:** active sessions बंद → `StorageController.clearData` → disk caches wipe |
| **Q16** | **`.gov.in` (Bihar RTPS), UPI, Google/GitHub Login?** | SSL error या intent fail | GeckoView बेहतर AIA cert संभालता है, पर untrusted cert कभी bypass नहीं! `ExternalAppResolver` जुड़ेगा |
| **Q17** | **Widevine DRM (Netflix/Hotstar/Spotify)?** | काला स्क्रीन | `PERMISSION_MEDIA_KEY_SYSTEM_ACCESS` सही हैंडल (L1/L3 hardware limits नोट सहित) |
| **Q18** | **Anti-Hotlink Image CDNs टूटना?** | फ़ोटो खाली बॉक्स | `strict-origin-when-cross-origin` referrer नीति |
| **Q19** | **F-Droid vs `play-services-fido` (Passkeys)?** | Google library टकराव | मुख्य बिल्ड में Passkeys **ON** (बेस्ट); `dependenciesInfo=false` सुरक्षित ताकि FOSS flavor संभव रहे |
| **Q20** | **NavAI Blocker + uBlock Origin दोहरे चलने से धीमापन?** | डबल RAM/CPU | uBlock दिखते ही Smart Coexistence Auto-Pause विकल्प |
| **Q21** | **Extension Popup मोबाइल पर कट जाना?** | बटन नहीं दबते | `maxHeight=80%`, `imePadding()`, scrollable Material 3 sheet |
| **Q22** | **Background Extension बैटरी खाए?** | तेज़ बैटरी ड्रेन | App background में `setActive(false)` (audio/AI को छोड़कर) |
| **Q23** | **दो `GeckoRuntime` बन जाने पर क्रैश?** | Immediate crash | Strict singleton `GeckoRuntimeHolder` |
| **Q24** | **Missing Release Signing Keystore & CI timeout?** | अपडेट इंस्टॉल न हो / 30 min timeout | PR पर `-PfastBuild` + स्थायी keystore GitHub Secrets में जोड़ने की चेकलिस्ट |
| **Q25** | **भविष्य में Windows `.exe` बनाते समय Android कोड फँसे?** | पूरा दोबारा लिखना पड़ेगा | `domain/`, `engine/core/`, `core-crypto/`, `navai-bridge/` में zero `android.*` |
| **Q26** | **R8 / ProGuard से release crash?** | Debug पास पर Release क्रैश | `proguard-rules.pro` keep rules + हर PR में `assembleRelease` |
| **Q27** | **Sync Conflict / Duplicate Passwords या Bookmarks?** | डेटा डुप्लिकेट या खो जाना | Per-record `id` + `updatedAt` + `deletedAt` (tombstone!) + Last-Write-Wins / manual conflict prompt |
| **Q28** | **Proxy / VPN बंद होने पर असली IP लीक (WebRTC/DNS)?** | प्राइवेसी दावा टूटना | Proxy के साथ DoH + WebRTC non-proxied UDP restrict + optional Fail-Closed ("Kill Switch") |
| **Q29** | **Password Vault master password भूल जाए या स्क्रीनशॉट से लीक हो?** | स्थायी डेटा लॉस / लीक | `FLAG_SECURE` Vault screens पर (no screenshots!), optional printable Recovery Key, Argon2id slow hash, 30s clipboard auto-clear |
| **Q30** | **Split-Screen में 2 लाइव टैब = डबल RAM + ऑडियो/कीबोर्ड टकराव?** | लो-RAM फ़ोन पर लैग, गलत टैब में टाइपिंग | Active-focus ring (कौन सा pane सक्रिय है), AI केवल focused pane पर, Low-RAM में background pane throttle, `minWidth >= 320dp` पर ऑटो सिंगल-पेन fallback |

---

## 🏗️ 5. पूरा अल्ट्रा-डिटेल्ड प्लान (Phase 0 → Phase 16)

> **कैसे पढ़ें:** `📁 PHASE` → `📂 Sub-Phase` → `🔹 Task` → `• Sub-Task` → `✅ Pass Criteria`

---

### 📁 PHASE 0: नींव, फ़ैसले, 16 KB नियम और प्रोजेक्ट सुरक्षा (Foundation)

#### 📂 0.1 GeckoView वर्ज़न व पैकेज चुनाव
- 🔹 **0.1.1** `maven.mozilla.org/maven2/` से लेटेस्ट **Stable** `geckoview` चुनना और एक जगह लॉक करना (`minSdk 26`, `compileSdk 36`, `targetSdk 36`, Compose BOM `2025.12.00` संग जाँच)।
- 🔹 **0.1.2** `geckoview` (हल्का) बनाम `geckoview-omni` तुलना और चुनाव।
- 🔹 **0.1.3** `play-services-fido` (Passkeys) **ON** रखना (निर्णय लॉक!); `dependenciesInfo=false` बनाए रखना।

#### 📂 0.2 लाइसेंस, Permissions और Secrets
- 🔹 **0.2.1** MPL-2.0 Notice + Mozilla source URL के साथ NavAI का Proprietary `LICENSE` सुरक्षित रखना।
- 🔹 **0.2.2** Play Protect / Manifest permission check (कोई प्रतिबंधित SMS/Accessibility permission नहीं)।
- 🔹 **0.2.3** स्थायी Release Signing Keystore Secrets (`KEYSTORE_BASE64`, `KEY_ALIAS`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD`, `EXPECTED_CERT_SHA256`) जोड़ने की चेकलिस्ट।

#### 📂 0.3 साइज़ बजट, 16 KB Page Size & CI (`-PfastBuild`)
- 🔹 **0.3.1** Per-ABI splits (`arm64-v8a` ≤ 110 MB, `armeabi-v7a` ≤ 95 MB, `x86_64` अलग, universal केवल release tags पर)।
- 🔹 **0.3.2** CI में `check_elf_alignment.sh`/`readelf` से **16 KB page size gate** (Feb 2027 deadline!)।
- 🔹 **0.3.3** `M41` fix: `build.yml` व `release.yml` को per-ABI artifacts अलग-अलग अपलोड करने लायक बनाना।
- 🔹 **0.3.4** `settings.gradle.kts`: Google Maven mirror पहले ही रहे, **कोई `foojay` plugin नहीं**।

#### 📂 0.4 Windows-Ready और 500-Line नियम
- 🔹 **0.4.1** नए पैकेज: `engine/core/`, `engine/webview/`, `engine/gecko/`, `engine/gecko/extensions/`, `engine/gecko/ai/`, `vault/`, `sync/`, `proxy/`, `assets/extensions/navai-bridge/`।
- 🔹 **0.4.2** कोई नई फ़ाइल `> 500` lines नहीं (`AiConnectorStore.kt`, `JestkApp.kt`, `NestedWebView.kt` को और न बढ़ाएँ!)।

#### ✅ Phase 0 Pass Criteria
- GeckoView वर्ज़न पक्का, Passkeys ON तय, 16 KB व ABI बजट तैयार, `guardrails.sh` 6/6 PASS।

---

### 📁 PHASE 1: Gradle, R8, `GeckoRuntime` और Proof-of-Life

#### 📂 1.1 Gradle & Dependencies
- 🔹 **1.1.1** `settings.gradle.kts` में Mozilla Maven (`includeGroup("org.mozilla.geckoview")`) जोड़ना।
- 🔹 **1.1.2** `app/build.gradle.kts` में Per-ABI GeckoView dependency + `-PfastBuild` प्रॉपर्टी।
- 🔹 **1.1.3** `androidx.*`, `kotlinx-coroutines`, `META-INF` dependency conflicts साफ करना।
- 🔹 **1.1.4** `app/proguard-rules.pro` में `org.mozilla.geckoview.**` keep rules जोड़ना (**Q26**)।

#### 📂 1.2 Single `GeckoRuntime` (`engine/gecko/GeckoRuntimeHolder.kt`)
- 🔹 **1.2.1** Strict Singleton (**Q23**), Lazy background warmup (**Q4**), crash/shutdown delegate।
- 🔹 **1.2.2** Settings: `extensionsProcessEnabled(true)`, `extensionsWebAPIEnabled(true)`, `aboutConfigEnabled(false)`, telemetry **OFF**, `autoFontSizeEnabled(false)`, `consoleOutput/remoteDebugging` केवल debug में ON।

#### 📂 1.3 Debug Proof-of-Life (`src/debug/`)
- 🔹 **1.3.1** Debug-only `GeckoSmokeActivity` में `example.com` खोलना + `WebExtensionController.list()` जाँचना।
- 🔹 **1.3.2** Debug + Release APK असली MB साइज़ रिपोर्ट + **16 KB alignment verification** + CI हरा!

#### ✅ Phase 1 Pass Criteria
- APK बनता है, 16 KB aligned है, `arm64-v8a` साइज़ बजट में है, CI PASS है, `example.com` खुलता है।

---

### 📁 PHASE 2: Universal Engine Bridge (`engine/core/`)

- 🔹 **2.1** `BrowserEngineType` (`WEBVIEW`, `GECKOVIEW`) + Feature Flag (`SettingKeys.BROWSER_ENGINE` — `BackupData.kt` में `PORTABLE_SETTINGS` या `SERVICE_SETTINGS` में तुरंत दर्ज करना!)।
- 🔹 **2.2** `BrowserTabController`, `BrowserTabEvents`, `BrowserEnginePool`, `BrowserCookieBridge`, `PageScriptBridge`, `ExtensionManager`, `BrowserProxyBridge`।
- 🔹 **2.3** `engine/webview/` में मौजूदा `WebView` को लपेटना (`WebViewTabController`, `WebViewCookieBridge`, `WebViewPageScriptBridge`)।
- 🔹 **2.4** `AppContainer.kt` को `BrowserEnginePool` से जोड़ना और `WebViewContainer`, `WebViewContainerHost`, `WebViewClientBinder`, `WebViewPoolBindingEffects` को अडैप्टर पर लाना (**Zero behavior change!**)।

#### ✅ Phase 2 Pass Criteria
- `WebView` पर ऐप 100% पहले जैसा चलता है, सभी 2664+ यूनिट टेस्ट हरे हैं।

---

### 📁 PHASE 3: GeckoView Core Engine (`engine/gecko/`)

- 🔹 **3.1 Session Pool & Isolation:** `GeckoSessionPool` (LRU 3–5 active sessions, `saveState/close/restoreState`, `onTrimMemory`), Incognito (`usePrivateMode(true)`), Workspaces (`contextId(workspaceId)`)।
- 🔹 **3.2 `GeckoViewHost` & UI:** `BACKEND_SURFACE_VIEW` default (**Q5**), `onFirstComposite`, `capturePixels()`, `ScrollDelegate` + Pull-3-Action Pill + `WindowInsets.ime` / `setDynamicToolbarMaxHeight` (**Q6**)।
- 🔹 **3.3 Owned Delegates:** `rebind(activityProvider)` (**Q7**) ताकि स्क्रीन घुमाने पर क्रैश/लीक न हो।
- 🔹 **3.4 Navigation & Security:** Redirect loop fix (`301/302/303/307/308` ALLOW — **Q13**), `.gov.in` HTTPS upgrade, `ExternalAppResolver` (`upi://`, `intent://`, `tg://`), `PopupGate`, `CertificateErrorScreen` (no bypass!), Crash/Kill auto-recovery।
- 🔹 **3.5 Prompts & Permissions:** `alert/confirm/prompt`, File Picker (camera/gallery/docs), `<select>`, Date/Time/Color, Basic Auth, Camera/Mic/Location/Notifications/Autoplay/Widevine DRM (**Q17**), Autofill & Passkeys।
- 🔹 **3.6 Theme, Desktop, Zoom, Favicon & Extras:** `preferredColorScheme`, Desktop `1024px` + `DesktopModePolicy`, `SiteZoomPolicy` + `www.` normalization, `onIcon` + `isSameDomain`, `session.finder`, `session.pdfFileSaver`, Print।

#### ✅ Phase 3 Pass Criteria
- GeckoView में रोज़मर्रा की पूरी ब्राउज़िंग स्मूद, क्रैश-मुक्त और WebView के बराबर या बेहतर हो।

---

### 📁 PHASE 4: असली WebExtensions सिस्टम (`engine/gecko/extensions/` + UI)

- 🔹 **4.1 Domain & Room DB (`v22 → v23`):** Pure Kotlin `BrowserExtension` + `installed_extensions` table + `MIGRATION_22_23` + `23.json` + `room_migration_gate.py` + optional `BackupData` metadata।
- 🔹 **4.2 `GeckoExtensionManager`:**
  - `addons.mozilla.org` (AMO) 1-क्लिक install
  - `.xpi` लोकल फ़ाइल / HTTPS URL install (Release में signature ON; Debug में dev note)
  - Built-in (`ensureBuiltIn`) install (`navai-bridge` के लिए)
  - सभी **11 असली install failure reasons** (**Q9**)
  - Enable/Disable, Uninstall, Private Mode (`setAllowedInPrivateBrowsing`), `WorkManager` Auto-Update (24h Wi-Fi/idle), `onOptionalPrompt` & `onUpdatePrompt`
- 🔹 **4.3 UI & Popups:**
  - `ActionDelegate` (Icon + Badge count/color + `ExtensionPopupSheet` maxHeight 80%, `imePadding()`, scrollable — **Q21**)
  - `TabDelegate` / `SessionTabDelegate` (`tabs.create/update/remove/query`, `options_ui`, Capability Matrix नोट — **Q8**)
  - `DownloadDelegate` → Phase 5 Downloader
  - `ExtensionsScreen.kt` (Search, AMO Store, `.xpi` picker, Starter cards: uBlock Origin / Dark Reader / Bitwarden / SponsorBlock / Violentmonkey, ON/OFF, Options, Private toggle, Pin, Update, Uninstall)
  - `PageActionsSheet` में Pinned Extensions Row
  - `Chrome Web Store` Helper Banner → 1-टैप AMO search
  - **EN ↔ RU exact strings parity!**
- 🔹 **4.4 Top 10 Real Extension Smoke Matrix:** uBlock Origin, Dark Reader, Bitwarden, SponsorBlock, Return YouTube Dislike, Violentmonkey, Privacy Badger, I still don't care about cookies, SingleFile, Redirector।

#### ✅ Phase 4 Pass Criteria
- uBlock Origin, Dark Reader, Bitwarden, SponsorBlock इंस्टॉल हों, Popup/Badge/Options/Incognito/Update/Uninstall सब काम करें और रीस्टार्ट के बाद सुरक्षित रहें।

---

### 📁 PHASE 5: Cookie Jar, Atomic Burn, Downloads & Media

- 🔹 **5.1** सभी **3 `CookieManager` callers** माइग्रेट करना (`WebViewPoolProfiles.kt`, `DownloadHttpClient.kt`, `CleanVideoPlayerOverlay.kt`) (**Q12**)।
- 🔹 **5.2** Atomic "Burn All Data" (sessions close → `StorageController.clearData` → `cache2`/`startupCache`/`shader-cache`/`thumbnails`/`codeCacheDir` wipe) (**Q15**)।
- 🔹 **5.3** `onExternalResponse` → `HoriDownloadManager` / `SegmentedDownloadRunner` (4/8/12 connections, `M56` direct write safe!) + authenticated `response.body` stream passthrough + `blob:`/`data:` + `.ics`/`.apk`/100 MB+ files।
- 🔹 **5.4** `GeckoMediaSessionDelegate` → `BackgroundPlaybackService`, Fullscreen Video, PiP, Widevine DRM, `strict-origin-when-cross-origin` referrer (**Q18**)।

---

### 📁 PHASE 6: Ad Blocking, Smart Coexistence, Stealth, Translate & Reader

- 🔹 **6.1** GeckoView ETP (AD, ANALYTIC, SOCIAL, CRYPTOMINING, FINGERPRINTING, Total Cookie Protection dFPI) → `SiteShieldSheet`।
- 🔹 **6.2** Optional built-in blocker WebExtension (`assets/filters/`) + **uBlock Origin Smart Coexistence Auto-Pause** (**Q20**)।
- 🔹 **6.3** CAPTCHA/Challenge pages हमेशा exempt (`challenges.cloudflare.com`, `hcaptcha.com`, `arkose.com`, `/recaptcha/`, `"Just a moment..."`)।
- 🔹 **6.4** Offline **ML Kit Translate** (बोनस: Gecko `TranslationsController` तुलना) + **Readability v0.6.0** Show Reader।

---

### 📁 PHASE 7: NavAI AI Automation Migration (38 Tools + 21 `evaluateJavascript` फ़ाइलें)

- 🔹 **7.1 Shared `assets/extensions/navai-bridge/`** (Android + भविष्य के Windows `.exe` दोनों में एक ही JS!):
  - `manifest.json` (`navai-bridge@navai.browser`, built-in)
  - `background.js` (`connectNative("navai_ai")`, 12s timeout, explicit `"ok": true/false`)
  - `content/` modules: `dom_query.js`, `dom_actions.js`, `form_guard.js`, `page_helpers.js`, `readability_runner.js`, `translate_runner.js`
- 🔹 **7.2 `engine/gecko/ai/GeckoDomBridge.kt`:** सभी 21 `evaluateJavascript` फ़ाइलें और 38 tools को जोड़ना।
- 🔹 **7.3 Security Wall (**Q11**):** AI keys केवल Kotlin में; `navai_ai` port केवल `navai-bridge@navai.browser`; extension बदलाव/payment/CAPTCHA पर Human Pause।
- 🔹 **7.4 Compose Overlays (Zero Change!):** Arrow, typing preview, glowing banner, play/pause, slow faded glow सब पहले जैसे!

---

### 📁 PHASE 8: Future Windows `.exe` Blueprint (Design Contract Only — अभी Windows बिल्ड नहीं!)

- 🔹 **8.1 Modules Map:** `core-domain/` (48 pure Kotlin files), `core-ai/`, `core-engine-api/`, `core-crypto/`, `shared-extensions/navai-bridge/`, `shared-strings/`।
- 🔹 **8.2 Windows-Safe Coding Rules (आज हर PR पर जाँच):** No `android.*` in `domain/`/`core-`; no raw `/storage/emulated/0/` in Backup JSON; platform-neutral `BrowserUiState`/`BrowserUiEvent`; `platform: "android" | "windows"` field ready in AI bridge।
- 🔹 **8.3 Future Desktop Packaging:** Compose Multiplatform Desktop (`desktop-app/` → `.exe`/`.msi` via `jpackage`) + engine choice (Gecko Desktop for `.xpi` parity vs WebView2 for ~25 MB lightweight) + shortcuts (`Ctrl+T/W/L/Tab`), hover, multi-window, system tray।

---

### 📁 PHASE 9: UserScripts, Settings, Accessibility & Polish

- 🔹 **9.1** `UserScriptRepository` scripts को `navai-bridge` या Violentmonkey import से चलाना।
- 🔹 **9.2** Settings: Engine switch, Extensions, Sync, Proxy/VPN, Password Vault, Open Source Licenses (MPL-2.0 + GeckoView version + source URL)।
- 🔹 **9.3** Light/Dark, Font Scale `1.3–2.0`, TalkBack, `headlineSm` tokens (**M43**), EN ↔ RU exact parity!

---

### 📁 PHASE 10: Performance, Size, RAM & Battery Optimization

- 🔹 **10.1** `arm64-v8a` APK breakdown audit (`libxul.so`, assets, ML Kit, Compose); on-demand filter/model downloads विकल्प।
- 🔹 **10.2** Cold-start benchmark (`benchmark` buildType): WebView vs GeckoView तुलना; target Home ≤ 1.0–1.5s।
- 🔹 **10.3** 10+ tabs + 5 extensions RAM/Battery profiling (3–4 GB और 6–8 GB फ़ोन)।

---

### 📁 PHASE 11: Ultra Security & Privacy Audit

- Signature check ON, Permission prompts, Mozilla blocklist, `navai_ai` port lock, Incognito zero-leak, SSL never bypassed, Atomic burn data, Zero telemetry, Play Protect clean, 16 KB ELF alignment।

---

### 📁 PHASE 12: Full QA Matrix & Staged Rollout

- Automated CI gates (`guardrails.sh`, 16 KB check, 2664+ tests, `lintDebug`, `assembleDebug/Release`)।
- **24-Point Real Device Smoke Matrix** (Core browsing + Extensions + Downloads + Media/DRM + AI + Sync + Proxy/VPN + Vault/Passkeys + Split-Screen)।
- Rollout: `v2.0.0-alpha.1` (WebView default) → `v2.0.0-beta.1` (GeckoView default, WebView fallback) → `v2.0.0` (Stable; WebView तभी हटाएँ जब 1–2 महीने जीरो गंभीर बग मिलें!)।

---

### 📁 PHASE 13: Cloud Sync (NavAI E2EE Zero-Knowledge Sync — Android ↔ भविष्य का Windows `.exe`!)

> **क्यों खास:** Mozilla FxA आम थर्ड-पार्टी ऐप्स को प्रोडक्शन एक्सेस आसानी से नहीं देता। इसलिए हम **₹0 + 100% प्राइवेट E2EE Sync** बनाएँगे जो Android और भविष्य के Windows `.exe` दोनों में बिना किसी की अनुमति के काम करे!

#### 📂 13.1 Sync Architecture (`core-crypto/` + `sync/`)
- 🔹 **13.1.1 End-to-End Encryption (Zero-Knowledge)**
  - हर डेटा ब्लॉक भेजने से पहले **AES-256-GCM** से एन्क्रिप्ट; कुंजी यूज़र के **Sync Passphrase / Recovery Key** से **Argon2id** द्वारा बनेगी (सर्वर कभी कुछ पढ़ नहीं सकता!)।
- 🔹 **13.1.2 Pluggable Sync Backends (यूज़र की पसंद!)**
  - **Backend 1:** NavAI Cloudflare Worker/D1/R2 (आपका अपना `workers.dev` free tier!)।
  - **Backend 2:** **WebDAV** (Nextcloud, Synology, या अपना सर्वर)।
  - **Backend 3:** **Google Drive AppData** (निजी छुपा फ़ोल्डर, ₹0!)।
  - **Backend 4 (Optional future):** Self-hosted Firefox Sync Server।

#### 📂 13.2 क्या Sync होगा और Conflict कैसे सुलझेगा? (**Q27**)
- 🔹 **13.2.1 Sync Data Types (अलग-अलग toggle!):** Bookmarks/Favorites, Workspaces, History, Site Zoom, Settings, Search Engines, Installed Extension IDs (AMO slugs — फ़ोन से Windows पर 1-क्लिक reinstall!), Encrypted Password Vault।
- 🔹 **13.2.2 Conflict Resolution:** हर रिकॉर्ड पर `id`, `updatedAt`, `deletedAt` (tombstone), और `deviceId`। Last-Write-Wins + बड़े टकराव पर यूज़र को साफ़ विकल्प।
- 🔹 **13.2.3 Background Sync:** `WorkManager` (Wi-Fi/charging पर, battery friendly) + Manual "Sync Now" बटन + Device Pairing (QR Code से Android ↔ Windows `.exe` जोड़ना!)।

#### ✅ Phase 13 Pass Criteria
- 2 डिवाइस (या reinstall) के बीच E2EE sync बिना डेटा खोए/डुप्लिकेट हुए चले, और सर्वर पर सिर्फ़ unreadable encrypted data दिखे।

---

### 📁 PHASE 14: Built-in Proxy, DoH & User-Owned VPN (`proxy/`)

#### 📂 14.1 Proxy & DNS-over-HTTPS (100% ₹0, पूरा असली!)
- 🔹 **14.1.1 Global & Per-Workspace Proxy Settings**
  - HTTP / HTTPS / **SOCKS5** (host, port, optional username/password Android Keystore में सुरक्षित!)।
  - **Local Tor / Orbot Preset:** 1-टैप में `127.0.0.1:9050` (SOCKS5) सपोर्ट!
  - Bypass list (`localhost`, `127.0.0.1`, `.local`, Indian banking sites अगर ज़रूरी हो)।
- 🔹 **14.1.2 DNS-over-HTTPS (DoH)**
  - Presets: Default (System), Cloudflare (`1.1.1.1`), Quad9, AdGuard DNS, या Custom DoH URL।
- 🔹 **14.1.3 Leak Protection (**Q28**)**
  - WebRTC IP leak protection (non-proxied UDP सीमित करना)।
  - Fail-Closed ("Kill Switch") विकल्प: proxy टूटने पर सीधे असली IP से कनेक्ट न हो!

#### 📂 14.2 Built-in VPN (100% ईमानदार — User-Owned WireGuard Config!)
- 🔹 **14.2.1** Android `VpnService` आधारित **WireGuard config (`.conf` / QR code) import**।
  - यूज़र अपना मुफ़्त/पेड WireGuard, Cloudflare WARP config, या खुद का सर्वर जोड़ सके (**Zero shady data-selling servers, ₹0 cost!**)।
- 🔹 **14.2.2** Per-app / Browser-only Split Tunneling + Live Connection Pill + Notification Quick Disconnect।
- 🔹 **14.2.3** भविष्य में अगर आप खुद का पेड VPN सर्वर बेचें, तो वही `VpnService` UI बिना बदले उससे जुड़ जाएगी।

#### ✅ Phase 14 Pass Criteria
- SOCKS5/HTTP proxy + DoH IP/DNS leak test पास करें, और WireGuard config import करके कनेक्ट/डिस्कनेक्ट सुरक्षित रूप से चले।

---

### 📁 PHASE 15: Encrypted Password Vault + Passkeys (`vault/`)

#### 📂 15.1 Cryptographic Core (`core-crypto/` — Windows `.exe` Shared!)
- 🔹 **15.1.1** Room DB `v24`: `vault_entries` (ciphertext blob only — **plain password कभी DB में नहीं!**) + `vault_meta` (salt, KDF params, verifier)।
- 🔹 **15.1.2** Encryption Stack: **Argon2id** (slow password KDF) + **AES-256-GCM** (per-entry unique nonce/IV) + **Android Keystore** hardware-backed wrapping key।
- 🔹 **15.1.3** Security Safeguards (**Q29**):
  - `WindowManager.LayoutParams.FLAG_SECURE` (Vault स्क्रीन का screenshot/screen-record बंद!)
  - Auto-lock timer (`Immediate`, `1m`, `5m`, `15m`, `On screen off`)
  - Clipboard auto-clear (**30 seconds** में कॉपी किया पासवर्ड मिटाएँ!)
  - Biometric Unlock (**Fingerprint / Face** via `BiometricPrompt`)
  - Optional printable **Recovery Key**

#### 📂 15.2 Features & Browser Integration
- 🔹 **15.2.1 Vault UI:** Search, Folders/Tags, Add/Edit/Delete, Password Strength Meter, **Strong Password Generator** (length, symbols, passphrase), TOTP 2FA Codes (bonus!), CSV/JSON encrypted export & import (Chrome/Firefox/Bitwarden से माइग्रेशन!)।
- 🔹 **15.2.2 Autofill & Save Prompt:** GeckoView `Autocomplete.StorageDelegate` + `Autofill.Delegate` से लॉगिन पर "Save Password?" और 1-टैप Fill।
- 🔹 **15.2.3 Passkeys (`play-services-fido` ON!):** आधुनिक साइट्स पर Face/Fingerprint से Passwordless login (Quetta/Chrome/Firefox जैसा!)।
- 🔹 **15.2.4 Coexistence with Bitwarden / Proton Pass:** यूज़र Settings में चुन सके: *NavAI Vault* या *Extension Password Manager* (दोनों एक साथ popup टकराव न करें!)।

#### ✅ Phase 15 Pass Criteria
- कोई plain password DB/logs/clipboard (30s बाद) में न बचे, Biometric lock काम करे, Passkeys चालू हों, और E2EE Sync के साथ Android ↔ Windows `.exe` तैयार रहे।

---

### 📁 PHASE 16: Split-Screen / Dual Pane Browsing

#### 📂 16.1 Architecture & Safety (**Q30**)
- 🔹 **16.1.1** `SplitScreenState` (pure Kotlin!): `leftTabId`, `rightTabId`, `splitRatio` (`0.3f..0.7f`), `activePane` (`LEFT`/`RIGHT`), `orientation` (`VERTICAL` portrait / `HORIZONTAL` landscape/tablet/Windows!)।
- 🔹 **16.1.2** Auto single-pane fallback जब स्क्रीन बहुत छोटी हो (`minWidth < 320dp` या multi-window में)।
- 🔹 **16.1.3** Low-RAM guard: 3–4 GB फ़ोनों पर गैर-सक्रिय pane को ज़्यादा भारी होने से रोकना।

#### 📂 16.2 UX Features
- 🔹 **16.2.1** Draggable divider handle (smooth drag + double-tap 50/50 reset)।
- 🔹 **16.2.2** Clear active-pane border glow (जिस pane पर टैप हो, address bar/back/AI/extensions उसी पर काम करें!)।
- 🔹 **16.2.3** Long-press link menu में **"Open in Split Screen"** + Swap Panes + Close Split।
- 🔹 **16.2.4** भविष्य के Windows `.exe` पर यही `SplitScreenState` side-by-side 2/3 panes बन जाएगा!

#### ✅ Phase 16 Pass Criteria
- Portrait और Landscape दोनों में 2 अलग वेबसाइट (जैसे एक में YouTube/PDF, दूसरी में Notes/AI) बिना कीबोर्ड/फ़ोकस टकराव के एक साथ चलें!

---

## 🎓 6. आपके लिए आसान पढ़ाई (Non-Coder Mini Dictionary)

| तकनीकी शब्द | एकदम आसान देसी मतलब |
| :--- | :--- |
| **`WebView` vs `GeckoView`** | `WebView` फ़ोन का छोटा किराए का कमरा है; `GeckoView` Firefox वाला अपना पूरा बड़ा घर है जहाँ असली एक्सटेंशन लगते हैं। |
| **`GeckoRuntime` / `GeckoSession`** | पूरे ऐप में **1 दिमाग़** (`Runtime`) और हर टैब के लिए **1 Session**। |
| **`.xpi` / `AMO`** | Firefox के एक्सटेंशन की फ़ाइल और उसका असली स्टोर (`addons.mozilla.org`)। |
| **`ABI Split` (`arm64-v8a`)** | हर फ़ोन प्रोसेसर के लिए अलग छोटा APK, ताकि 500 MB के बजाय ~80–110 MB ही लगे। |
| **`16 KB Page Size`** | नए Android 15/16 फ़ोनों की मेमोरी का नया नियम (1 फरवरी 2027 तक मानना ज़रूरी!)। |
| **`Cookie Jar`** | लॉगिन टोकन रखने की तिजोरी (WebView और GeckoView की तिजोरियाँ अलग हैं!)। |
| **`Native Messaging`** | हमारे AI और वेबपेज के बीच बंद सुरक्षित पाइप — अनजान एक्सटेंशन बीच में सुन नहीं सकते। |
| **`Passkeys` (`play-services-fido`)** | बिना पासवर्ड सिर्फ़ फ़िंगरप्रिंट/फ़ेस से Google, GitHub, बैंकों में सुरक्षित लॉगिन। |
| **`E2EE` (Zero-Knowledge)** | ऐसा ताला जिसकी चाबी सिर्फ़ आपके पास है — सर्वर खुद भी आपका डेटा नहीं पढ़ सकता। |
| **`SOCKS5` / `DoH` / `WireGuard`** | इंटरनेट ट्रैफ़िक सुरक्षित रास्ते से भेजने वाले असली, तेज़ और ₹0 तरीके। |
| **`KMP` (Kotlin Multiplatform)** | एक ही बार लिखा कोड जो **Android** और भविष्य के **Windows `.exe`** दोनों पर चले। |
| **`PR` (Pull Request)** | हर छोटा काम सुरक्षित अलग शाखा में करके पहले टेस्ट पास कराना, फिर `main` में जोड़ना। |

---

## 🚦 7. पूरा PR-by-PR रोडमैप (छोटे-छोटे सुरक्षित कदम)

- **PR #2 (अभी):** इस **Mega Ultra Master Plan (v2.1 — FINAL)** को `docs/plans/` में सेव और मर्ज करना।
- **PR #3 (Phase 0 + 1.1):** Mozilla Maven + Per-ABI GeckoView + `-PfastBuild` + ProGuard + 16 KB check + CI हरा + असली MB साइज़ रिपोर्ट।
- **PR #4 (Phase 1.2 + 1.3):** `GeckoRuntimeHolder` + debug-only `GeckoSmokeActivity` (`example.com`)।
- **PR #5 (Phase 2.1):** `engine/core/` Universal Interfaces + `SettingKeys.BROWSER_ENGINE` (`BackupData` synced!)।
- **PR #6 (Phase 2.2):** मौजूदा WebView को अडैप्टर में लपेटना (0 behavior change, 2664+ टेस्ट हरे!)।
- **PR #7 (Phase 3.1 + 3.2):** `GeckoSessionPool`, Workspaces `contextId`, Incognito, `GeckoViewHost` (`SurfaceView`), `rebind()`।
- **PR #8 (Phase 3.3):** Navigation, Redirect fix, SSL screen, External apps, Crash recovery।
- **PR #9 (Phase 3.4 + 3.5):** Prompts, File picker, Permissions, Autofill, Passkeys, Dark/Desktop/Zoom, Favicon, PDF।
- **PR #10 (Phase 4.1):** `BrowserExtension` domain model + Room `v22 → v23`।
- **PR #11 (Phase 4.2):** `GeckoExtensionManager` + AMO/`.xpi`/Built-in install + 11 error reasons + Auto-update।
- **PR #12 (Phase 4.3 + 4.4):** `ExtensionsScreen` + Popup Sheet + Badge/Toolbar + Chrome Store Helper + EN/RU parity।
- **PR #13 (Phase 5.1 + 5.2):** Cookie Bridge (3 callers) + Atomic Burn + Multi-connection Downloader + `blob:`/`data:`।
- **PR #14 (Phase 5.3):** MediaSession + Background Audio + Fullscreen + PiP + Widevine DRM।
- **PR #15 (Phase 6):** ETP / Built-in Blocker / uBlock Coexistence / CAPTCHA Safety / Translate / Reader।
- **PR #16 (Phase 7.1):** `assets/extensions/navai-bridge/` (Shared JS for Android + Windows!)।
- **PR #17 (Phase 7.2):** `GeckoDomBridge` + 38 AI tools + Security Wall + Unit Tests।
- **PR #18 (Phase 9):** UserScripts + Engine Settings + MPL-2.0 Notices + Accessibility + EN/RU audit।
- **PR #19 (Phase 13):** `core-crypto/` + E2EE Cloud Sync (Cloudflare/WebDAV/Drive) + QR pairing।
- **PR #20 (Phase 14):** Built-in Proxy (SOCKS5/HTTP/Orbot) + DoH + Leak Guard + WireGuard `VpnService`।
- **PR #21 (Phase 15):** Encrypted Password Vault + Biometric + Generator + Autofill + Passkeys polish।
- **PR #22 (Phase 16):** Split-Screen / Dual Pane (Portrait/Landscape/Tablet)।
- **PR #23 (Phase 10):** Cold-start benchmark, RAM/Battery tuning, APK size trim।
- **PR #24 (Phase 11 + 12):** Full Security Audit, 24-Point Device QA, `v2.0.0-alpha` → `beta` → `2.0.0`!

---

## ✅ 8. काम करने का सख्त नियम: अनिवार्य डिटेल्ड चेकलिस्ट सिस्टम (Zero-Mistake Execution Protocol)

> **हर PR / हर टास्क शुरू करने से पहले और खत्म करने से पहले यह चेकलिस्ट पूरी करना 100% अनिवार्य है!**
> कोई भी कदम छोड़ा नहीं जाएगा — जब तक **सभी बॉक्स `[x]`** न हों, अगला PR शुरू नहीं होगा।

### 8.1 हर PR के लिए 5-Stage Universal Checklist (अनिवार्य!)

#### Stage A — काम शुरू करने से पहले (Pre-Flight)
- [ ] `git fetch origin main` करके ताज़ा `main` से नई सुरक्षित ब्रांच बनाई (कभी सीधे `main` पर काम नहीं!)।
- [ ] संबंधित फ़ाइलें और `MISTAKES.md` / `LESSONS.md` पढ़ ली हैं।
- [ ] उस PR की **अलग, छोटी, साफ़ चेकलिस्ट** तैयार कर ली है (एक PR में केवल एक छोटा काम!)।
- [ ] **₹0 Budget Check:** क्या इसमें कोई पेड सेवा/API/SDK/सर्वर लग रहा है? (**जवाब हमेशा: नहीं!**)
- [ ] **Windows `.exe` Check:** क्या कोई नया `android.*` import `domain/` या `engine/core/` में तो नहीं जा रहा? (**हमेशा: नहीं!**)

#### Stage B — कोड लिखते समय (Implementation Rules)
- [ ] हर नई फ़ाइल `≤ 500` lines (पुरानी फ़ाइलें जैसे `AiConnectorStore.kt`, `JestkApp.kt`, `NestedWebView.kt` को और न बढ़ाएँ!)।
- [ ] हर नया user-facing टेक्स्ट `res/values/strings.xml` **और** `res/values-ru/strings.xml` दोनों में (exact parity!)।
- [ ] Compose UI में सही typography token (`headlineSm`, कभी `titleMd` नहीं), no fixed height around text, no `Modifier.blur()`।
- [ ] कोई नया `SettingKeys.*` हो तो उसे `BackupData.kt` (`PORTABLE_SETTINGS` या `SERVICE_SETTINGS`) में जोड़ा।
- [ ] कोई नया `org.json.JSONObject` यूनिट टेस्ट हो तो `@RunWith(RobolectricTestRunner::class)` लगाया।
- [ ] कोई भी KDoc/comment में raw URL, `window` dot double-underscore pattern, या local `/home/` path नहीं लिखा।
- [ ] कोई commented-out code या unused import नहीं छोड़ा।
- [ ] Debug-only code केवल `src/debug/` में रखा (कभी `src/main/` में नहीं)।

#### Stage C — लोकल और CI जाँच (Verification)
- [ ] `bash tools/guardrails.sh` → **6/6 PASS** (`check_invariants`, `file_size_ratchet`, `room_migration_gate`, manifest permissions, `LICENSE`, banned types)।
- [ ] प्रभावित यूनिट टेस्ट लोकल/CI पर **PASS** (और नए कोड के लिए नए यूनिट टेस्ट लिखे गए!)।
- [ ] Room DB बदला हो तो `app/schemas/.../<VERSION>.json` अपडेट और migration test PASS।
- [ ] GitHub Actions पर **`CI (Test & Lint)`** पूरी तरह **हरा (PASS)** — Guardrails + सभी 2664+ Tests + Android Lint।
- [ ] GitHub Actions पर **`Build Android APKs`** पूरी तरह **हरा (PASS)** — Debug + Release APK बने।
- [ ] अगर `.so`/native libs बदली हों: **16 KB ELF alignment PASS** और नया `arm64-v8a` APK साइज़ (MB) दर्ज किया।

#### Stage D — सुरक्षा और प्राइवेसी जाँच (Security Gate)
- [ ] Zero telemetry / zero tracking बना रहा।
- [ ] कोई secret/token/password/keystore चैट, कोड, लॉग या GitHub में लीक नहीं हुआ।
- [ ] Challenge/CAPTCHA pages और `.gov.in`/banking guardrails सुरक्षित हैं।
- [ ] Incognito isolation और SSL certificate errors (no bypass) सुरक्षित हैं।

#### Stage E — डिलीवरी और पढ़ाई (Handoff & Non-Coder Explanation)
- [ ] साफ अंग्रेजी commit message + Pull Request (`PR`) लिंक यूज़र को दिया।
- [ ] यूज़र को **आसान हिंदी में (4–6 लाइनों में)** समझाया: *क्या बनाया, क्यों बनाया, इससे क्या फायदा हुआ, और अगली बार क्या करेंगे*।
- [ ] इस प्लान में उस PR के सामने `[x]` अपडेट किया (प्रगति साफ दिखे!)।
- [ ] **अगला काम शुरू करने से पहले यूज़र के PR Merge / हरी झंडी की पुष्टि ली।**

---

### 8.2 Phase-by-Phase डिटेल्ड चेकलिस्ट (Phase 0 → Phase 16)

#### Phase 0 — नींव, ₹0 पुष्टि और फ़ैसले
- [ ] Mozilla Maven से लेटेस्ट Stable GeckoView वर्ज़न चुना और लॉक किया
- [ ] `geckoview` बनाम `geckoview-omni` साइज़ व फीचर की तुलना दर्ज की
- [ ] `play-services-fido` (Passkeys ON) + `dependenciesInfo = false` तय रखा
- [ ] MPL-2.0 Open Source Notice योजना (Proprietary `LICENSE` के साथ) दर्ज की
- [ ] 16 KB ELF alignment चेक (Feb 2027 deadline!) CI प्लान में जोड़ा
- [ ] Per-ABI साइज़ बजट (`arm64-v8a` ≤ 110 MB) व `-PfastBuild` प्लान पक्का
- [ ] GitHub Secrets (स्थायी `.jks` signing key — ₹0!) की चेकलिस्ट तैयार
- [ ] ₹0 Budget नियम 100% सत्यापित

#### Phase 1 — Gradle, R8, `GeckoRuntime` & Proof-of-Life
- [ ] `settings.gradle.kts` में Mozilla Maven (`includeGroup("org.mozilla.geckoview")`) जोड़ा (no `foojay`!)
- [ ] `app/build.gradle.kts` में Per-ABI GeckoView + `-PfastBuild` जोड़ा
- [ ] सभी dependency व `META-INF` conflicts ठीक किए
- [ ] `app/proguard-rules.pro` में `org.mozilla.geckoview.**` keep rules जोड़े
- [ ] `GeckoRuntimeHolder.kt` strict singleton + lazy background warmup + crash/shutdown delegate बनाया
- [ ] Telemetry OFF, `aboutConfigEnabled(false)`, `extensionsProcessEnabled(true)`, `extensionsWebAPIEnabled(true)`
- [ ] `src/debug/GeckoSmokeActivity` में `https://example.com` खुला और `WebExtensionController.list()` लॉग हुआ
- [ ] Debug + Release असली APK साइज़ (MB) मापा और दर्ज किया
- [ ] सभी `.so` फ़ाइलें **16 KB aligned** verified
- [ ] CI (`CI (Test & Lint)` + `Build Android APKs`) **100% हरा**

#### Phase 2 — Universal Engine Bridge (`engine/core/`)
- [ ] `BrowserEngineType`, `BrowserTabController`, `BrowserTabEvents`, `BrowserEnginePool` pure interfaces बने
- [ ] `BrowserCookieBridge`, `PageScriptBridge`, `ExtensionManager`, `BrowserProxyBridge` interfaces बने
- [ ] `SettingKeys.BROWSER_ENGINE` जोड़ा और `BackupData.kt` में classify किया
- [ ] `engine/webview/` में पुराना WebView सुरक्षित तरीके से wrap हुआ (0 behavior change!)
- [ ] `AppContainer.kt`, `WebViewContainer.kt`, `WebViewContainerHost.kt`, `WebViewClientBinder.kt` अडैप्टर पर आए
- [ ] सभी पुराने **2664+ यूनिट टेस्ट** और `guardrails.sh` **PASS**

#### Phase 3 — GeckoView Core Engine (`engine/gecko/`)
- [ ] `GeckoSessionPool` LRU cap (3–5 live sessions) + `saveState()` / `close()` / `restoreState()` + `onTrimMemory`
- [ ] Incognito (`usePrivateMode(true)`) और Workspace isolation (`contextId(workspaceId)`)
- [ ] `GeckoViewHost` (`BACKEND_SURFACE_VIEW` default, `onFirstComposite`, `capturePixels()`)
- [ ] `ScrollDelegate` + Pull-3-Action Pill + `WindowInsets.ime` / `setDynamicToolbarMaxHeight` (no keyboard gap!)
- [ ] `rebind(activityProvider)` pattern सभी delegates पर (rotation/theme recreate safe!)
- [ ] `GeckoNavigationDelegate`: server redirects (`301/302/303/307/308`) ALLOW, `.gov.in` HTTPS upgrade, `ExternalAppResolver`, `PopupGate`, SSL error screen (no bypass!)
- [ ] `GeckoProgressDelegate` + `GeckoContentDelegate` (long-click menu, fullscreen, crash/kill recovery)
- [ ] `GeckoPromptDelegate` (JS dialogs, file picker, `<select>`, date/time, basic auth, share)
- [ ] `GeckoPermissionDelegate` (camera, mic, location, notifications, autoplay, Widevine DRM)
- [ ] Autofill delegate + Dark Mode (`preferredColorScheme`) + Desktop `1024px` + Site Zoom (`www.` safe)
- [ ] Favicon (`isSameDomain` safe!), `session.finder`, `session.pdfFileSaver`, Print

#### Phase 4 — Real WebExtensions System
- [ ] Pure Kotlin `BrowserExtension` + `ExtensionInstallError` (सभी 11 प्रकार!)
- [ ] Room DB `v22 → v23` (`installed_extensions` + `MIGRATION_22_23` + `23.json` + migration test + `room_migration_gate.py`)
- [ ] `GeckoExtensionManager`: `controller.list()`, AMO 1-click install, `.xpi` file/URL install, `ensureBuiltIn`
- [ ] Signature check ON (release), Install Permission Dialog, Private Browsing toggle, Enable/Disable, Uninstall
- [ ] `WorkManager` Auto-Update (24h Wi-Fi/idle) + `onUpdatePrompt` + `onOptionalPrompt`
- [ ] `ActionDelegate` (Icon + Badge + `ExtensionPopupSheet` maxHeight 80%, `imePadding()`, scrollable)
- [ ] `TabDelegate` / `SessionTabDelegate` (`tabs.*`, `options_ui`, Capability Matrix documented!)
- [ ] `DownloadDelegate` → Phase 5 Downloader
- [ ] `ExtensionsScreen.kt` + `PageActionsSheet` Pinned Row + Chrome Web Store Helper Banner + EN/RU parity
- [ ] Top 10 Extension Test Matrix (uBlock Origin, Dark Reader, Bitwarden, SponsorBlock, Violentmonkey आदि) PASS

#### Phase 5 — Cookie Jar, Atomic Burn, Downloads & Media
- [ ] सभी 3 `CookieManager` callers (`WebViewPoolProfiles.kt`, `DownloadHttpClient.kt`, `CleanVideoPlayerOverlay.kt`) माइग्रेट
- [ ] Atomic Burn All Data (active sessions close → `StorageController.clearData` → disk caches wipe)
- [ ] `onExternalResponse` → `HoriDownloadManager` / `SegmentedDownloadRunner` (4/8/12 connections, immediate write safe!)
- [ ] Authenticated stream passthrough + `blob:`/`data:` + `.ics`/`.apk`/100 MB+ test
- [ ] `GeckoMediaSessionDelegate` → `BackgroundPlaybackService` + Fullscreen + PiP + Widevine DRM + referrer policy

#### Phase 6 — Ad Blocking, Smart Coexistence, Stealth, Translate & Reader
- [ ] GeckoView ETP (`AD`, `ANALYTIC`, `SOCIAL`, `CRYPTOMINING`, `FINGERPRINTING`, dFPI) → `SiteShieldSheet`
- [ ] Optional built-in blocker WebExtension + uBlock Origin Smart Coexistence Auto-Pause
- [ ] CAPTCHA/Challenge pages (`challenges.cloudflare.com`, `hcaptcha.com`, `arkose.com`, `/recaptcha/`) exempt verified
- [ ] Offline ML Kit Translate + Readability v0.6.0 Reader Mode दोनों GeckoView में काम करें

#### Phase 7 — NavAI AI Automation (38 Tools + 21 `evaluateJavascript` फ़ाइलें)
- [ ] Shared `assets/extensions/navai-bridge/` (`manifest.json`, `background.js`, `content/*.js`) तैयार (Windows-ready!)
- [ ] `GeckoDomBridge.kt` (`WebExtension.PortDelegate`) + सभी 21 `evaluateJavascript` फ़ाइलें migrated
- [ ] सभी **38 AI Tools** + `"ok": true/false` contract + `12s` timeout + word-boundary payment/submit guard verified
- [ ] Security Wall test: बाहरी एक्सटेंशन `navai_ai` port और `AiDeviceKeyStore` को नहीं छू सकता
- [ ] AI द्वारा extension install/disable/uninstall से पहले Human Approval Pause verified
- [ ] Compose Overlays (arrow, typing preview, glowing banner, play/pause, slow glow) untouched & working

#### Phase 8 — Future Windows `.exe` Design Hygiene (आज हर PR पर)
- [ ] `domain/`, `engine/core/`, `core-crypto/` में zero `android.*` imports verified
- [ ] Backup JSON में कोई Android-only absolute path नहीं
- [ ] `navai-bridge` JS Desktop-compatible रखा गया
- [ ] Cloud AI Bridge में `platform` फ़ील्ड के लिए रास्ता खुला

#### Phase 9 — UserScripts, Settings, Accessibility & Polish
- [ ] `UserScriptRepository` scripts चल रहे हैं + Violentmonkey export/import
- [ ] Settings में Engine Switch, Extensions, Sync, Proxy/VPN, Password Vault, MPL-2.0 Notices
- [ ] Light/Dark, Font Scale `1.3–2.0`, TalkBack, `headlineSm`, EN ↔ RU exact parity verified

#### Phase 10 — Performance, Size, RAM & Battery
- [ ] `arm64-v8a` APK analyzer audit (`libxul.so`, assets, ML Kit, Compose)
- [ ] On-demand filter/model downloads से बेस APK हल्का किया गया (जहाँ संभव हो)
- [ ] Cold start benchmark (`benchmark` buildType) WebView बनाम GeckoView दर्ज
- [ ] 10+ tabs + 5 extensions RAM & battery test (3–4 GB और 6–8 GB फ़ोन)

#### Phase 11 & 12 — Ultra Security Audit, Full Device QA & Release
- [ ] 24-Point Real Device Smoke Test Matrix 100% PASS
- [ ] Play Protect + 16 KB ELF + Zero Telemetry + No Key Leak audit PASS
- [ ] `v2.0.0-alpha.1` → `v2.0.0-beta.1` → `v2.0.0` (GitHub Releases, ₹0!)
- [ ] स्थायी `.jks` signing key से `v1+v2+v3` signed release verified

#### Phase 13 — Cloud Sync (₹0 E2EE Zero-Knowledge)
- [ ] `core-crypto/` AES-256-GCM + Argon2id unit tests PASS
- [ ] Pluggable backend (Cloudflare Free Tier / WebDAV / Google Drive AppData)
- [ ] Bookmarks, Workspaces, History, Site Zoom, Settings, Search Engines, Extension IDs, Vault sync toggles
- [ ] Tombstone conflict resolution (`id`, `updatedAt`, `deletedAt`, `deviceId`) tested
- [ ] QR Code device pairing + WorkManager background sync (Wi-Fi/charging)

#### Phase 14 — Built-in Proxy, DoH & User-Owned WireGuard VPN (₹0)
- [ ] Global & Per-Workspace HTTP/HTTPS/SOCKS5 proxy + Orbot preset (`127.0.0.1:9050`) + bypass list
- [ ] DoH presets (Cloudflare, Quad9, AdGuard, Custom)
- [ ] WebRTC IP leak protection + optional Fail-Closed ("Kill Switch") tested
- [ ] `VpnService` WireGuard `.conf`/QR import + connect/disconnect + split tunneling + zero shady servers

#### Phase 15 — Encrypted Password Vault + Passkeys (₹0)
- [ ] Room DB `v23 → v24` (`vault_entries` ciphertext-only + `vault_meta` + migration test)
- [ ] Hardware-backed Android Keystore + Argon2id + AES-256-GCM + Biometric unlock
- [ ] `FLAG_SECURE` (no screenshot!), auto-lock timer, 30s clipboard auto-clear, recovery key
- [ ] Password Generator, Strength Meter, TOTP (bonus), Encrypted CSV/JSON export & import
- [ ] Autofill/Save prompt + Passkeys (`play-services-fido` ON) + Bitwarden/Proton Pass coexistence

#### Phase 16 — Split-Screen / Dual Pane Browsing
- [ ] Pure Kotlin `SplitScreenState` + `minWidth < 320dp` auto single-pane fallback
- [ ] Portrait vertical & Landscape/Tablet/Windows horizontal split + draggable divider + double-tap 50/50
- [ ] Focused-pane glow (address bar/back/AI/extensions केवल सक्रिय pane पर!)
- [ ] Long-press "Open in Split Screen" + Swap Panes + Close Split + Low-RAM throttle

---

> **📌 अगला कदम:** जब आप **PR #2** को मर्ज करके कहें **"शुरू करो"**, तभी हम **PR #3 (Phase 0 + 1.1)** की पहली छोटी चेकलिस्ट के साथ कोडिंग शुरू करेंगे! उससे पहले कोई कोड नहीं छुआ जाएगा।

