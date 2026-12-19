# NavAI Browser — Fix & Feature Report (Hindi, Round 2)

> **दायरा:** केवल Android APK (`namespace = "com.jestk.browser"` अपरिवर्तित, कोई पैकेज रीनेम नहीं, `.so` फ़ाइलें और `AndroidManifest.xml` की permissions अपरिवर्तित, `LICENSE` / `LICENSES/` / `NOTICE` और `"Based on Prosto Browser (GPL-3.0) by Supscott"` सुरक्षित, ₹0 / कोई Firebase या paid SDK नहीं)।
> **नोट:** इस कंटेनर में `java`, `javac`, `gradle`, `adb` उपलब्ध नहीं हैं — इसलिए `./gradlew assembleDebug assembleRelease` और वास्तविक डिवाइस/ब्रिज परीक्षण यहाँ **`NOT TESTED`** हैं। इन्हें GitHub Actions (`.github/workflows/build.yml`) पर चलाकर सत्यापित करें।

---

## 1. कनेक्शन सुधार (Connection Fixes)

- [x] **1.1 ब्रिज-अनुरूप टोकन फ़ॉर्मैट** — स्थानीय नकली टोकन जनरेटर हटाया; केवल ब्रिज से मिला टोकन स्वीकार/स्टोर (`^navai_(live|cid|code|oat|ort)_<deviceId>_[a-f0-9]{12,}$`)।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ai/AiModels.kt`, `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`
- [x] **1.2 डिवाइस पेयरिंग + WebSocket हैंडशेक** — `deviceId` व 32-hex `deviceSecret` Android Keystore AES-256-GCM में एन्क्रिप्टेड; `GET /api/device/ping`, `POST /api/device/connectors`, `DELETE /api/device/connectors/{id}`, और `WSS /ws/device?deviceId=<id>&secret=<secret>` (exponential backoff `1s..30s`) लागू; UI स्थिति वास्तविक WebSocket हैंडशेक (`Disconnected / Connecting / Connected / Working`) से आती है।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ai/AiDeviceKeyStore.kt`, `app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`, `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`
- [x] **1.3 अलग-अलग एरर संदेश + Retry + Details** — `no_token`, `token_rejected`, `device_not_paired`, `network`, `phone_offline`, `unknown` के लिए अलग संदेश, Retry बटन, और HTTP स्टेटस + token-redacted error body वाला collapsible details पैनल।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ai/AiModels.kt`, `app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`
- [x] **1.4 असली टोकन रोटेशन** — नया कनेक्टर बनाना, पुराना ID डिलीट करना, नया टोकन बदलना, WebSocket दोबारा खोलना, और `last used` + स्थिति (`Active / Pending / Revoked`) दिखाना।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiConnectorCard.kt`
- [x] **1.5 ऑथेंटिकेटेड Test Connection** — `GET /` के भरोसे नहीं; `POST /api/v1/browser/list-tabs` (`{}`) की वास्तविक कॉल से टेस्ट।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ai/AiBridgeClient.kt`, `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`
- [x] **1.6 Client Setup Guide** — कॉपी-रेडी स्निपेट जिसमें base URL, टोकन, `Authorization: Bearer <token>`, `POST /api/v1/browser/list-tabs` (`{}`) उदाहरण, और फोन कनेक्टेड रहने की सूचना शामिल है।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`

---

## 2. अनेक AI मॉडल (No Cap / Multi-Connector)

