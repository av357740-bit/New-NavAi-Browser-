# Contributing to NavAI Browser

## Read this first

NavAI Browser is a **private, proprietary project**. It is not open source and it does not accept outside contributions.

- The repository is private and the code is closed — see [LICENSE](LICENSE).
- Pull requests, patches, feature proposals and code snippets from outside are **not accepted**, and anything sent unsolicited will be closed without review.
- Forking, cloning, redistributing or reusing any part of the code is not permitted without prior written permission from the copyright holder.

If you believe you have found a bug, or you want to report a security problem, follow the routes below instead of opening a pull request.

## Reporting a bug

Open an issue **only if you have been given access to this repository**. A useful report contains:

1. What you did (the exact steps, in order).
2. What you expected to happen.
3. What actually happened.
4. Device model, Android version, app version (`Settings → About`).
5. A screenshot or screen recording when the problem is visual.
6. Logcat output, if you can capture it.

Please do not paste personal data, phone numbers, addresses, OTPs, bank details or screenshots containing them.

## Reporting a security problem

Never open a public issue for a security problem. Follow [SECURITY.md](SECURITY.md).

## If you have been invited to work on this repository

These are the house rules. They exist because every one of them has already cost a broken build.

### Before you write code

- **Grep before you name anything.** The tab model is `domain/model/Tab.kt` — there is no `BrowserTab`. Invented type names have broken the build four times.
- **Every symbol needs its import.** Extensions such as `applyWebPrefs` live in `engine/WorkspaceWebPrefs.kt`; import them explicitly.
- **Read the class before using a field.** `Tab` has `themeColor`, `bottomThemeColor` and `workspaceId` — not `topThemeColor`.
- **No new dependency** without asking first. This project runs on a ₹0 budget and every megabyte matters.

### While you write code

- Kotlin only, Jetpack Compose and Material 3. No XML layouts, no Java.
- No composable longer than ~200 lines, no file longer than 500 lines.
- Every user-visible string goes in **both** `values/strings.xml` and `values-ru/strings.xml`, with identical key sets.
- Every icon gets a content description; every interactive row gets a `testTag`.
- Keep the existing features working: dock, workspaces, incognito, AI overlay, pull-down pill, tool router.
- Never commit a keystore, a token, an API key, a bridge URL or any personal data.

### Before you push

- `bash ./gradlew assembleDebug assembleRelease` must pass.
- Run the project checks (`tools/check_invariants.py`, `tools/file_size_ratchet.py`, and any gate scripts in `tools/`).
- Update `MEMORY.md` and `MISTAKES.md` — a repeated mistake gets its counter incremented.
- Write down every file you changed, with its full path.

### Commit messages

Short, imperative, one idea per commit: `fix: thread WebView calls on the main dispatcher`, `feat: page-actions bottom sheet`. No emoji, no "update", no "fixes".

## Licence of contributions

Anything you contribute, if it is accepted, becomes part of this proprietary project and is covered by the project's copyright notice. Do not contribute code you do not own, and do not paste code from open-source projects with incompatible licences.

