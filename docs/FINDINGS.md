# Findings: how each AI app exposes its chat

Record what the accessibility tree looks like in each target app (from `adb shell uiautomator dump`
and the `CtxBridge` Logcat output of the first capture page). This drives per-app `RoleStrategy` adapters.

## Template

| Field | Value |
|---|---|
| App / package | |
| App version | |
| Android version / device | |
| Message text exposed? | |
| Main scrollable node (class / resource-id) | |
| Row container class / resource-id | |
| User message hint (alignment / id) | |
| AI message hint (alignment / id) | |
| UI chrome that leaked into the transcript | |
| Scroll direction / action that works | |
| Notes | |

## Claude Android app (`com.anthropic.claude`)

Tested 2026-12-05 on a Realme RMX5110 (Android 17), 1080x2392 screen. Chat had 8 turns.

| Field | Value |
|---|---|
| App / package | Claude, `com.anthropic.claude` (`.mainactivity.MainActivity`) |
| Message text exposed? | Yes. Jetpack Compose UI (`ComposeView`), plain `android.widget.TextView` nodes, no secure flag |
| Main scrollable node | `android.view.View`, no resource-id, bounds `[0,0][1080,2092]`, the largest scrollable node |
| Row container | Direct children of the list, all `android.view.View`, no resource-ids. A long message can be the list's **only** child, so do not unwrap single-child lists |
| Paragraphs | One `TextView` per paragraph / list item / code block. List markers (`•`, `3.`) are separate TextViews |
| User message hint | Row `[108,…][1080,…]`, bubble `[132..1056]`, text starts at **x=168** (15.5% of width) |
| AI message hint | Text starts at **x=60** (5.5%); list items at x=117-174. Text ends at x=1020 for both roles |
| UI chrome | "Copy message / Share / Narrate / Good response / Bad response", "N sources", "Copy code", tool/thinking summaries ("Checking whether…"): all inside **clickable** nodes. Footer "Claude is AI and can make mistakes." is plain text |
| Scroll | `ACTION_SCROLL_BACKWARD` scrolls up about one screen; it returns false at the top |
| Notes | See below |

Notes:
- Compose leaves out a partly visible row's off-screen paragraphs, so a whole row reads differently on two pages. That is why stitching is done per text node (paragraph), not per row.
- Pasted-text attachments ("TXT / Pasted content") are clickable chips and get filtered out, so the AI turns before and after one merge into a single message.
- Role detection uses alignment only (no resource-ids): `leftGap > 13% && leftGap > 1.5 x rightGap` means User; everything else is relabelled AI once any User is found.
- A full capture of the 8-turn chat took about 3.5 s (12 scroll steps).
- `settings put secure enabled_accessibility_services` with a `:`-joined value must be quoted inside a single `adb shell "…"` string. Right after a *fresh* install the device reset the value once; running the same command again worked.
- Compose animates `ACTION_SCROLL_BACKWARD` (about 250 ms). Reading before it settles lets the next scroll skip content (this lost about 80-180 characters per reply in testing). The capture loop now polls a cheap position fingerprint until the list has moved and stopped.

## ChatGPT (`com.openai.chatgpt`)

Tested 2026-12-05, same device. Chat had 10 turns, including replies 7,700 characters long.

| Field | Value |
|---|---|
| Message text exposed? | Yes to the service. `uiautomator dump` shows message bodies as empty leaf `View`s, but `AccessibilityService` gets the full text (do not trust uiautomator here) |
| Main scrollable node | `android.view.View`, full screen `[0,0][1080,2392]` |
| Off-screen text | **Exposed**: a tall reply's text nodes report bounds far outside the screen (for example y=-21874). ContextBridge uses this to skip already-read screens (about 2x faster) |
| User message | Bubble is clickable **and long-clickable**, text at x=312 (29%) |
| AI message | Text at x=48 |
| UI chrome | Copy / Read aloud / Share / More actions icons and "Sources" chip: all clickable-only |
| Profile | Default |

### ChatGPT lays out long replies late

ChatGPT shows a long reply with no height for a moment before filling it in. A fast scroll (the accessibility scroll action, or a quick swipe) passes straight over such a reply while it's still empty, then lands one or more messages further up. That looked like a scroll "jumping" over messages: logs showed one step moving 7,000-17,000 px instead of one screen. Which message was skipped varied with timing.

What didn't help: waiting longer for the list to settle, quick swipes (280 ms for 70% of the screen), or quick swipes without skip-ahead.

Fix (`AppProfile.slowSwipe`): near a message boundary, ContextBridge drags the list slowly (45% of its height over 1 s, then holds still so it doesn't fling), which gives the previous reply time to appear. Inside a tall reply that is already laid out, the fast scroll is still used. Results on a 10-message, 23k-character chat: 5 of 5 runs exact. Faster swipes (60% over 0.7 s) lost messages in 2 of 3 runs.

The list also reports its total item count (`collectionInfo.rowCount`, 10 here), which can be used to check that nothing was skipped.

## DeepSeek (`com.deepseek.chat`)

Tested 2026-12-05, same device. Chat had 14 turns, about 45k characters, 70 screens.

| Field | Value |
|---|---|
| Message text exposed? | Yes, `TextView`s inside Compose |
| Rows | Each message is wrapped in a long-clickable `View`. The user bubble inside it is **clickable but not long-clickable** (so the default chrome filter dropped it) |
| User message | Text at x=243 (22%) |
| AI message | Text at x=66 |
| Paragraph order | **Tree order is not screen order**, so paragraphs are sorted by position |
| List markers | `1.` / `•` are separate `TextView`s, offset vertically from their item. They are attached to their item; a marker whose text is off-screen is dropped |
| Tables | Cells are separate `TextView`s; clipped rows reorder at the screen edge, which is why stitching tolerates up to 2 unreliable edge items |
| UI chrome | "Thought for N seconds", "N web pages" (clickable rows) and Copy/Like/Dislike/Read aloud/Share/Regenerate icons |
| Profile | `skipClickable = false`, plus chrome-text patterns |
| Speed | About 0.5 s per screen (35 s for 70 screens) |

**Accuracy:** 14/14 messages with correct roles, but 44,678 of 45,726 characters (about 98%). The losses are table or list cells that were clipped at a screen edge on every page that showed them. Fix attempts: sorting by position, attaching list markers, stripping marker prefixes from match keys, and tolerating 2 edge items when matching overlaps.

## Gemini (`com.google.android.apps.bard`), as a handoff target

- Accepts a shared `.txt` (`EXTRA_STREAM`) but **drops `EXTRA_TEXT`** when a file is attached, so the instructions are written at the top of the file itself.
- Output in one code block broke when the transcript contained ``` fences; asking for a four-backtick outer fence fixes it.
