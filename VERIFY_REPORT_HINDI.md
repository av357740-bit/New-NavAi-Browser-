# NavAI Browser — पूर्ण वेरिफिकेशन रिपोर्ट (NAVAI_2 + NAVAI_4 + §1 Strict Greps)

> **टूलचेन स्थिति:** **`NOT RUN — NO_ANDROID_TOOLCHAIN`** (`java`, `javac`, `gradle`, `adb`, `apksigner`, `aapt` अनुपस्थित)। कोई झूठा बिल्ड/डिवाइस PASS नहीं लिखा गया है।

---

## 1. §1 की 10 अनिवार्य Grep/Script जाँचें (वास्तविक आउटपुट)

| # | नियम | कमांड | वास्तविक नतीजा | स्थिति |
|---|---|---|---|---|
| 1 | `BrowserTab` नाम नहीं | `grep -rn "BrowserTab" app/src` | खाली | **PASS** |
| 2 | `FestiveClock` टाइप नहीं (`FestiveClockState` + `State<Float>`) | `grep -rnE "\bFestiveClock\b" app/src` + `JestkApp.kt:333` | खाली; `JestkApp.kt:333` को `festiveFade: State<Float>` पर फिक्स किया (`import androidx.compose.runtime.State`) | **FIXED & PASS** |
| 3 | `applyWebPrefs` import मौजूद | `grep -rn "applyWebPrefs" app/src` | `WebViewClientBinder.kt:14` पर `import com.jestk.browser.engine.applyWebPrefs` मौजूद | **PASS** |
| 4 | API 27+ कॉल पर `Build.VERSION.SDK_INT` गार्ड (`minSdk 26`) | `grep -rnE "backToSafety|SafeBrowsingResponse" app/src` | `JestkWebViewClient.kt:265` पर `if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)` + `import android.os.Build` | **FIXED & PASS** |
| 5 | `settings.gradle.kts` में foojay प्लगिन नहीं | `grep -n "foojay" settings.gradle.kts` | खाली | **FIXED & PASS** |
| 6 | `gradle.properties` मेमोरी व पैरेलल सेटिंग | `grep -nE "daemon\.jvmargs|parallel" gradle.properties` | `org.gradle.parallel=false`, `kotlin.daemon.jvmargs=-Xmx4g` | **PASS** |
| 7 | `strings.xml` EN/RU बराबर गिनती | `<string name=` count | `EN=705`, `RU=705` (`plurals: 8/8`, `FORMAT_DIFF: []`, `MISSING_R_PLURALS: []`, `R.string.ok` = `android.R.string.ok`) | **PASS** |
| 8 | दस्तावेज़ों में Prosto शून्य | `grep -ric prosto README.md LICENSE CONTRIBUTING.md SECURITY.md CODE_OF_CONDUCT.md` | सभी 5 में **`0`** | **FIXED & PASS** |
| 9 | `LICENSE` में कोई OSS लाइसेंस नहीं | `grep -rilE "MIT License|Apache License|GPL" LICENSE` | कोई मिलान नहीं | **PASS** |
| 10 | फ़ाइल साइज़ रैचेट | `python3 tools/file_size_ratchet.py` | `RATCHET EXIT 0` (सभी फ़ाइलें ≤ 500 non-blank लाइनें) | **PASS** |

---

## 2. अतिरिक्त गेट व NAVAI_2 / NAVAI_4 सबूत

- **`bash tools/guardrails.sh`:** **PASS (6/6)** — सभी 23 architectural invariants, `file_size_ratchet.py`, `room_migration_gate.py` (`VERSION=22, migrations=15, schema verified`), AndroidManifest प्रतिबंधित परमिशन चेक, proprietary `LICENSE` चेक, और banned types चेक पास।
- **`setInitialScale`:** `grep -rn "setInitialScale" app/src` → **खाली (PASS)**।
- **`translate.googleapis.com` सच (दोनों तरफ जाँच):** कोई लाइव कोड कॉल **नहीं** है; केवल कमेंट (`TranslateEngine.kt:42`) और ad-filter allowlist (`app/src/main/assets/filters/standard/ads/ru-adlist.txt:27001`) में मौजूद।
- **`bash ./gradlew` सभी 3 workflows में:** `build.yml:43`, `ci.yml:37,40`, `release.yml:37,40` — सभी में `bash ./gradlew` मौजूद; साथ ही `gradle/gradle-daemon-jvm.properties` में `toolchainVersion=17` पिन।
- **ProGuard `@JavascriptInterface`:** `app/proguard-rules.pro:12–15` में `-keepattributes JavascriptInterface` और `@android.webkit.JavascriptInterface <methods>;` सुरक्षित।
- **ABI Splits Workflow चयन (नया फिक्स):** `build.yml:59` व `release.yml:65` में `'*universal*.apk'` को प्राथमिकता दी गई है।
- **Readability.js सत्यापन:** `ReaderEngine.kt:111–124,175` — `isProbablyReaderable` गेट, `document.cloneNode(true)` पर `new Readability(cloned).parse()`, `var module = undefined;`, और `webView.evaluateJavascript(...)` से इंजेक्शन।
- **Real CSS Page Zoom सत्यापन:** `SiteZoomEngine.kt:211` (`addDocumentStartJavaScript`), `WorkspaceWebPrefs.kt:59–86` (`refreshEffectiveTextZoom` + 200% कैप), `MainActivity.onConfigurationChanged`।
- **ईमानदार आंशिक मिलान:** पुराने compatibility नाम (`Tab.kt:24 topThemeColor`, `DynamicBarColors.kt` param `topThemeColor`, `FestiveClock.kt` `rememberFestiveClock` / `LocalFestiveClock`) जानबूझकर बने हुए हैं।
- **यूनिट टेस्ट फ़ाइलें (8 मौजूद, निष्पादन `NOT RUN — NO_ANDROID_TOOLCHAIN`):** `PageCoverTest.kt`, `DockLayoutSettingTest.kt`, `ResolveBackPressTest.kt`, `PageActionsSheetLogicTest.kt`, `SiteZoomLogicTest.kt`, `TranslateLogicTest.kt`, `ReaderLogicTest.kt`, `SiteZoomRoomTest.kt`।
