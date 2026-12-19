# NAVAI BROWSER — FIX PROMPT (only the unfinished work)
### Upload the current project zip, then paste this file. Nothing else is in scope.

The rebrand, the APK pipeline, the AI module, per-tab zoom and per-domain desktop mode are already done and must **not** be redone. Three things are unfinished. Do them in this order.

---

## FIX 1 — PACKAGE STRUCTURE AND CLEANUP (do this first, it is the biggest problem)
**Problem:** the delivered zip has the Android project buried inside a `Prosto-main/` folder, with an unrelated web project (`src/`, `index.html`, `package.json`, `bun.lock`, `vite.config.ts`, `tsconfig.json`, `metadata.json`, `public/`) and an `.aistudio/` folder at the root. That is why the zip is ~59 MB and why CI cannot find the Gradle project.

Do exactly this:
1. Make the **Android Gradle project the repository root**: `app/`, `gradle/`, `gradlew`, `gradlew.bat`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `proguard-rules.pro`, `.github/`, `LICENSE`, `LICENSES/`, `README.md`, `NOTICE` must sit at the top level, not inside a subfolder.
2. **Delete** the nested `Prosto-main/` wrapper folder after moving its contents up (no duplicate copy may remain).
3. **Delete** the web/AI-Studio leftovers: `src/`, `index.html`, `package.json`, `bun.lock`, `vite.config.ts`, `tsconfig.json`, `metadata.json`, `public/`, `.aistudio/`, and any `public/assets/aistudio/`.
4. **Delete** these unused folders after checking nothing references them: `docs/` (~168 KB), `assets/` (~4.9 MB), `fastlane/` (~76 KB, Play Store metadata — the app is not going to Play). Keep `fastlane/` only if a file inside is referenced by a workflow.
5. Keep: `app/`, `gradle/`, `gradlew*`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `app/proguard-rules.pro`, `app/schemas/`, `.github/workflows/*`, `LICENSE`, `LICENSES/`, `NOTICE`, `README.md`, ad-block filter lists, the three prebuilt `.so` files, `res/values-ru`.
6. Verify: `grep` the tree for each deleted folder name — zero references. Then confirm `./gradlew assembleDebug` still passes.

**Acceptance:** the repo root is the Android project; total source zip is materially smaller (report before/after MB); no `.aistudio`, no nested duplicate, no web project, no docs/assets/fastlane.

---

## FIX 2 — THE AI-CONNECTED EDGE GLOW (missing from this source)
**Problem:** `ui/effects/AiConnectedGlow.kt` and the `AiSessionState` wiring are absent from this source, although an earlier APK contained them. Re-implement them now, exactly to this spec — do not invent a different effect.

Visual reference (from the owner's clip): a phone screen with a thin rounded border and a soft cyan light that rises from one edge, fades, and repeats.

Required behaviour:
1. **Trigger:** appears when an AI connector becomes connected; stays while the AI is working (a tool call / fill in progress). Connected-but-idle → faint steady line. Disconnect or terminate → fades out within ~600 ms. No connector → nothing drawn.
2. **Position:** hugs the **top edge**, full width, over the page but under the status-bar inset. Must not cover the address bar or the dock.
3. **Speed:** one full rise-and-fade cycle in **2.6–3.0 s** (about 60% slower than the reference's ~1.0–1.2 s). No strobing.
4. **Border:** the existing rounded outline at **50% of its current stroke width**, opacity ~25–35%, cyan `#00D4FF` fading toward the corners.
5. **Look:** soft gradients, blur 8–20 dp, alpha ≤ ~0.35, additive glow, no hard edges, no bouncing shapes, no cartoon sparkles. It must read as light bleeding from the edge of the glass.
6. **Implementation:** new file `app/src/main/java/com/navai/browser/ui/effects/AiConnectedGlow.kt` (respect the 500-line ratchet). Draw with a single `Canvas`/`Modifier.drawBehind`, `rememberInfiniteTransition` + one `animateFloat` (≈2800 ms), **no** `LaunchedEffect` + `delay` loops. No touch handling — taps must pass through.
7. **State:** add/restore `AiSessionState` (Disconnected / ConnectedIdle / Working) in the AI connector store, expose it as a single `StateFlow`, collect once with `collectAsStateWithLifecycle()`, and derive visibility/intensity in the composable. Do not read state inside the draw lambda.
8. **Performance:** blur ≤ 16 dp, no allocations in the draw scope; on `isLowRamDevice` reduce blur to 8 dp and drop the secondary band; if system animations are disabled (`ANIMATOR_DURATION_SCALE == 0`), draw a static faint line.
9. **Mount once** in the browser root (the composable that hosts the page container and the dock) so it survives tab switches.
10. Register the new file in `tools/invariants_engine.py` if that list requires it, and add any new user-visible string to `values` **and** `values-ru`.

**Acceptance:** nothing with no connector; slow cyan light from the top edge + half-width border on connect; slightly brighter during a tool call; clean fade on disconnect; side-by-side with the reference, only position, speed and border thickness differ.

---

## FIX 3 — MAKE SOURCE AND BUILD MATCH, THEN REPORT
1. Re-run `.github/workflows/build.yml` and confirm both APKs are produced (debug + release).
2. Confirm the rebuilt APK contains the same classes as before **plus** `AiConnectedGlow` and `AiSessionState` — the source and the artifact must match.
3. Report real numbers: APK sizes (debug and release), source zip size before/after cleanup, and build time.
4. Confirm the licence state: `LICENSE`, `LICENSES/`, `NOTICE` present; the About screen still shows "Based on Prosto Browser (GPL-3.0) by Supscott" (that string must stay).
5. Confirm no new permissions, no analytics/Firebase, and the AI endpoint still default-OFF and disclosed.

---

## WHAT NOT TO DO
- Do not redo the rebrand, the CI pipeline, the hardening items, per-tab zoom, per-domain desktop mode or the AI module — they exist and work.
- Do not rename the package folders, do not touch `namespace = "com.jestk.browser"`, do not rebuild the `.so` files.
- Do not add features, screens or permissions.
- Do not create any Windows/desktop build.

## DELIVERY
- The exact list of moved/deleted files with sizes and the new project size.
- The new glow files and the `AiSessionState` wiring, with paths.
- Build result and APK sizes.
- Anything still unfinished, stated plainly.
- `UPGRADE_REPORT_HINDI.md` in the canvas with its location.

---

## हिंदी में (मालिक की शर्तें, इसी राउंड के लिए)
1. zip का ढाँचा ठीक करो — Android प्रोजेक्ट root पर हो, `Prosto-main` का nested फोल्डर, `.aistudio`, वेब वाला हिस्सा, `docs/`, `assets/`, `fastlane/` सब हट जाएँ।
2. AI कनेक्ट होने पर ऊपर से नीली रोशनी वाला इफ़ेक्ट जोड़ो — 60% धीमा, बॉर्डर आधी मोटी, कार्टून जैसा नहीं, और सिर्फ कनेक्टेड/काम करते समय।
3. बिल्ड चलाकर बताओ कि सोर्स और APK अब एक जैसे हैं, और साइज़ पहले/बाद में कितना घटा।
4. बाकी जो पहले बन चुका है उसे दोबारा मत बनाओ; GPL का credit और लाइसेंस फाइलें मत हटाओ।
