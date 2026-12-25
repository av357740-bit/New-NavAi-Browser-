# Phase 10: Performance, APK Size, RAM & 16 KB Alignment Audit

Date: 2026-12-25  
Engine: GeckoView `153.0.20260810162159` (`arm64-v8a` split) + WebView fallback  
Budget: ₹0 (zero paid SDKs or dynamic cloud services)

## 1. 16 KB Page-Size ELF Alignment (Android 15/16 / Feb 2027 Requirement)

Verified with `python3 tools/check_16kb_alignment.py app/build/outputs/apk/release/app-arm64-v8a-release-unsigned.apk`:

- **Result:** `PASS` — **16/16** 64-bit `.so` native libraries are 16 KB aligned.

## 2. Measured `arm64-v8a` APK Size Breakdown

| Build | Total File Size | `lib/*.so` (uncompressed / stored) | `assets/` (uncomp / comp) | `classes*.dex` (uncomp / comp) | `res + arsc` (uncomp / comp) |
| :--- | ---: | ---: | ---: | ---: | ---: |
| **Release** (`app-arm64-v8a-release-unsigned.apk`) | **209.7 MB** | 186.0 MB / 186.0 MB | 23.4 MB / 16.5 MB | 9.1 MB / 4.2 MB | 3.5 MB / 2.7 MB |
| **Debug** (`app-arm64-v8a-debug.apk`) | **234.1 MB** | 186.0 MB / 186.0 MB | 23.8 MB / 17.0 MB | 83.3 MB / 27.6 MB | 3.9 MB / 3.1 MB |

### Top Release Entries (uncompressed / stored)
1. `lib/arm64-v8a/libxul.so` — **145.7 MB** (GeckoView engine binary, stored uncompressed for direct mmap / 16 KB page alignment)
2. `lib/arm64-v8a/libtranslate_jni.so` — **15.6 MB** (on-device ML Kit Translation native runtime)
3. `assets/omni.ja` — **14.2 MB / 13.6 MB** (GeckoView runtime resources)
4. `classes.dex` — **9.1 MB / 4.2 MB** (R8-shrunk app + Compose + Room + GeckoView Java/Kotlin)
5. `lib/arm64-v8a/libcrashtools.so` — **5.6 MB**
6. `lib/arm64-v8a/libgkcodecs.so` — **4.7 MB**
7. `lib/arm64-v8a/libcrashhelper.so` — **3.3 MB**
8. `lib/arm64-v8a/libadblock_jni.so` — **3.2 MB**

## 3. Cold-Start, RAM & Battery Guardrails

- **Lazy GeckoView initialization:** `GeckoRuntimeHolder` and `AppContainer.extensionManager` initialize lazily on first use, avoiding cold-start regression when launching on the default lightweight `WebView` engine.
- **Session pool LRU cap (3–4 GB RAM safety):** `GeckoSessionLruTracker` keeps at most **5** live sessions and automatically trims under memory pressure:
  - Normal: `5`
  - Background (`TRIM_MEMORY_UI_HIDDEN`): `3`
  - Low (`TRIM_MEMORY_MODERATE` / `TRIM_MEMORY_RUNNING_LOW`): `2`
  - Critical (`TRIM_MEMORY_COMPLETE` / `TRIM_MEMORY_RUNNING_CRITICAL`): `1`
- **Split-screen low-RAM throttle:** `SplitScreenState.shouldThrottlePane()` flags only the inactive pane on devices ≤ 4 GB RAM.
- **Smart blocker coexistence (Q20):** Built-in ad blocker pauses automatically when `uBlock Origin` or `AdGuard` is enabled in GeckoView, eliminating double filtering CPU/battery overhead.

## 4. Future Size-Trim Candidates (₹0)

- Consolidate offline translation onto GeckoView's built-in `TranslationsController` once GeckoView becomes the default engine, saving **15.6 MB** (`libtranslate_jni.so`).
- Distribute per-ABI APKs (`arm64-v8a`) on GitHub Releases rather than a fat universal APK.
- Re-run `python3 tools/apk_size_report.py <apk> --max-mb 220` before each release tag.
