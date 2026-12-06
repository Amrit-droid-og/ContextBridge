<p align="center">
  <img src="docs/assets/social-preview.png" alt="ContextBridge: move any AI chat to any other AI" width="100%">
</p>

<h3 align="center">Your AI chat hit its limit? Take the whole conversation to another AI in seconds.</h3>

<p align="center">
  <a href="https://github.com/Amrit-droid-og/ContextBridge/releases/latest"><img alt="Download APK" src="https://img.shields.io/github/v/release/Amrit-droid-og/ContextBridge?label=Download%20APK&style=for-the-badge&color=4F46E5"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8.0%2B-0D9488?style=for-the-badge&logo=android&logoColor=white">
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/License-MIT-7C3AED?style=for-the-badge"></a>
  <a href="CONTRIBUTING.md"><img alt="PRs welcome" src="https://img.shields.io/badge/PRs-welcome-22C55E?style=for-the-badge"></a>
</p>

<p align="center">
  <b>Claude → ChatGPT → Gemini → DeepSeek → anything.</b><br>
  On-device · No servers · No account · Free, or bring your own key · Open source
</p>

<p align="center">
  <img src="docs/assets/demo.gif" width="300" alt="Demo: capture a Claude chat, ChatGPT writes the handoff prompt, a new chat continues where it left off">
  <br><sub>A Claude chat captured in 5 s, turned into a handoff prompt, and continued in a new chat. <a href="https://amrit-droid-og.github.io/ContextBridge/">Watch the full video (1080p, 60 fps)</a></sub>
</p>

---

## The problem

You've spent two hours with an AI. It knows your project, your decisions, your code and how you like answers. Then:

- **"You've reached the conversation limit."**
- It gets slow, forgetful, or starts contradicting itself.
- You want a second opinion from a different AI, or one with a bigger context window.

Starting over means re-explaining everything. Copy-pasting a long mobile chat by hand is painful.

## The fix

**ContextBridge** scrolls through the chat for you, reads every message, and turns it into **one handoff prompt**: a structured brief any AI can pick up from, exactly where you left off.

1. **Capture.** Open the chat and tap the floating **Capture chat** button. ContextBridge scrolls to the top and reads everything (a few seconds for most chats).
2. **Brief.** Get a clean transcript, then a handoff prompt with: goal · key decisions · current state · open tasks · important code/names/numbers (verbatim) · your preferences.
3. **Continue.** Copy it, or open it straight in Claude, ChatGPT, Gemini or DeepSeek.

**No API key?** Send the chat to an AI app you're already signed into (Gemini is great for this: huge context window) and it writes the prompt with your own account. **Have a key?** Generate it in-app with Gemini (free tier), OpenAI, Anthropic or OpenRouter.

## Screenshots

<p align="center">
  <img src="docs/screenshots/1-setup-guide.png" width="19%" alt="Interactive setup guide with floating capture button">
  <img src="docs/screenshots/2-home.png" width="19%" alt="Home: capture history">
  <img src="docs/screenshots/3-transcript.png" width="19%" alt="Transcript and handoff options">
  <img src="docs/screenshots/4-handoff.png" width="19%" alt="Ready-to-paste handoff prompt">
  <img src="docs/screenshots/5-settings-byok.png" width="19%" alt="Bring your own key">
</p>
<p align="center"><sub>Demo conversation shown. Your captures never leave your phone unless you send them.</sub></p>

## Download

