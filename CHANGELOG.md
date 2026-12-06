# Changelog


## 0.6.1 (2026-12-06)

- Smoother scrolling on 120 Hz and 144 Hz screens: on Android 15 and newer the app now asks for the display's top refresh rate, instead of the 60 Hz Android uses by default.

## 0.6.0 (2026-12-06)

- Updates are required and easy: when a new version is out, the app shows "Update required" and downloads and installs it by itself (the first time, allow ContextBridge to install apps, then tap Update). Later updates install on their own on Android 12 and newer.
- Smoother on high refresh rate screens: the app and the floating button use your display's highest refresh rate (120 Hz and up).

## 0.5.0 (2026-12-06)

- Select captures on the home screen: long-press one, then tap others or slide your finger over them (like a photo gallery). Delete the selection in one go, or tap All.
- Delete by date: menu → Delete by date… removes captures older than 7, 30 or 90 days, or from days you pick, after showing how many will go.
- Filter captures by words in them, by AI app and by date (Today, Yesterday, Last 7 or 30 days, or picked dates), together.
- "Test key" now shows the provider's reason (for example "API key not valid") instead of raw JSON.
- Safer Pro payments: stricter checks against faked payment emails and wrong amounts.

## 0.4.1 (2026-12-06)

- Fixed the UPI ID used for Pro payments: it is amritpanda@fam (0.4.0 showed amritpanda@famm; please update before buying).
- Pro now costs ₹29 (one-time). Anyone who already has Pro keeps it; payments of ₹99 made for 0.4.0 still unlock it.
- Pro survives the app's encrypted storage being reset (for example after a backup restore): a copy of the key, which works only on that phone, restores it.
- The app can trust more than one signing key, so changing keys later can't break keys already sold.

## 0.4.0 (2026-12-06)

**ContextBridge Pro**, a one-time ₹99 unlock ([guide](docs/PRO.md)):

- Max capture speed, with high accuracy.
- Color themes (Teal, Rose, Amber, Forest) and a pure black dark mode.
- Handoff styles, custom instructions and export all (from 0.3.0) are now part of Pro.
- Buy in the app with any UPI app; Pro unlocks by itself in about a minute. Typing the UPI reference number or getting the key by email are fallbacks.
- Keys are signed for one phone and checked offline every time the app starts.
- Pro banner on the home screen, a redesigned Pro screen and answers to common questions.

Also:

- Project page that plays the demo video on phones: https://amrit-droid-og.github.io/ContextBridge/
- Unit tests for license keys and UPI results.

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
