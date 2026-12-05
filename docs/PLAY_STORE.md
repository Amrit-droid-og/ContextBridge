# Google Play listing kit

## Store listing

**App name:** ContextBridge: Move AI chats

**Short description (80 chars):** Capture a long AI chat and continue it in any other AI. Private, on-device.

**Full description:**

Hit the conversation limit? Don't start over.

ContextBridge captures a whole chat from Claude, ChatGPT, DeepSeek and other AI apps on your phone, and turns it into one handoff prompt any AI can continue from: goal, decisions, current state, next steps and exact details.

HOW IT WORKS
• Open a chat and tap the floating "Capture chat" button
• ContextBridge scrolls and reads every message, on your phone
• Send it to an AI app you already use to write the handoff prompt, or use your own API key
• Paste the prompt into any other AI and pick up where you left off

FEATURES
• Stop and keep, or resume a capture later
• Capture the whole chat, the last messages, or back to a keyword
• Handoff styles: Concise, Detailed, Code-focused, or your own instructions
• Search, rename and export captures
• Quick Settings tile and shortcuts
• Light and dark themes

PRIVATE BY DESIGN
• Reads the screen only when you tap Capture, never in the background
• Captures stay on your phone
• No accounts, no servers, no analytics, no ads
• Open source

ContextBridge is not affiliated with Anthropic, OpenAI, Google or DeepSeek.

**Category:** Productivity · **Tags:** AI, productivity, chat

## Accessibility API declaration

ContextBridge is not an accessibility tool, so don't set `isAccessibilityTool`. Declare this core use:

> ContextBridge uses the AccessibilityService API to read the text of the chat conversation that is on screen in another app, and to scroll it, so that it can save the conversation as a transcript. This only happens after the user taps "Capture chat" on ContextBridge's floating button, and stops when the capture finishes or the user taps "Stop and keep". The text is stored only on the device and is shared only when the user sends it to an app or AI provider they choose. ContextBridge does not read other content, does not run in the background, does not collect or transmit data to the developer, and does not use the API to change settings or perform actions other than scrolling the chat being captured.

The in-app prominent disclosure (shown before the user opens Accessibility settings) is in `GuideScreen.kt` (`DisclosureDialog`). A short video for the reviewer: show the disclosure → enabling the service → tapping Capture chat in a chat app → the transcript.

## Data safety form

- **Does the app collect or share user data?** No. Nothing is sent to the developer. User-initiated transfers to an AI provider of the user's choosing are not "collection" by the developer.
- **Is data encrypted in transit?** Yes (HTTPS) for API requests the user starts.
- **Can users request deletion?** Yes, all data is on the device; delete in the app or uninstall.

## Content rating

Utility app, no user-generated content shared by the app, no ads.

## Assets

- Icon: `docs/assets/logo-512.png`
- Feature graphic (1024x500): crop from `docs/assets/social-preview.png`
- Screenshots: `docs/screenshots/`