**[Get the latest APK from Releases](https://github.com/Amrit-droid-og/ContextBridge/releases/latest)** (about 1.5 MB, Android 8.0+).

Then follow the in-app setup guide, or:

1. Open ContextBridge and tap **Open Accessibility settings**. Turn on **ContextBridge** (it may be under *Downloaded apps*).
   - Switch greyed out on Android 13+? Go to **App info → ⋮ → Allow restricted settings**, then try again. Android does this for every app installed outside an app store.
2. Tap **Show capture button**.
3. Open a chat in your AI app, scroll to the newest message, and tap **Capture chat**.
4. Pick **Send to an AI app** (no key) or **Generate handoff prompt** (your key), then paste the result into your next AI.

## Supported apps

| App | Status | Notes |
|---|---|---|
| **Claude** (`com.anthropic.claude`) | Tested | Exact, about 4 s for an 8-turn chat |
| **DeepSeek** (`com.deepseek.chat`) | Tested | All 14 messages with correct roles on a 45k-character, 70-screen chat. About 2% of the text can be lost at table or list edges |
| **ChatGPT** (`com.openai.chatgpt`) | Tested | Exact in 5 of 5 runs on a 10-message, 23k-character chat. Slower than other apps (about 40 s for that chat), see [why](docs/FINDINGS.md#chatgpt-lays-out-long-replies-late) |
| Gemini, Copilot, Perplexity, Le Chat, Grok... | Likely | Most chat apps work with the default reader. If one doesn't, [request it](../../issues/new?template=app_support.yml) or add a profile in about 10 lines ([guide](CONTRIBUTING.md#add-support-for-a-new-ai-app)) |

Tested on a Realme RMX5110 (Android 17). Reports from other devices are very welcome.

## Features

- **One-tap capture** from a draggable floating button. Auto-scrolls, dedupes overlapping screens, keeps the order, and labels who said what.
- **Handoff prompt in 6 sections**: goal, decisions, current state, next steps, verbatim details, your style. Long chats are summarized in chunks and then merged.
- **Two ways to generate**: no-key (via an AI app you're signed into) or BYOK (Gemini · OpenAI · Anthropic · OpenRouter) with a **Test key** button and "get a key" links.
- **Capture history** with Markdown export, copy raw, and delete: one capture, a selection (long-press, then slide your finger over more, like a photo gallery), or everything older than a date.
- **Open in...** Claude / ChatGPT / Gemini / DeepSeek with one tap.
- **Interactive setup guide** that checks each step live.
- **Stop and keep / Resume:** stop a capture at any point and keep what was read; resume later to read further back.
- **Capture limits:** the whole chat, only the last 10/20/50/100 messages, or back to a keyword.
- **Quick access:** Quick Settings tile and app-icon shortcuts for the capture button; it remembers where you put it.
- **Always up to date:** when a new version is out, the app downloads and installs it by itself (Android asks once; later updates install on their own on Android 12+).
- **Find things fast:** filter captures by words, by AI app and by date, search inside a capture, rename captures.
- **Edit before handing off:** long-press a message to copy it or remove it.
- **Hands-off capture:** jumps to the newest message, keeps the screen on, buzzes when done, can open the result automatically.
- Material 3 with light, dark or system theme.
- **Private by design**: see below.

## Privacy

- Reads the screen **only when you tap Capture**. Nothing runs in the background, and no screenshots are taken.
- Captures are stored **only on your phone**. Delete one, or all of them.
- **No servers, no analytics, no ads, no account.** ContextBridge has no backend at all.
- Your API key is encrypted with the Android Keystore and sent only to its own provider.
- Text leaves your phone only when **you** send it, to the AI **you** choose.

Full policy: [PRIVACY.md](PRIVACY.md). Every line of code is here to verify.

## How it works

```mermaid
flowchart LR
  A[Chat app on screen] -->|Accessibility: read text nodes| B[Page reader]
  B -->|scroll up, wait for the list to settle, repeat| B
  B --> C[Stitcher: sequence-based dedupe of overlapping screens]
  C --> D[Transcript: User / AI messages]
  D -->|No key: share .txt| E[Gemini / ChatGPT app]
  D -->|BYOK: map-reduce summarize| F[Your LLM provider]
  E --> G[Handoff prompt]
  F --> G
  G -->|Copy / Share / Open in| H[Any other AI]
```

- **Reading:** the largest scrollable node is the chat list. Each row's text nodes are read in screen order, and UI chrome (buttons, chips, footers) is filtered out. Clickable-but-not-long-clickable elements are treated as chrome, since message bubbles are long-clickable in every app tested.
- **Scrolling:** `ACTION_SCROLL_BACKWARD`, then poll the list's position until the scroll animation has settled. Reading mid-animation would let the next scroll skip content. When an app exposes a tall message's off-screen text (ChatGPT does), ContextBridge skips ahead several screens at once.
- **Stitching:** overlapping screens are matched by **sequences** of normalized paragraphs, not single texts, so a repeated "ok" is kept. Clipped edge items are handled.
- **Roles:** view-ID hints first, then horizontal alignment (user bubbles are indented). Pluggable via `RoleStrategy`.
- **Per-app quirks** live in [`AppProfile.kt`](app/src/main/java/com/contextbridge/capture/AppProfile.kt). Measured node layouts are in [docs/FINDINGS.md](docs/FINDINGS.md).

## Known issues

- **DeepSeek:** cells of a table or list that sits exactly at a screen edge can be dropped (about 2% of the text in a 45k-character test).
- Pasted-text attachments in Claude show as a chip and are not captured.
- Keep the chat open while capturing. Long chats take about 0.5 s per screen (ChatGPT about 1.3 s, because it has to be scrolled slowly).

## FAQ

**Is this allowed?** ContextBridge reads text that is already on your screen, only when you ask, the same way a screen reader does. It doesn't touch any AI service's servers or APIs on your behalf.

**Why Accessibility?** It's the only Android API that lets one app read another app's text. ContextBridge uses it for exactly that and nothing else.

**Which AI should get the handoff?** Any. For the *no-key* summarizing step, Gemini handles very long transcripts well.

**iPhone?** iOS doesn't allow this kind of app. Android only.

**Does it work offline?** Capture, history and export do. Writing the handoff prompt needs the AI you choose.

## Pro and support

Capturing chats and writing handoff prompts are free, with no ads.

- **ContextBridge Pro** (one-time ₹29, no subscription): max capture speed with high accuracy, color themes and a pure black dark mode, handoff styles (Concise, Detailed, Code-focused), custom instructions for every prompt, and export all captures. Tap **Get Pro** in the app and pay with any UPI app; Pro unlocks by itself in about a minute. See the [Pro guide](docs/PRO.md) for how it works, where to find your UPI reference number, and help.

## Contribute

The most valuable contribution is **support for another AI app**. It's usually a few lines in `AppProfile.kt` plus a note in `docs/FINDINGS.md`. See [CONTRIBUTING.md](CONTRIBUTING.md).

Bugs and ideas: [open an issue](../../issues). If ContextBridge saved you from retyping a conversation, **star the repo**. It's what helps other people find it.

## Build from source

Requires JDK 17 and the Android SDK (platform 34).

```sh
git clone https://github.com/Amrit-droid-og/ContextBridge.git && cd ContextBridge
./gradlew assembleGithubDebug  # app/build/outputs/apk/github/debug/app-github-debug.apk
./gradlew bundlePlayRelease    # Google Play build (Pro included)
```

Release builds are signed when a `keystore.properties` file exists (see `app/build.gradle.kts`). It is git-ignored.

<details>
<summary><b>adb developer workflow</b></summary>

```sh
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
adb logcat -s CtxBridge                                   # capture logs

# Enable the service (keep existing ones: read first, join with ':', and quote the value).
# Right after a fresh install some devices reset it once: run the put again.
adb shell settings get secure enabled_accessibility_services
adb shell "settings put secure enabled_accessibility_services 'com.contextbridge/com.contextbridge.capture.CaptureService'"

# Debug builds only: drive a capture over adb
adb shell am broadcast -a com.contextbridge.debug.SHOW      # show the floating panel
adb shell am broadcast -a com.contextbridge.debug.PROBE     # check the current screen
adb shell am broadcast -a com.contextbridge.debug.CAPTURE   # capture
adb shell am broadcast -a com.contextbridge.debug.CANCEL

# Inspect a chat app's accessibility tree
adb shell uiautomator dump /sdcard/window_dump.xml && adb pull /sdcard/window_dump.xml
```

Note: `uiautomator dump` briefly suspends other accessibility services on some devices. ContextBridge restores its floating panel afterwards.
</details>

## Project layout

| Path | What |
|---|---|
| `capture/CaptureService.kt` | Accessibility service, floating panel, scroll-and-read loop |
| `capture/NodeReader.kt` | Finds the chat list, reads rows and paragraphs, filters chrome |
| `capture/Stitcher.kt` | Merges overlapping screens (sequence-based dedupe) |
| `capture/RoleStrategy.kt` · `AppProfile.kt` | Who said what · per-app tweaks |
| `pro/Pro.kt` | One-time Pro unlock: UPI purchase, signed keys checked offline (included in the Play build) |
| `tools/pro-mailer/` | Google Apps Script that confirms UPI payments and issues keys ([setup](docs/PRO_EMAIL_SETUP.md)) |
| `llm/` | `LlmProvider` + 4 providers (retry/backoff), map-reduce `Summarizer`, background generator |
| `handoff/AppHandoff.kt` | No-key handoff via AI apps, Markdown export, "Open in" |
| `ui/` | Compose screens: guide, home, transcript, handoff, settings, privacy |

## License

[MIT](LICENSE). Free for any use. Not affiliated with Anthropic, OpenAI, Google or DeepSeek; app names are used only to describe compatibility.
