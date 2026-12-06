# Monetization setup

ContextBridge earns in three ways. None of them adds a server, an account or tracking.

| Channel | Build | What the user gets |
|---|---|---|
| Paid Google Play app | `play` flavor | Easy install, automatic updates, Pro included |
| Pro license key (Gumroad) | `github` flavor | Pro unlocked in the free GitHub build |
| Tips | `github` flavor | Nothing extra; supports development |

The links live in `gradle.properties`. An empty value hides that feature, so a build without them behaves like the free app.

## 1. Pro license keys on Gumroad

1. Create an account at gumroad.com and a new **Digital product**, e.g. "ContextBridge Pro", priced at about $3-5.
2. In the product's settings, turn on **Generate a unique license key per sale**.
3. Copy the **product ID** shown next to the license key setting, and the product's public URL.
4. Fill them in `gradle.properties`:
   ```properties
   contextbridge.gumroadProductId=YOUR_PRODUCT_ID
   contextbridge.gumroadUrl=https://yourname.gumroad.com/l/contextbridge-pro
   ```
5. Build the GitHub release: `./gradlew assembleGithubRelease`.

**Test it before launch:** in Gumroad, create a 100% discount code (Checkout → Discounts), buy your own product for $0, and use the license key from the receipt.

**Product page text** (paste into Gumroad):

> **ContextBridge Pro** (one-time, lifetime)
>
> Unlock the extras in ContextBridge, the Android app that moves a long AI chat to any other AI.
>
> - Unlock the max capture speed possible, with high accuracy
> - Color themes: Teal, Rose, Amber, Forest and a pure black dark mode
> - Handoff styles: Concise, Detailed and Code-focused
> - Custom instructions for every handoff prompt (language, focus, format)
> - Export all your captures as one Markdown file
> - Supports an independent, ad-free, open-source app
>
> How it works: after buying, copy the license key from your receipt, open ContextBridge, go to Settings → ContextBridge Pro, paste the key and tap Activate. Works on up to 5 installs. Capturing chats and writing handoff prompts stay free forever.
>
> Requires ContextBridge 0.4.0 or newer from github.com/Amrit-droid-og/ContextBridge/releases.

Buyers get a key by email and paste it in **Settings → ContextBridge Pro**. The app checks it once with Gumroad's license API (refunded keys are rejected), then works offline.

The source is open, so anyone could remove the check. That's accepted: Pro is priced as a convenient way to support the app, not as DRM.

## 2. Tips

Pick one and put its URL in `contextbridge.donateUrl`:
- **Ko-fi** (ko-fi.com): no fee on one-off tips.
- **GitHub Sponsors** (github.com/sponsors): apply once; it also adds a Sponsor button to the repo. After approval, create `.github/FUNDING.yml` with `github: [Amrit-droid-og]`.
- **Buy Me a Coffee** (buymeacoffee.com).

## 3. Paid app on Google Play

1. Create a Google Play developer account (one-time $25, identity verification can take days).
2. Build the bundle: `./gradlew bundlePlayRelease` → `app/build/outputs/bundle/playRelease/app-play-release.aab`.
3. Create the app as **Paid** and set a price (e.g. $2.99). Upload the bundle.
4. Complete the listing and policy forms with the text in [PLAY_STORE.md](PLAY_STORE.md). The **Accessibility API declaration** matters most: Google reviews non-accessibility uses of this API closely.

The Play build shows no Gumroad or tip links, as Play's payment policy requires.