- [x] **2.1 कनेक्टर सूची** — नाम, मॉडल/प्रोवाइडर, मास्क्ड टोकन, स्थिति, अंतिम उपयोग और enable स्विच के साथ कार्ड।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiConnectorCard.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`
- [x] **2.2 बिना सीमा की वर्चुअलाइज़्ड सूची** — कोई हार्ड कैप नहीं; `LazyColumn` (max height `360.dp`) ताकि 50+ रो भी स्मूथ रहें।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`, `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`
- [x] **2.3 स्वतंत्र नियंत्रण** — हर कनेक्टर अलग से enable/pause/copy/rotate/delete किया जा सकता है; एक डिलीट होने पर बाकी प्रभावित नहीं होते।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiConnectorCard.kt`
- [x] **2.4 एक बार में एक सक्रिय कनेक्टर + ग्लो** — वन-टैप स्विच; ग्लो केवल वास्तविक `ConnectedIdle` / `Working` पर चलता है (`Connecting` पर नहीं)।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`, `app/src/main/java/com/navai/browser/ui/effects/AiConnectedGlow.kt`
- [x] **2.5 Zero-Relay कॉपी-पेस्ट मोड सुरक्षित** — बिना कनेक्टर के भी काम करता है।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ui/overlays/AiFormAssistantSheet.kt`

---

## 3. ऑटोमेशन गति (Automation Speed)

- [x] **3.1 डिफ़ॉल्ट `FAST` (अधिकतम गति, 0 ms कृत्रिम देरी)**।
- [x] **3.2 `FAST / NORMAL / SLOW` + फ्री-टेक्स्ट निर्देश** — `"slow down"`, `"धीरे करो"` आदि को पहचानता है।
- [x] **3.3 मानवीय अंतराल** — `NORMAL` (450 ms, 25 ms/char), `SLOW` (900 ms, 55 ms/char)।
- [x] **3.4 चलते समय स्विच करने योग्य** — `AiFormAssistantSheet` में `FilterChip` और `speedInstruction` फ़ील्ड।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ai/AiModels.kt`, `app/src/main/java/com/jestk/browser/ai/AiConnectorStore.kt`, `app/src/main/java/com/jestk/browser/ai/DomBridgeController.kt`, `app/src/main/java/com/jestk/browser/ui/overlays/AiFormAssistantSheet.kt`, `app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt`

---

## 4. स्क्रीन पर दृश्यमान AI (Visible AI On Screen)

- [x] **4.1 ग्लाइडिंग स्यान `#00D4FF` कर्सर एरो** (~22 dp, ~250 ms glide, gentle pulse)।
- [x] **4.2 फ़ील्ड हाइलाइट रिंग** (2 dp, स्यान, ~30% alpha) + एक्शन लेबल।
- [x] **4.3 ऑटो `scrollIntoView` (smooth)** — छूने से पहले एलिमेंट को स्क्रीन के बीच लाने का प्रयास।
- [x] **4.4 कुछ भी छिपकर नहीं** — स्क्रॉल के बाद भी न दिखने पर `HumanStepPause` से रोककर मालिक से पूछता है।
- [x] **4.5 समाप्ति/रोक पर ऑटो-क्लियर** — सत्र खत्म या STOP होने पर कर्सर व हाइलाइट हटते हैं।
- [x] **4.6 टच नॉन-ब्लॉकिंग + `ANIMATOR_DURATION_SCALE == 0` सपोर्ट** (स्टैटिक कर्सर, कोई ग्लाइड नहीं)।
  - फ़ाइलें: `app/src/main/java/com/navai/browser/ui/effects/AiActionOverlay.kt`, `app/src/main/java/com/jestk/browser/ai/DomBridgeController.kt`, `app/src/main/java/com/jestk/browser/ui/JestkApp.kt`

---

## 5. ब्रांडिंग और पहचान (Branding & Identity)

- [x] **5.1 लॉन्चर नाम `NavAI`**, ऐप के अंदर `NavAI Browser`।
  - फ़ाइलें: `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/strings.xml`, `app/src/main/res/values-ru/strings.xml`
