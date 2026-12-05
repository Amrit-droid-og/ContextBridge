# Changelog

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
