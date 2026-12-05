# Launch kit

Copy-paste material for getting ContextBridge in front of people. Edit freely.

## Positioning

**One-liner:** Move any AI chat to any other AI, in seconds, on your phone.

**Taglines** (pick one per channel):
- "Hit the chat limit? Don't start over."
- "Your AI conversation, portable."
- "Claude → ChatGPT → Gemini → DeepSeek. Keep the context."
- "The 'continue in another AI' button your phone is missing."

**Who it's for:** heavy mobile AI users who hit conversation limits, switch models for second opinions, or move a project from one AI to another.

**Proof points:** open source (MIT) · no servers, no account, no tracking · works without an API key · about 1.5 MB · a few seconds for most chats.

## The demo (most important asset)

**Ready to use:** [`docs/assets/demo.mp4`](assets/demo.mp4) (1080x1920, 60 fps, 45 s, captioned, ends with the repo link) and [`docs/assets/demo.gif`](assets/demo.gif) for places that only take images. Upload the MP4 natively to X, Reddit, LinkedIn, Instagram Reels and TikTok rather than linking it.

To record a new one, this was the shot list:
1. (2 s) A long Claude chat showing "conversation limit" or a huge scroll bar. Caption: *"2 hours of context… and the chat is full."*
2. (4 s) Tap **Capture chat** on the floating button. The chat flies up to the top. Caption: *"One tap."*
3. (3 s) The transcript appears in ContextBridge with User/AI bubbles.
4. (4 s) **Send to Gemini** → Gemini writes the handoff prompt.
5. (5 s) **Open in ChatGPT** → paste → ChatGPT replies "Got it, picking up from…". Caption: *"Picks up exactly where you left off."*
6. (2 s) End card: logo + "Free & open source · github.com/Amrit-droid-og/ContextBridge".

Record with `adb shell screenrecord /sdcard/demo.mp4`, then convert to GIF for the README (`ffmpeg -i demo.mp4 -vf "fps=12,scale=360:-1" demo.gif`). Use a demo chat, not a real one.

## X / Twitter thread

> I kept hitting Claude's conversation limit on my phone and losing hours of context.
>
> So I built ContextBridge: one tap captures the whole chat and turns it into a handoff prompt for ChatGPT, Gemini, DeepSeek, or anything else. 🧵👇 [demo video]
>
> How it works:
> 1️⃣ Tap the floating "Capture chat" button
> 2️⃣ It scrolls and reads every message, on-device
> 3️⃣ Get a structured brief: goal, decisions, current state, next steps, exact code/names
>
> No API key? It hands the chat to the Gemini/ChatGPT app you're already signed into.
> Have a key? Generate it in-app (Gemini free tier works).
>
> Privacy: no servers, no account, no analytics. It only reads when you tap Capture. Fully open source (MIT).
>
> Android only (iOS doesn't allow this). Free APK: github.com/Amrit-droid-og/ContextBridge ⭐

Hashtags (max 2): #AI #Android. Tag the communities, not the companies.

## Reddit

Read each subreddit's self-promotion rules first. Post as a maker sharing a free tool, and answer every comment.

**r/ClaudeAI / r/ChatGPT / r/GeminiAI / r/DeepSeek**
> **Title:** I made a free, open-source Android app that moves a whole chat to another AI when you hit the limit
>
> Body: the problem (1 line) → what it does (3 bullets) → a demo GIF → privacy (no servers, open source) → link → "Which app should I support next?"

**r/androidapps / r/Android (weekly self-promo thread)**
> **Title:** [Dev] ContextBridge: capture a long AI chat and continue it in any other AI (free, no ads, open source)

**r/opensource / r/selfhosted-adjacent**
Lead with the engineering: "reading Compose chat lists through AccessibilityService: animated scrolls, off-screen nodes, dedupe by sequence".

## Hacker News

> **Show HN: ContextBridge – Move a long AI chat between apps on Android (open source)**
>
> First comment: why it exists, and the interesting technical bits (Compose drops off-screen children, scrolls are animated so you must wait for them to settle, message bubbles are long-clickable while chrome isn't, ChatGPT exposes off-screen text so you can skip ahead). Link to docs/FINDINGS.md. Be upfront about the limits.

Post Tuesday-Thursday, 8-10am US Eastern.

## Product Hunt

- **Name:** ContextBridge
- **Tagline (60 chars):** Move any AI chat to another AI in one tap
- **Description:** Hit the conversation limit? ContextBridge captures the whole chat from Claude, ChatGPT or DeepSeek on your Android phone and turns it into a handoff prompt any AI can continue from. No servers, no account, open source. Works free with the AI apps you already use, or with your own API key.
- **Topics:** Android, Artificial Intelligence, Productivity, Open Source
- **Gallery:** docs/assets/social-preview.png, the 5 screenshots, and the demo video.
- **Maker comment:** the origin story + "what app should we support next?"

## Launch-day checklist

- [ ] Repo: social preview uploaded (Settings → General → Social preview → `docs/assets/social-preview.png`)
- [ ] README demo GIF added at the top
- [ ] Latest release has the APK attached and the download badge works
- [ ] Issues enabled, templates working, "good first issue" labels on 2-3 app-support issues
- [ ] Post on HN/Reddit/X **on different days**, so each one gets your full attention for replies
- [ ] Reply to every comment in the first 2 hours
- [ ] Turn feedback into issues publicly ("added in #12!"). People share projects that listen.

## Growth loops built into the project

- **"Support my AI app" issues** turn users into contributors, and each new app is a new audience to post to.
- **The handoff prompt** is something people paste in front of others. Consider an optional (default off) footer line "— moved with ContextBridge".
- **Stars as social proof:** ask once, at the moment of value (README "If it saved you from retyping…").
