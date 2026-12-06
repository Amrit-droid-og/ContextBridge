# Changelog


## Unreleased

- Pro: max capture speed with high accuracy (standard capture is paced slightly).
- Pro banner on the home screen and a redesigned Pro screen that shows everything Pro adds.
- One-tap purchase: pay with any UPI app and Pro unlocks by itself (the UPI app's reference number is checked by the key service); typing the reference number or getting the key by email are fallbacks.
- Pro by UPI: pay from any UPI app and get the key by email automatically (Google Apps Script checks the payment); keys are signed and checked offline, and work only on the phone that requested them. An "Activate Pro" link opens the app and unlocks it.
- Pro: color themes (Teal, Rose, Amber, Forest) and a pure black dark mode.
- Pro: license keys are checked against refunds, chargebacks, disputes, ended subscriptions and a limit of 5 activations.
- Unit tests for the license check.
- Project page at amrit-droid-og.github.io/ContextBridge that plays the demo video on phones.
## 0.3.0 (2026-12-05)

### Fixed
- **ChatGPT no longer skips messages.** ChatGPT lays out long replies late; ContextBridge now swipes slowly near message boundaries there (5 of 5 test runs exact).

### Added
- **Stop and keep** during a capture, and **Resume capture** to read further back into the same capture.
- **Capture limits:** whole chat, last 10/20/50/100 messages, or back to a keyword.
- Jump to the newest message before capturing; keep the screen on while capturing; vibrate when done; optionally open the result automatically.
- Quick Settings tile and app-icon shortcuts ("Show capture button", "Last capture"). The floating panel remembers its position.
- Search and per-app filters for captures, search inside a capture, rename captures.
- Long-press a message to copy it or remove it before handing off.
- Capture stats (words, tokens, time taken) and a note when a capture is partial.
- New handoff prompts are copied automatically; character count on the prompt screen.
- Light / dark / system theme setting.
- **ContextBridge Pro** (one-time): handoff styles, custom instructions, export all captures. Google Play build includes it.
- Optional tip link, and a clear explanation shown before turning on Accessibility.

## 0.2.0 (2026-12-05)

First public release.

### Added
- **Send to an AI app (no key):** hand the transcript to Gemini, ChatGPT, Claude or DeepSeek, which writes the handoff prompt with your own account.
- **BYOK upgrades:** provider chips, "Get a key" links, show/hide key, **Test key** button.
- **Interactive setup guide** that checks each step live, including help for Android 13+ "restricted settings".
- **Capture history** with Markdown export, copy raw, delete one or all.
- **Open in...** shortcuts for the finished prompt; the prompt is saved with its capture.
- In-app **privacy policy**; app icon and branding; light and dark themes; draggable floating panel.
- **Per-app profiles** (`AppProfile`): DeepSeek support.
- Debug-only adb commands to drive captures.

### Changed
- **Faster and exact capture:** waits for each scroll animation to settle instead of fixed delays, reuses the list node, and skips ahead through tall messages whose off-screen text is already exposed.
- Stitching works per paragraph in screen order. List markers are attached to their item, and clipped edge items are tolerated.
- UI chrome detection: clickable-but-not-long-clickable elements are skipped (message bubbles are long-clickable).
- Handoff generation runs in the background and survives leaving the screen.
- Release builds are minified (about 1.5 MB APK).

### Fixed
- Duplicated or missing text when a long message spanned screen edges.
- Numbered lists in AI replies labelled as User.
- Floating panel disappearing when the system re-bound the service.
- Crash if the encrypted settings could not be decrypted (for example after a device restore).
- Large handoff prompts could exceed Android's saved-state limit.

## 0.1.0

Internal prototype: capture, transcript, BYOK handoff, copy/share.
