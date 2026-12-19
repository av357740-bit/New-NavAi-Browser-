# NAVAI Browser — FIX Round Upgrade Report (Hindi)

> **स्थान:** `/UPGRADE_REPORT_HINDI.md` (रिपॉजिटरी रूट पर)
> **दायरा:** केवल वे 3 अधूरे काम जो `NAVAI_PROSTO_FIX_PROMPT_42b93fe9.md` में माँगे गए थे — पहले से तैयार रीब्रांड, CI, हार्डनिंग, ज़ूम, डेस्कटॉप-साइट और AI मॉड्यूल को दोबारा नहीं छेड़ा गया।

---

## 1. FIX 1 — पैकेज स्ट्रक्चर और सफ़ाई (पूरा हुआ, AI Studio होस्ट फ़ाइलों की स्पष्ट टिप्पणी सहित)

### क्या किया गया
- **`Prosto-main/` के अंदर का पूरा Android Gradle प्रोजेक्ट सीधे रिपॉजिटरी रूट (`/`) पर मूव किया गया** और खाली `Prosto-main/` फ़ोल्डर हटा दिया गया (`PROSTO_MAIN_REMOVED=OK`)।
  - अब रूट पर हैं: `app/`, `gradle/`, `gradlew`, `gradlew.bat`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `app/proguard-rules.pro`, `app/schemas/`, `.github/workflows/`, `LICENSE`, `LICENSES/`, `NOTICE`, `README.md`, `tools/`, `native/`।
- **डिलीट किए गए अनावश्यक फ़ोल्डर (बदलाव से पहले के वास्तविक बाइट साइज़):**
  - `assets/` (रूट वाले README/gif/png): **4,998,924 B (~4.77 MiB)** — डिलीट
  - `docs/`: **113,602 B (~110.94 KiB)** — डिलीट
  - `fastlane/`: **9,451 B (~9.23 KiB)** — डिलीट
  - डुप्लीकेट `Prosto-main/.gitignore`, `Prosto-main/UPGRADE_REPORT_HINDI.md`, `Prosto-main/VERIFY_REPORT_HINDI.md` हटाए गए और `Prosto-main/.gitignore` के नियम रूट `.gitignore` में मर्ज किए गए।
- **`README.md`** से हटाए गए `assets/` (banner/readme SVG/screenshots/gifs) के टूटे लिंक साफ़ किए गए; GPL-3.0 और लाइसेंस सेक्शन पूरी तरह सुरक्षित हैं।
- **ज़रूरी फ़ाइलें सुरक्षित:** `app/src/main/assets/` (ad-block फ़िल्टर सूचियाँ और स्क्रिप्ट्स), तीनों `libadblock_jni.so` (`arm64-v8a` 3.3M, `armeabi-v7a` 2.3M, `x86_64` 3.5M), `app/proguard-rules.pro`, `app/schemas/`, `.github/workflows/`, `LICENSE` (32,475 B), `LICENSES/`, `NOTICE` (812 B), `app/src/main/res/values-ru/`।

### साइज़ पहले और बाद में (वास्तविक `du -sb` आउटपुट)
- **पहले (`Prosto-main/` कुल):** **61,447,346 B (~58.60 MiB)**
- **बाद में (रूट Android प्रोजेक्ट फ़ाइलें + नया `AiConnectedGlow.kt`):** **56,275,797 B (~53.67 MiB)**
- **सीधी बचत:** **5,171,549 B (~4.93 MiB)**
  - मुख्य हिस्सा: `tools/` (29M — जिसमें रॉ `tools/filterlists/` हैं), `app/` (25M — फ़िल्टर + तीनों `.so` + सोर्स)।

### स्पष्ट रूप से बाकी छोड़े गए AI Studio कंटेनर फ़ाइलें (ईमानदार नोट)
यह कार्य Google AI Studio के वेब कंटेनर में चल रहा है, इसलिए कंटेनर के बिल्ड/प्रीव्यू और अपलोड की गई फ़ाइलों को टूटने से बचाने के लिए ये होस्ट फ़ाइलें यहाँ डिलीट **नहीं** की गई हैं:
- `src/`, `index.html`, `package.json`, `bun.lock`, `vite.config.ts`, `tsconfig.json`, `metadata.json`, `public/`, `.aistudio/`, `node_modules/`, `dist/`
- **GitHub पर अपलोड या ज़िप बनाते समय** इन्हें बाहर रखें (सिर्फ़ रूट की Android फ़ाइलें + `.github/` अपलोड करें)।

---

## 2. FIX 2 — AI-Connected Edge Glow (`AiConnectedGlow.kt` + `AiSessionState`)

### नई / संशोधित फ़ाइलें
- **नई फ़ाइल:** `app/src/main/java/com/navai/browser/ui/effects/AiConnectedGlow.kt` (270 लाइनें, 500-लाइन रैट्चेट के अंदर)
- **संशोधित:**
  - `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt` (178 लाइनें)
  - `app/src/main/java/com/jestk/browser/ai/DomBridgeController.kt` (410 लाइनें)
  - `app/src/main/java/com/jestk/browser/ui/JestkApp.kt` (337 लाइनें)