- [x] **5.2 `Pravej Ahmad` क्रेडिट 4 जगहों पर साफ़ पठनीय टेक्स्ट:**
  1. इंट्रो स्क्रीन (`app/src/main/java/com/navai/browser/ui/effects/NavAiIntroOverlay.kt`)
  2. About हेडर (`app/src/main/java/com/jestk/browser/ui/screens/SettingsAboutSection.kt`)
  3. Settings फुटर (`app/src/main/java/com/jestk/browser/ui/screens/SettingsCategoryList.kt`)
  4. होम/न्यू-टैब फुटर (`app/src/main/java/com/jestk/browser/ui/views/HomeScreen.kt`)
- [ ] **5.3 हर जगह एक ही आइकन (आंशिक / artwork लंबित):** इस राउंड में कोई नई आइकन इमेज फाइल नहीं भेजी गई, इसलिए इंट्रो, About हेडर और होम फुटर सभी जगह एकरूप रूप से `R.drawable.ic_launcher_foreground` का उपयोग किया गया है। मौजूदा `mipmap-*/ic_launcher*.png` अपरिवर्तित रखे गए हैं — मालिक द्वारा नई आइकन PNG उपलब्ध कराने पर सभी डेंसिटी बदली जा सकती हैं।
- [x] **5.4 ऐप खोलने पर ~1.45s इंट्रो एनिमेशन** — डीप लिंक / शेयर्ड URL से खोलने पर अपने आप स्किप (`skipIntro = hasIncomingLink`)।
  - फ़ाइलें: `app/src/main/java/com/navai/browser/ui/effects/NavAiIntroOverlay.kt`, `app/src/main/java/com/jestk/browser/ui/MainActivity.kt`, `app/src/main/java/com/jestk/browser/ui/JestkApp.kt`
- [x] **5.5 बाहर निकलने से पहले पुष्टि डायलॉग** — `"Do you really want to exit?"` (`Exit` / `Stay`), और केवल इनकॉग्निटो टैब होने पर डेटा क्लियर होने की चेतावनी।
  - फ़ाइलें: `app/src/main/java/com/jestk/browser/ui/app/NavigationCommandEffect.kt`, `app/src/main/java/com/jestk/browser/ui/JestkApp.kt`
- [x] **5.6 `values` और `values-ru` में पूर्ण समता** — सभी नई स्ट्रिंग्स दोनों फ़ाइलों में जोड़ी गईं (`600 / 600` कुंजियाँ, `0` अंतर)।
  - फ़ाइलें: `app/src/main/res/values/strings.xml`, `app/src/main/res/values-ru/strings.xml`

---

## 6. सत्यापन परिणाम (Verification Status)

| जांच | स्थिति | विवरण |
|---|---|---|
| `python3 tools/check_invariants.py` | **PASS** | सभी 23 आर्किटेक्चरल नियम पास (`SettingsAiSection.kt` का एक अप्रयुक्त `Alignment` इम्पोर्ट हटाने के बाद) |
| `python3 tools/file_size_ratchet.py` | **PASS** | कोई फ़ाइल 500 लाइन से बड़ी नहीं (सबसे बड़ी: `AiConnectorStore.kt`, 481 लाइन) |
| `values` ↔ `values-ru` parity & `R.string.*` | **PASS** | `600 / 600` कुंजियाँ, `0` missing `R.string.*` संदर्भ |
| Mid-file / Duplicate imports & AI Logs | **PASS** | `0` mid-file imports, `0` duplicate imports, `0` `Log.`/`println` in `ai/` |
| Permissions & GPL Attribution & `.so` | **PASS** | कोई नई permission नहीं; `LICENSE`/`LICENSES/`/`NOTICE`/`Based on Prosto Browser (GPL-3.0) by Supscott` व तीनों `.so` ABI सुरक्षित |
| `./gradlew assembleDebug assembleRelease` | **NOT TESTED** | इस वातावरण में JDK/Gradle/Android SDK इंस्टॉल नहीं हैं — GitHub Actions CI पर चलाएं |
| वास्तविक डिवाइस / लाइव Cloudflare ब्रिज परीक्षण | **NOT TESTED** | डिवाइस और `adb` यहाँ उपलब्ध नहीं हैं |
