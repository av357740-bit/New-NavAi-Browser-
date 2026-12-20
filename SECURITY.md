# Security Policy

## Supported versions

NavAI Browser is a personal, private project. Only the **latest release** is supported — security fixes are made there and nowhere else.

| Version | Supported |
|---|---|
| Latest release | ✅ |
| Anything older | ❌ |

## Reporting a vulnerability

**Do not open a public issue, pull request or discussion for a security problem.**

Use GitHub's private reporting instead:

1. Open the **Security** tab of this repository.
2. Choose **Report a vulnerability** (private vulnerability reporting).
3. Describe the problem and wait for a reply there.

If the Security tab is not available to you, contact the repository owner directly through GitHub — not through any public channel.

## What to include

- A short title and a clear description of the problem.
- The exact steps to reproduce, in order.
- App version, Android version and device model.
- What an attacker could do because of it (impact).
- A proof of concept if you have one — a screenshot, a log line, a minimal page.
- Whether the issue is already public anywhere.

Never include real personal data in a report: no phone numbers, addresses, OTPs, bank details, ID numbers or screenshots that contain them. Use fake data.

## What is in scope

- The Android app in this repository: browser engine handling, storage, permissions, the AI bridge client, the tool executor, the automation guardrails.
- Anything that lets a website, an extension or another app on the device do something the user did not ask for.
- Anything that leaks data off the device without the user's explicit action.
- Anything that bypasses the built-in refusals (banking, UPI, UIDAI, OTP, CAPTCHA, file uploads, payments).

## What is out of scope

- The Play Protect warning shown for apps installed outside the Play Store — that is platform behaviour, not a defect.
- Problems that require a rooted device, a modified APK or physical access to an unlocked phone.
- Missing features, layout problems and translation typos — use a normal issue for those.
- Vulnerabilities in third-party components (AndroidX, Kotlin, WebView, any connected AI model) — report them upstream; a note here is still welcome.
- Denial of service through absurd input on your own device.

## How reports are handled

- Acknowledgement and triage happen as time allows; this is a one-person project, so please be patient.
- If the report is valid, a fix goes into the next release and the reporter is credited in the release notes unless they ask not to be.
- Please give reasonable time to ship a fix before writing about the issue publicly.

## Good practices this project follows

- No telemetry, no analytics, no crash reporting, no account.
- Data stays on the device; nothing is sent anywhere except to the AI model the owner has explicitly connected.
- Automation refuses banking, UPI, UIDAI, OTP, CAPTCHA, file uploads and payments by design.
- AI work is blocked from touching the page while the owner has not approved it, and irreversible steps always ask first.

Thank you for helping keep NavAI safe.

