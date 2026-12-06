# Privacy Policy

_Effective: 5 December 2026 · applies to ContextBridge 0.3.0 and later_

ContextBridge is built so your conversations stay yours. **It has no servers, no accounts, no analytics, no ads and no tracking.**

## What the app reads

- The Accessibility service reads the **text** of the chat on screen **only after you tap "Capture chat"** on the floating panel, and only until the capture finishes or you cancel it.
- It does not read anything in the background, does not record your screen, and takes no screenshots.
- **"Check this screen"** reads only the app name and whether a scrollable list exists. It reads no message text.
- Accessibility events are ignored. The service does not log what you do in other apps.

## What is stored, and where

- Captured transcripts and generated handoff prompts are saved in the app's **private storage on your phone**. Other apps cannot read it.
- When you share or export, a temporary copy is written to the app's private cache so the receiving app can read it.
- You can delete a single capture from its screen, or everything under **Settings → Delete all captures**. Uninstalling removes all data.
- App data is **excluded from Android backups**.

## Your API key

- If you add one, it is stored with `EncryptedSharedPreferences`, backed by the Android Keystore.
- It is sent only to the provider it belongs to, and only when you tap **Generate** or **Test key**.

## What leaves your phone

Only what **you** send, to **who you choose**:

1. **With an API key:** the transcript is sent over HTTPS directly to the provider you selected (Google Gemini, OpenAI, Anthropic or OpenRouter) to write the handoff prompt.
2. **"Send to an AI app":** the transcript file is handed through Android's share system to the app you pick (for example Gemini or ChatGPT).
3. **Copy / Share / Open in:** the prompt goes wherever you paste or share it.

Those providers' and apps' own privacy policies apply to what you send them. ContextBridge's developers never receive any of your data.

## Pro license (GitHub version)

**Buying with UPI:** your payment goes from your UPI app to the developer's UPI ID; ContextBridge does not see it. To get your key, the app sends your install code (a short code derived from an app-specific ID; it does not identify you) and the payment's UPI reference number to the developer's key service (a Google Apps Script), which checks the payment and returns the key. If you choose to get the key by email instead, the same two values go in your email. The reply contains a key that the app checks offline; activating it sends nothing.

If you activate ContextBridge Pro with a license key, the key and the product ID are sent once to Gumroad (the store that sold it) to check the purchase. Nothing else is sent, and nothing about your captures. The result is stored on your phone. The Google Play version includes Pro and needs no key.

## Permissions

| Permission | Why |
|---|---|
| Accessibility service | Read the text of the chat you choose to capture, and scroll it (including with swipe gestures) |
| Internet | Only for API requests you start (BYOK) and a Pro license check |
| Vibrate | A short buzz when a capture finishes (can be turned off) |

## Logs

Debug builds write capture diagnostics to Logcat (tag `CtxBridge`), including short previews of message text. These are readable only over USB debugging. Release builds omit text previews.

## Children

ContextBridge is a general-purpose tool and does not knowingly collect any data from anyone.

## Changes and contact

Changes to this policy are tracked in this file's Git history. Questions: [open an issue](https://github.com/Amrit-droid-og/ContextBridge/issues).