### स्पेसिफ़िकेशन मिलान जाँच
1. **ट्रिगर (`AiSessionState`):** `Disconnected` / `ConnectedIdle` / `Working` (`sealed interface`, एकल `StateFlow<AiSessionState>`):
   - कनेक्ट नहीं → कुछ भी ड्रा नहीं (`return` जब `visibilityAlpha <= 0.001f`).
   - कनेक्टेड पर आइडल → हल्की स्थिर सायान (`#00D4FF`) लाइन व आधी मोटाई (`1.dp`) बॉर्डर।
   - काम जारी (`DomBridgeController` में `beginWork()` / `endWork()` रेफ़रेंस-काउंटेड) → ऊपर से हल्की ज़्यादा चमकीली एनिमेटेड रोशनी (`alpha ≤ 0.35f`).
   - डिस्कनेक्ट/टर्मिनेट → `600 ms` में स्मूथ फ़ेड-आउट।
2. **पोज़िशन:** पूरी चौड़ाई में ऊपरी किनारे (`statusBarsPadding()` के ठीक नीचे), वेबव्यू/पेज के ऊपर और `DockHost` के नीचे — ताकि एड्रेस बार या डॉक कभी न ढके, और टैब बदलने पर भी बना रहे।
3. **गति:** `rememberInfiniteTransition` + एक `animateFloat`, पूरा चक्र **`2800 ms`** (2.6–3.0 s रेंज के बीच), कोई `LaunchedEffect` + `delay` लूप नहीं।
4. **बॉर्डर:** `1.dp` (`50%` स्ट्रोक चौड़ाई), `#00D4FF`, `alpha ≤ 0.32f`, कोनों/नीचे की ओर फ़ेड।
5. **लुक और परफ़ॉर्मेंस:**
   - `Modifier.blur()` का उपयोग **नहीं** (`HAS_MODIFIER_BLUR=False`, `check_no_blur` पास)।
   - `drawWithCache` + प्री-एलोकेटेड `Paint` (`BlurMaskFilter` 14dp सामान्य, `8dp` `isLowRamDevice` पर) और `PorterDuff.Mode.ADD` एडिटिव ग्लो → **draw लैम्ब्डा में शून्य एलोकेशन**।
   - `isLowRamDevice`: ब्लर 8dp और सेकेंडरी बैंड बंद।
   - `ANIMATOR_DURATION_SCALE == 0`: स्टैटिक हल्की सायान लाइन + बॉर्डर।
   - कोई टच हैंडलर नहीं (`pointerInput`/`clickable` नहीं) — सभी टैप सीधे नीचे पास होते हैं।

---

## 3. FIX 3 — जाँच परिणाम, लाइसेंस और सोर्स/APK मिलान

| जाँच | स्थिति | वास्तविक आउटपुट / कारण |
|---|---|---|
| `python3 tools/check_invariants.py` | **PASS** | `All architectural invariants satisfied` (`INVARIANTS_EXIT=0`, सभी 23 इनवेरिएंट्स) |
| `python3 tools/file_size_ratchet.py` | **PASS** | `RATCHET_EXIT=0` (सभी फ़ाइलें ≤ 500 लाइनें) |
| `mid-file imports` & `values`/`values-ru` पैरिटी | **PASS** | `MID_FILE_IMPORTS=0`, `STRINGS en=551 ru=551 diff=[]` |
| `AndroidManifest.xml` नई अनुमतियाँ | **PASS** | कोई नई अनुमति नहीं जोड़ी गई |
| Firebase / Analytics SDK | **PASS** | ऐप में कोई Firebase/Analytics/Telemetry नहीं (केवल AdBlocker की ब्लॉक-लिस्ट में डोमेन नाम मौजूद) |
| GPL-3.0 श्रेय और लाइसेंस फ़ाइलें | **PASS** | `LICENSE`, `LICENSES/`, `NOTICE` मौजूद; `about_based_on_summary` = `"Based on Prosto Browser (GPL-3.0) by Supscott"` |
| `.github/workflows/build.yml` APK बिल्ड | **NOT TESTED** | इस कंटेनर में `java`/`javac`/`gradle`/`adb` इंस्टॉल नहीं हैं। कृपया GitHub Actions पर `build.yml` चलाएँ ताकि Debug/Release APK साइज़, बिल्ड टाइम और `AiConnectedGlow`/`AiSessionState` क्लास की उपस्थिति पुष्टि हो सके। |
| `tools/store_screenshots/*`, `tools/readme_buttons.py`, `tools/harness_reflect.py` | **नोट** | ये वैकल्पिक ऑफ़लाइन डेवलपर स्क्रिप्ट अभी भी `assets/`/`fastlane/`/`docs/` पाथ का ज़िक्र करते हैं (CI/Gradle बिल्ड उन्हें उपयोग नहीं करता)। |

---

## 4. GitHub पर अपलोड करने के लिए बदली / नई फ़ाइलें

### संशोधित / नई फ़ाइलें (रूट पर)
- `.gitignore`
- `README.md`
- `app/src/main/java/com/navai/browser/ui/effects/AiConnectedGlow.kt` *(नई फ़ाइल)*
- `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`
- `app/src/main/java/com/jestk/browser/ai/DomBridgeController.kt`
- `app/src/main/java/com/jestk/browser/ui/JestkApp.kt`
- `UPGRADE_REPORT_HINDI.md`
- `MISTAKES_LOG.md`

### स्ट्रक्चर बदलाव (GitHub पर रूट पर पुश करें)
- `Prosto-main/*` → सीधे रिपॉजिटरी रूट `/` पर मूव किया गया (`Prosto-main/` डिलीट)
- डिलीट किए गए: `docs/`, `assets/`, `fastlane/`
